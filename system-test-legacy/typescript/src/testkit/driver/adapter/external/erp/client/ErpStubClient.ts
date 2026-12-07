import { type Result, success } from '../../../../../common/result.js';
import type { ErpErrorResponse } from '../../../../port/external/erp/dtos/errors/ErpErrorResponse.js';
import type { ReturnsPromotionRequest } from '../../../../port/external/erp/dtos/ReturnsPromotionRequest.js';
import { JsonWireMockClient } from '../../../shared/client/wiremock/json-wiremock-client.js';
import { BaseErpClient } from './BaseErpClient.js';
import type { ExtProductDetailsResponse } from './dtos/ExtProductDetailsResponse.js';
import type { ExtGetPromotionResponse } from './dtos/ExtGetPromotionResponse.js';
import type { ExtErpErrorResponse } from './dtos/errors/ExtErpErrorResponse.js';

const ERP_API_PATTERN = '/erp/api/.*';
const UNAVAILABLE_MESSAGE = 'ERP is unavailable';
// Far past the system's 2s outbound read timeout, so every attempt times out; also longer than all
// retries together take, so a system without a timeout would be caught by a fail-fast assertion.
const SLOW_RESPONSE_DELAY_MILLISECONDS = 20_000;

export class ErpStubClient extends BaseErpClient {
  private readonly wireMock: JsonWireMockClient;

  constructor(baseUrl: string) {
    super(baseUrl);
    this.wireMock = new JsonWireMockClient(baseUrl);
  }

  async configureProduct(product: ExtProductDetailsResponse): Promise<Result<void, ErpErrorResponse>> {
    await this.wireMock.stubGet(`/erp/api/products/${product.id}`, product);
    return success(undefined);
  }

  /** Asking for this product answers 404; the newest stub wins over the product stubbed before. */
  async configureGetProductNotFound(sku: string): Promise<Result<void, ErpErrorResponse>> {
    await this.wireMock.stubGetStatus(`/erp/api/products/${sku}`, 404);
    return success(undefined);
  }

  async configureGetProducts(products: ExtProductDetailsResponse[]): Promise<Result<void, ErpErrorResponse>> {
    await this.wireMock.stubGet('/erp/api/products', products);
    return success(undefined);
  }

  async configurePromotion(request: ReturnsPromotionRequest): Promise<Result<void, ErpErrorResponse>> {
    const stubBody: ExtGetPromotionResponse = {
      promotionActive: request.promotionActive,
      discount: Number.parseFloat(request.discount),
    };
    await this.wireMock.stubGet('/erp/api/promotion', stubBody);
    return success(undefined);
  }

  /**
   * Every ERP API call answers 503 with the ERP's JSON error, outranking any product or promotion stubs. The body
   * lets a test calling the ERP directly read the outage as the ERP's error, not as a bodyless platform error page.
   */
  async configureUnavailable(): Promise<Result<void, ErpErrorResponse>> {
    const body: ExtErpErrorResponse = { message: UNAVAILABLE_MESSAGE };
    await this.wireMock.stubGetMatchingWithBody(ERP_API_PATTERN, 503, body);
    return success(undefined);
  }

  /** Every ERP API call answers only after a delay past the system's timeout, outranking any product or promotion stubs. */
  async configureSlow(): Promise<Result<void, ErpErrorResponse>> {
    await this.wireMock.stubGetMatching(ERP_API_PATTERN, 200, SLOW_RESPONSE_DELAY_MILLISECONDS);
    return success(undefined);
  }

  /** Removes the outage stub (unavailable or slow), so the product and promotion stubs answer again. */
  async removeUnavailable(): Promise<Result<void, ErpErrorResponse>> {
    await this.wireMock.removeStubsMatching(ERP_API_PATTERN);
    return success(undefined);
  }

  async close(): Promise<void> {
    await this.wireMock.removeStubs();
  }
}
