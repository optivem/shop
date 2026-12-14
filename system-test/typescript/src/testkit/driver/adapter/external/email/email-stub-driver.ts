import type { Result } from '../../../../common/result.js';
import type { EmailErrorResponse } from '../../../port/external/email/dtos/errors/EmailErrorResponse.js';
import type { SendEmailRequest } from '../../../port/external/email/dtos/SendEmailRequest.js';
import { BaseEmailDriver } from './BaseEmailDriver.js';
import { EmailStubClient } from './client/EmailStubClient.js';

export class EmailStubDriver extends BaseEmailDriver<EmailStubClient> {
  constructor(baseUrl: string) {
    super(new EmailStubClient(baseUrl));
  }

  async returnsAccepted(id: string, request: SendEmailRequest): Promise<Result<void, EmailErrorResponse>> {
    const response = {
      id,
      to: request.to,
      type: request.type,
      orderNumber: request.orderNumber ?? null,
      status: 'SENT',
    };
    const sendStub = await this.client.configureSend(response);
    if (!sendStub.success) return sendStub;
    return this.client.configureFindSent(response);
  }

  async returnsUnavailable(): Promise<Result<void, EmailErrorResponse>> {
    return this.client.configureUnavailable();
  }

  async close(): Promise<void> {
    await this.client.close();
  }
}
