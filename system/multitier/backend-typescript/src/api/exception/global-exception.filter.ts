import {
  ArgumentsHost,
  BadRequestException,
  Catch,
  ExceptionFilter,
  ForbiddenException,
  HttpException,
  Logger,
  UnauthorizedException,
} from '@nestjs/common';
import type { Response } from 'express';
import { trace } from '@opentelemetry/api';
import { ValidationException } from '../../core/exceptions/validation.exception';
import { NotExistValidationException } from '../../core/exceptions/not-exist-validation.exception';
import { ConcurrentModificationException } from '../../core/exceptions/concurrent-modification.exception';
import { ErpUnavailableException } from '../../core/exceptions/erp-unavailable.exception';
import { PaymentUnavailableException } from '../../core/exceptions/payment-unavailable.exception';
import {
  CarrierUnavailableException,
  type CarrierOperation,
} from '../../core/exceptions/carrier-unavailable.exception';
import { RequestValidationException } from './request-validation.exception';

// Types are built from one short base so line widths (and thus Prettier's
// wrapping) do not depend on the company name substituted at scaffold time.
const PROBLEM_TYPE_BASE_URI = 'https://api.my-company.example/errors';
const VALIDATION_ERROR_TYPE_URI = `${PROBLEM_TYPE_BASE_URI}/validation-error`;
const RESOURCE_NOT_FOUND_TYPE_URI = `${PROBLEM_TYPE_BASE_URI}/resource-not-found`;
const BAD_REQUEST_TYPE_URI = `${PROBLEM_TYPE_BASE_URI}/bad-request`;
const CONFLICT_TYPE_URI = `${PROBLEM_TYPE_BASE_URI}/conflict`;
const UNAUTHORIZED_TYPE_URI = `${PROBLEM_TYPE_BASE_URI}/unauthorized`;
const FORBIDDEN_TYPE_URI = `${PROBLEM_TYPE_BASE_URI}/forbidden`;
const INTERNAL_SERVER_ERROR_TYPE_URI = `${PROBLEM_TYPE_BASE_URI}/internal-server-error`;
const SERVICE_UNAVAILABLE_TYPE_URI = `${PROBLEM_TYPE_BASE_URI}/service-unavailable`;
// The exception is logged server-side only. Its message can carry internals (SQL, connection
// strings, stack fragments), so the client gets a generic detail instead.
const GENERAL_ERROR_DETAIL =
  'An unexpected error occurred. Please try again later.';
// The payment provider's failure details (URL, status, body) are logged server-side only; no order was stored.
const PAYMENT_UNAVAILABLE_DETAIL = 'Payment is temporarily unavailable';
// The carrier's failure details (URL, status, body) are logged server-side only; the client is told
// which of the two is temporarily unavailable. The order was not changed.
const CARRIER_UNAVAILABLE_DETAILS: Record<CarrierOperation, string> = {
  shipping: 'Shipping is temporarily unavailable',
  tracking: 'Tracking is temporarily unavailable',
};
// The ERP failure details (URL, status, body) are logged server-side only.
const ERP_UNAVAILABLE_DETAIL =
  "Product information can't be retrieved right now";
// Matches the ERP circuit breaker's default half-open delay (EXTERNAL_BREAKER_HALF_OPEN_AFTER_MS).
const ERP_RETRY_AFTER_SECONDS = '10';

/**
 * The active span's trace id as `traceId`, so an error a user reports can be found in the logs (logged
 * there as trace_id). Absent outside a span or with tracing off, exactly like the log field.
 */
export function traceIdField(): { traceId?: string } {
  const spanContext = trace.getActiveSpan()?.spanContext();
  return spanContext ? { traceId: spanContext.traceId } : {};
}

@Catch()
export class GlobalExceptionFilter implements ExceptionFilter {
  private readonly logger = new Logger(GlobalExceptionFilter.name);

  catch(exception: unknown, host: ArgumentsHost) {
    const ctx = host.switchToHttp();
    const response = ctx.getResponse<Response>();

    if (exception instanceof RequestValidationException) {
      this.handleRequestValidationException(exception, response);
    } else if (exception instanceof NotExistValidationException) {
      this.handleNotExistValidationException(exception, response);
    } else if (exception instanceof ValidationException) {
      this.handleValidationException(exception, response);
    } else if (exception instanceof ErpUnavailableException) {
      this.handleErpUnavailableException(exception, response);
    } else if (exception instanceof PaymentUnavailableException) {
      this.handlePaymentUnavailableException(exception, response);
    } else if (exception instanceof CarrierUnavailableException) {
      this.handleCarrierUnavailableException(exception, response);
    } else if (exception instanceof ConcurrentModificationException) {
      this.handleConflictException(exception, response);
    } else if (exception instanceof UnauthorizedException) {
      this.handleUnauthorizedException(response);
    } else if (exception instanceof ForbiddenException) {
      this.handleForbiddenException(response);
    } else if (exception instanceof BadRequestException) {
      this.handleBadRequestException(response);
    } else if (exception instanceof HttpException) {
      this.handleHttpException(exception, response);
    } else {
      this.handleGeneralException(exception, response);
    }
  }

  private handleValidationException(
    ex: ValidationException,
    response: Response,
  ) {
    if (ex.fieldName === null) {
      const body: Record<string, unknown> = {
        type: VALIDATION_ERROR_TYPE_URI,
        title: 'Validation Error',
        status: 422,
        detail: ex.message,
        timestamp: new Date().toISOString(),
        ...traceIdField(),
      };
      response.status(422).type('application/problem+json').json(body);
    } else {
      const body: Record<string, unknown> = {
        type: VALIDATION_ERROR_TYPE_URI,
        title: 'Validation Error',
        status: 422,
        detail: 'The request contains one or more validation errors',
        timestamp: new Date().toISOString(),
        ...traceIdField(),
        errors: [{ field: ex.fieldName, message: ex.message }],
      };
      response.status(422).type('application/problem+json').json(body);
    }
  }

  private handleRequestValidationException(
    ex: RequestValidationException,
    response: Response,
  ) {
    const body = {
      type: VALIDATION_ERROR_TYPE_URI,
      title: 'Validation Error',
      status: 422,
      detail: ex.message,
      timestamp: new Date().toISOString(),
      ...traceIdField(),
      errors: ex.fieldErrors,
    };
    response.status(422).type('application/problem+json').json(body);
  }

  private handleNotExistValidationException(
    ex: NotExistValidationException,
    response: Response,
  ) {
    const body = {
      type: RESOURCE_NOT_FOUND_TYPE_URI,
      title: 'Resource Not Found',
      status: 404,
      detail: ex.message,
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response.status(404).type('application/problem+json').json(body);
  }

  private handleErpUnavailableException(
    ex: ErpUnavailableException,
    response: Response,
  ) {
    this.logger.error('ERP unavailable', ex.stack);

    const body = {
      type: SERVICE_UNAVAILABLE_TYPE_URI,
      title: 'Service Unavailable',
      status: 503,
      detail: ERP_UNAVAILABLE_DETAIL,
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response
      .status(503)
      .set('Retry-After', ERP_RETRY_AFTER_SECONDS)
      .type('application/problem+json')
      .json(body);
  }

  private handlePaymentUnavailableException(
    ex: PaymentUnavailableException,
    response: Response,
  ) {
    this.logger.error('Payment provider unavailable', ex.stack);

    const body = {
      type: SERVICE_UNAVAILABLE_TYPE_URI,
      title: 'Service Unavailable',
      status: 503,
      detail: PAYMENT_UNAVAILABLE_DETAIL,
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response
      .status(503)
      .set('Retry-After', ERP_RETRY_AFTER_SECONDS)
      .type('application/problem+json')
      .json(body);
  }

  private handleCarrierUnavailableException(
    ex: CarrierUnavailableException,
    response: Response,
  ) {
    this.logger.error('Carrier unavailable', ex.stack);

    const body = {
      type: SERVICE_UNAVAILABLE_TYPE_URI,
      title: 'Service Unavailable',
      status: 503,
      detail: CARRIER_UNAVAILABLE_DETAILS[ex.operation],
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response
      .status(503)
      .set('Retry-After', ERP_RETRY_AFTER_SECONDS)
      .type('application/problem+json')
      .json(body);
  }

  private handleConflictException(
    ex: ConcurrentModificationException,
    response: Response,
  ) {
    const body = {
      type: CONFLICT_TYPE_URI,
      title: 'Conflict',
      status: 409,
      detail: 'The resource was modified concurrently, please retry',
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response.status(409).type('application/problem+json').json(body);
  }

  private handleUnauthorizedException(response: Response) {
    const body = {
      type: UNAUTHORIZED_TYPE_URI,
      title: 'Unauthorized',
      status: 401,
      detail: 'Authentication is required',
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response
      .status(401)
      .set('WWW-Authenticate', 'Bearer')
      .type('application/problem+json')
      .json(body);
  }

  private handleForbiddenException(response: Response) {
    const body = {
      type: FORBIDDEN_TYPE_URI,
      title: 'Forbidden',
      status: 403,
      detail: 'You do not have permission to perform this action',
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response.status(403).type('application/problem+json').json(body);
  }

  // Malformed JSON, or a body that is not an object.
  private handleBadRequestException(response: Response) {
    const body = {
      type: BAD_REQUEST_TYPE_URI,
      title: 'Bad Request',
      status: 400,
      detail: 'Invalid request format',
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response.status(400).type('application/problem+json').json(body);
  }

  private handleHttpException(ex: HttpException, response: Response) {
    const status = ex.getStatus();
    const body = {
      type: INTERNAL_SERVER_ERROR_TYPE_URI,
      title: 'Internal Server Error',
      status,
      detail: ex.message,
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response.status(status).type('application/problem+json').json(body);
  }

  private handleGeneralException(ex: unknown, response: Response) {
    const error = ex instanceof Error ? ex : new Error(String(ex));
    this.logger.error('Unexpected error occurred', error.stack);

    const body = {
      type: INTERNAL_SERVER_ERROR_TYPE_URI,
      title: 'Internal Server Error',
      status: 500,
      detail: GENERAL_ERROR_DETAIL,
      timestamp: new Date().toISOString(),
      ...traceIdField(),
    };
    response.status(500).type('application/problem+json').json(body);
  }
}
