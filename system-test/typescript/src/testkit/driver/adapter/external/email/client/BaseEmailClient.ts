import { type Result, success, failure } from '../../../../../common/result.js';
import type { EmailErrorResponse } from '../../../../port/external/email/dtos/errors/EmailErrorResponse.js';
import type { EmailResponse } from '../../../../port/external/email/dtos/EmailResponse.js';
import type { SendEmailRequest } from '../../../../port/external/email/dtos/SendEmailRequest.js';
import type { ExtEmailResponse } from './dtos/ExtEmailResponse.js';
import type { ExtEmailErrorResponse } from './dtos/errors/ExtEmailErrorResponse.js';

export abstract class BaseEmailClient {
  constructor(protected readonly baseUrl: string) {}

  async checkHealth(): Promise<Result<void, EmailErrorResponse>> {
    const response = await fetch(`${this.baseUrl}/health`);
    if (response.ok) return success(undefined);
    return failure({ message: `Email service not available: ${response.status}` });
  }

  async send(request: SendEmailRequest): Promise<Result<EmailResponse, EmailErrorResponse>> {
    const response = await fetch(`${this.baseUrl}/api/emails`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ to: request.to, type: request.type, orderNumber: request.orderNumber }),
    });
    return this.toResult(response, 'Email send failed');
  }

  async findSent(id: string): Promise<Result<EmailResponse, EmailErrorResponse>> {
    const response = await fetch(`${this.baseUrl}/api/emails/${id}`);
    return this.toResult(response, 'Email lookup failed');
  }

  private async toResult(response: Response, failureMessage: string): Promise<Result<EmailResponse, EmailErrorResponse>> {
    if (response.ok) {
      const data = (await response.json()) as ExtEmailResponse;
      return success({
        id: data.id,
        to: data.to,
        type: data.type,
        orderNumber: data.orderNumber ?? undefined,
        status: data.status,
      });
    }
    const error = (await response.json().catch(() => ({}))) as ExtEmailErrorResponse;
    return failure({ message: error.message ?? `${failureMessage}: ${response.status}` });
  }
}
