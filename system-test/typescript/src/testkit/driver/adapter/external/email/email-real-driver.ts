import type { Result } from '../../../../common/result.js';
import { success } from '../../../../common/result.js';
import type { EmailErrorResponse } from '../../../port/external/email/dtos/errors/EmailErrorResponse.js';
import type { SendEmailRequest } from '../../../port/external/email/dtos/SendEmailRequest.js';
import { BaseEmailDriver } from './BaseEmailDriver.js';
import { EmailRealClient } from './client/EmailRealClient.js';

export class EmailRealDriver extends BaseEmailDriver<EmailRealClient> {
  constructor(baseUrl: string) {
    super(new EmailRealClient(baseUrl));
  }

  // The simulator is not configured by the tests: it picks the outcome from the recipient.
  returnsAccepted(_id: string, _request: SendEmailRequest): Promise<Result<void, EmailErrorResponse>> {
    return Promise.resolve(success(undefined));
  }

  returnsUnavailable(): Promise<Result<void, EmailErrorResponse>> {
    return Promise.resolve(success(undefined));
  }

  close(): Promise<void> {
    return Promise.resolve();
  }
}
