import { resetExternalCallPolicies } from '../lib/resilience';
import Decimal from 'decimal.js';
import {
  ErpUnavailableError,
  PaymentUnavailableError,
  getProductDetails,
  getProducts,
  getPromotionDetails,
  getTaxDetails,
  pay,
} from '../lib/external';

function mockFetch(status: number, body: unknown) {
  jest.spyOn(global, 'fetch').mockResolvedValue(new Response(JSON.stringify(body), { status }));
}

afterEach(() => {
  jest.restoreAllMocks();
  resetExternalCallPolicies();
});

describe('getProductDetails', () => {
  it('returns the parsed product', async () => {
    mockFetch(200, { id: 'HP-15', title: 'HP Laptop 15', price: 699.99 });
    await expect(getProductDetails('HP-15')).resolves.toEqual({ id: 'HP-15', title: 'HP Laptop 15', price: 699.99 });
  });

  it('accepts null descriptive fields, such as a product without a photo', async () => {
    const product = { id: 'HP-15', title: 'HP Laptop 15', description: null, price: 699.99, category: null, brand: null, imageUrl: null };
    mockFetch(200, product);
    await expect(getProductDetails('HP-15')).resolves.toEqual(product);
  });

  it('returns null when the product does not exist', async () => {
    mockFetch(404, {});
    await expect(getProductDetails('UNKNOWN')).resolves.toBeNull();
  });

  it('fails with a clear message when the response is malformed', async () => {
    mockFetch(200, { id: 'HP-15', price: '699.99' });
    await expect(getProductDetails('HP-15')).rejects.toThrow('Malformed product details response');
  });

  it('reports the ERP as unavailable when it answers with an error status', async () => {
    mockFetch(503, {});
    await expect(getProductDetails('HP-15')).rejects.toThrow(ErpUnavailableError);
  });

  it('reports the ERP as unavailable when it cannot be reached', async () => {
    jest.spyOn(global, 'fetch').mockRejectedValue(new TypeError('fetch failed'));
    await expect(getProductDetails('HP-15')).rejects.toThrow(ErpUnavailableError);
  });
});

describe('getProducts', () => {
  it('returns the parsed product list', async () => {
    const product = { id: 'BOOK-123', title: 'Clean Code', description: 'Craftsmanship', price: 12, category: 'Books', brand: 'Prentice Hall' };
    mockFetch(200, [product]);
    await expect(getProducts()).resolves.toEqual([product]);
  });

  it('accepts a product without a photo sent as "imageUrl": null', async () => {
    const product = { id: 'BOOK-123', title: 'Clean Code', price: 12, imageUrl: null };
    mockFetch(200, [product]);
    await expect(getProducts()).resolves.toEqual([product]);
  });

  it('reports the ERP as unavailable when the product list answers 404', async () => {
    mockFetch(404, {});
    await expect(getProducts()).rejects.toThrow(ErpUnavailableError);
  });

  it('reports the ERP as unavailable when it answers with an error status', async () => {
    mockFetch(503, {});
    await expect(getProducts()).rejects.toThrow(ErpUnavailableError);
  });

  it('reports the ERP as unavailable when it cannot be reached', async () => {
    jest.spyOn(global, 'fetch').mockRejectedValue(new TypeError('fetch failed'));
    await expect(getProducts()).rejects.toThrow(ErpUnavailableError);
  });
});

describe('getPromotionDetails', () => {
  it('reports the ERP as unavailable when it answers with an error status', async () => {
    mockFetch(503, {});
    await expect(getPromotionDetails()).rejects.toThrow(ErpUnavailableError);
  });
});

describe('getTaxDetails', () => {
  it('fails with a clear message when the tax rate is missing', async () => {
    mockFetch(200, { id: 'US', countryName: 'United States' });
    await expect(getTaxDetails('US')).rejects.toThrow('Malformed tax details (country US) response');
  });
});

// A fetch that only settles when the caller aborts it, like an ERP that never answers.
function hangingFetch(_input: string | URL | Request, init?: RequestInit): Promise<Response> {
  return new Promise((_resolve, reject) => {
    init?.signal?.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError')));
  });
}

describe('ERP resilience', () => {
  const originalTimeout = process.env.EXTERNAL_TIMEOUT_MS;

  beforeEach(() => {
    process.env.EXTERNAL_TIMEOUT_MS = '100';
  });

  afterEach(() => {
    if (originalTimeout === undefined) {
      delete process.env.EXTERNAL_TIMEOUT_MS;
    } else {
      process.env.EXTERNAL_TIMEOUT_MS = originalTimeout;
    }
  });

  it('does not retry a missing product', async () => {
    mockFetch(404, {});
    await expect(getProductDetails('UNKNOWN')).resolves.toBeNull();
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it('retries a 5xx and succeeds when the ERP recovers', async () => {
    jest
      .spyOn(global, 'fetch')
      .mockResolvedValueOnce(new Response('{}', { status: 503 }))
      .mockResolvedValueOnce(new Response('{}', { status: 503 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ id: 'HP-15', price: 699.99 }), { status: 200 }));
    await expect(getProductDetails('HP-15')).resolves.toEqual({ id: 'HP-15', price: 699.99 });
    expect(fetch).toHaveBeenCalledTimes(3);
  });

  it('gives up after 3 attempts', async () => {
    mockFetch(503, {});
    await expect(getProductDetails('HP-15')).rejects.toThrow(ErpUnavailableError);
    expect(fetch).toHaveBeenCalledTimes(3);
  });

  it('times out a slow ERP and reports it as unavailable', async () => {
    const fetchSpy = jest.spyOn(global, 'fetch').mockImplementation(hangingFetch);
    const started = Date.now();
    await expect(getProductDetails('HP-15')).rejects.toThrow(ErpUnavailableError);
    expect(fetchSpy).toHaveBeenCalledTimes(3);
    expect(fetchSpy.mock.calls.every(([, init]) => init?.signal?.aborted)).toBe(true);
    expect(Date.now() - started).toBeLessThan(3000);
  });

  it('opens the breaker and then fails fast without calling the ERP', async () => {
    mockFetch(503, {});
    await expect(getProducts()).rejects.toThrow(ErpUnavailableError);
    await expect(getProducts()).rejects.toThrow(ErpUnavailableError);
    const callsWhenOpened = jest.mocked(fetch).mock.calls.length;

    await expect(getProducts()).rejects.toThrow(ErpUnavailableError);
    expect(fetch).toHaveBeenCalledTimes(callsWhenOpened);
  });
});

describe('pay', () => {
  it('posts the amount and token and returns an approved payment with its reference', async () => {
    const fetchSpy = jest.spyOn(global, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ status: 'APPROVED', paymentReference: 'PAY-1', amount: 21.5, reason: null, extra: 'x' }), { status: 200 })
    );
    await expect(pay(new Decimal('21.499'), 'tok_approved')).resolves.toEqual({
      status: 'APPROVED',
      paymentReference: 'PAY-1',
      amount: 21.5,
      reason: null,
    });
    const call = fetchSpy.mock.calls[0];
    const init = call?.[1];
    expect(call?.[0]).toBe('http://localhost:9001/payment/api/payments');
    expect(init?.method).toBe('POST');
    expect(JSON.parse(init?.body as string)).toEqual({ amount: 21.5, paymentToken: 'tok_approved' });
  });

  it('returns a declined payment as an answer', async () => {
    mockFetch(200, { status: 'DECLINED', paymentReference: null, amount: null, reason: 'Card declined' });
    await expect(pay(new Decimal(10), 'tok_declined')).resolves.toMatchObject({ status: 'DECLINED' });
  });

  it('reports the provider as unavailable on an error status, without retrying', async () => {
    const fetchSpy = jest.spyOn(global, 'fetch').mockResolvedValue(new Response('{}', { status: 503 }));
    await expect(pay(new Decimal(10), 'tok_unavailable')).rejects.toThrow(PaymentUnavailableError);
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });

  it('reports the provider as unavailable when it cannot be reached', async () => {
    jest.spyOn(global, 'fetch').mockRejectedValue(new TypeError('fetch failed'));
    await expect(pay(new Decimal(10), 'tok_approved')).rejects.toThrow(PaymentUnavailableError);
  });

  it('reports the provider as unavailable when the response is malformed', async () => {
    mockFetch(200, { paymentReference: 'PAY-1' });
    await expect(pay(new Decimal(10), 'tok_approved')).rejects.toThrow(PaymentUnavailableError);
  });
});
