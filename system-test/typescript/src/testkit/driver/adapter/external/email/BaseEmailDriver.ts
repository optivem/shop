import type { Result } from '../../../../common/result.js';
import type { EmailErrorResponse } from '../../../port/external/email/dtos/errors/EmailErrorResponse.js';
import type { EmailResponse } from '../../../port/external/email/dtos/EmailResponse.js';
import type { SendEmailRequest } from '../../../port/external/email/dtos/SendEmailRequest.js';
import type { EmailDriver } from '../../../port/external/email/email-driver.js';
import type { BaseEmailClient } from './client/BaseEmailClient.js';

export abstract class BaseEmailDriver<TClient extends BaseEmailClient> implements EmailDriver {
  protected constructor(protected readonly client: TClient) {}

  async goToEmail(): Promise<Result<void, EmailErrorResponse>> {
    return this.client.checkHealth();
  }

  async send(request: SendEmailRequest): Promise<Result<EmailResponse, EmailErrorResponse>> {
    return this.client.send(request);
  }

  async findSent(id: string): Promise<Result<EmailResponse, EmailErrorResponse>> {
    return this.client.findSent(id);
  }

  abstract returnsAccepted(id: string, request: SendEmailRequest): Promise<Result<void, EmailErrorResponse>>;
  abstract returnsUnavailable(): Promise<Result<void, EmailErrorResponse>>;
  abstract close(): Promise<void>;
}
