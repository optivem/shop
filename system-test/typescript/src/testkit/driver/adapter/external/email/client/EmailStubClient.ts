import { type Result, success } from '../../../../../common/result.js';
import type { EmailErrorResponse } from '../../../../port/external/email/dtos/errors/EmailErrorResponse.js';
import { JsonWireMockClient } from '../../../shared/client/wiremock/json-wiremock-client.js';
import { BaseEmailClient } from './BaseEmailClient.js';
import type { ExtEmailResponse } from './dtos/ExtEmailResponse.js';
import type { ExtEmailErrorResponse } from './dtos/errors/ExtEmailErrorResponse.js';

const EMAILS_ENDPOINT = '/email/api/emails';

export class EmailStubClient extends BaseEmailClient {
  private readonly wireMock: JsonWireMockClient;

  constructor(baseUrl: string) {
    super(baseUrl);
    this.wireMock = new JsonWireMockClient(baseUrl);
  }

  async configureSend(response: ExtEmailResponse): Promise<Result<void, EmailErrorResponse>> {
    await this.wireMock.stubPost(EMAILS_ENDPOINT, response, 202);
    return success(undefined);
  }

  async configureFindSent(response: ExtEmailResponse): Promise<Result<void, EmailErrorResponse>> {
    await this.wireMock.stubGet(`${EMAILS_ENDPOINT}/${response.id}`, response);
    return success(undefined);
  }

  async configureUnavailable(): Promise<Result<void, EmailErrorResponse>> {
    const body: ExtEmailErrorResponse = { message: 'Email service is temporarily unavailable' };
    await this.wireMock.stubPost(EMAILS_ENDPOINT, body, 503);
    return success(undefined);
  }

  async close(): Promise<void> {
    await this.wireMock.removeStubs();
  }
}
