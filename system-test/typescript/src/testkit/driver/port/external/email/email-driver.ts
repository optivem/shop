import type { Result } from '../../../../common/result.js';
import type { EmailErrorResponse } from './dtos/errors/EmailErrorResponse.js';
import type { EmailResponse } from './dtos/EmailResponse.js';
import type { SendEmailRequest } from './dtos/SendEmailRequest.js';

export interface EmailDriver {
  goToEmail(): Promise<Result<void, EmailErrorResponse>>;
  send(request: SendEmailRequest): Promise<Result<EmailResponse, EmailErrorResponse>>;
  /** Looks up a message the email service recorded, by the id it answered with. */
  findSent(id: string): Promise<Result<EmailResponse, EmailErrorResponse>>;
  /** The next send is accepted and recorded under this id. The simulator is not configurable, so it does nothing there. */
  returnsAccepted(id: string, request: SendEmailRequest): Promise<Result<void, EmailErrorResponse>>;
  /** The next sends find the email service unavailable. The simulator is not configurable, so it does nothing there. */
  returnsUnavailable(): Promise<Result<void, EmailErrorResponse>>;
  close(): Promise<void>;
}
