import { CarrierUnavailableError, cancelShipment, createShipment, getShipment } from '../lib/external';
import { resetExternalCallPolicies } from '../lib/resilience';

function mockCarrier(status: number, body: unknown) {
  return jest
    .spyOn(global, 'fetch')
    .mockImplementation(() => Promise.resolve(new Response(JSON.stringify(body), { status })));
}

afterEach(() => {
  jest.restoreAllMocks();
  resetExternalCallPolicies();
  delete process.env.CARRIER_API_URL;
  delete process.env.EXTERNAL_TIMEOUT_MS;
});

describe('createShipment', () => {
  it('posts the order number to the configured carrier and returns the tracking number', async () => {
    process.env.CARRIER_API_URL = 'http://carrier.test/carrier';
    const fetchSpy = mockCarrier(201, { trackingNumber: 'TRK-000001', orderNumber: 'ORD-1', status: 'IN_TRANSIT' });

    await expect(createShipment('ORD-1')).resolves.toEqual({ trackingNumber: 'TRK-000001', status: 'IN_TRANSIT' });

    const [url, init] = fetchSpy.mock.calls[0] ?? [];
    expect(url).toBe('http://carrier.test/carrier/api/shipments');
    expect(init?.method).toBe('POST');
    expect(JSON.parse(init?.body as string)).toEqual({ orderNumber: 'ORD-1' });
    expect(new Headers(init?.headers).get('Idempotency-Key')).toBe('ORD-1');
  });

  const neverAnswers = () => new Promise<Response>(() => undefined);

  it('repeats a create that timed out once, with the same key, to learn the tracking number', async () => {
    process.env.EXTERNAL_TIMEOUT_MS = '20';
    const fetchSpy = mockCarrier(201, { trackingNumber: 'TRK-000001' }).mockImplementationOnce(neverAnswers);

    await expect(createShipment('ORD-1')).resolves.toMatchObject({ trackingNumber: 'TRK-000001' });

    const keys = fetchSpy.mock.calls.map(([, init]) => new Headers(init?.headers).get('Idempotency-Key'));
    expect(keys).toEqual(['ORD-1', 'ORD-1']);
  });

  it('reports the carrier as unavailable when the repeat times out too', async () => {
    process.env.EXTERNAL_TIMEOUT_MS = '20';
    const fetchSpy = jest.spyOn(global, 'fetch').mockImplementation(neverAnswers);

    await expect(createShipment('ORD-1')).rejects.toThrow(CarrierUnavailableError);
    expect(fetchSpy).toHaveBeenCalledTimes(2);
  });

  it.each([200, 400, 404, 503])('reports the carrier as unavailable on status %i, without retrying', async (status) => {
    const fetchSpy = mockCarrier(status, { trackingNumber: 'TRK-000001', status: 'IN_TRANSIT' });
    await expect(createShipment('ORD-1')).rejects.toMatchObject({
      name: 'CarrierUnavailableError',
      operation: 'shipping',
    });
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });

  it('reports the carrier as unavailable when it cannot be reached', async () => {
    jest.spyOn(global, 'fetch').mockRejectedValue(new TypeError('fetch failed'));
    await expect(createShipment('ORD-1')).rejects.toThrow(CarrierUnavailableError);
  });

  it('accepts a tracking number as long as the column that stores it', async () => {
    const trackingNumber = 'T'.repeat(255);
    mockCarrier(201, { trackingNumber, status: 'IN_TRANSIT' });
    await expect(createShipment('ORD-1')).resolves.toMatchObject({ trackingNumber });
  });

  it.each([
    ['missing', undefined],
    ['blank', '  '],
    ['a number', 123],
    ['too long to store', 'T'.repeat(256)],
  ])('refuses a tracking number that is %s', async (_case, trackingNumber) => {
    mockCarrier(201, { trackingNumber, status: 'IN_TRANSIT' });
    await expect(createShipment('ORD-1')).rejects.toThrow(CarrierUnavailableError);
  });
});

describe('cancelShipment', () => {
  it('posts to the cancel route of the shipment', async () => {
    const fetchSpy = mockCarrier(200, { status: 'CANCELLED' });

    await expect(cancelShipment('TRK/1')).resolves.toBeUndefined();

    const [url, init] = fetchSpy.mock.calls[0] ?? [];
    expect(url).toBe('http://localhost:9001/carrier/api/shipments/TRK%2F1/cancel');
    expect(init?.method).toBe('POST');
  });

  it.each([404, 409, 503])('fails on status %i', async (status) => {
    mockCarrier(status, {});
    await expect(cancelShipment('TRK-1')).rejects.toMatchObject({ status });
  });
});

describe('getShipment', () => {
  it.each(['IN_TRANSIT', 'DELIVERED'])('returns a shipment that is %s', async (status) => {
    const fetchSpy = mockCarrier(200, { trackingNumber: 'TRK/1', orderNumber: null, status });

    await expect(getShipment('TRK/1')).resolves.toEqual({ trackingNumber: 'TRK/1', status });

    expect(fetchSpy.mock.calls[0]?.[0]).toBe('http://localhost:9001/carrier/api/shipments/TRK%2F1');
  });

  it('retries a read that failed', async () => {
    const fetchSpy = mockCarrier(200, { status: 'DELIVERED' }).mockResolvedValueOnce(new Response('{}', { status: 503 }));
    await expect(getShipment('TRK-1')).resolves.toMatchObject({ status: 'DELIVERED' });
    expect(fetchSpy).toHaveBeenCalledTimes(2);
  });

  it('reports the carrier as unavailable for a tracking number it does not know', async () => {
    mockCarrier(404, {});
    await expect(getShipment('TRK-1')).rejects.toMatchObject({
      name: 'CarrierUnavailableError',
      operation: 'tracking',
    });
  });

  it.each([undefined, null, 'LOST', 1, '1'])('refuses the status %p', async (status) => {
    mockCarrier(200, { trackingNumber: 'TRK-1', status });
    await expect(getShipment('TRK-1')).rejects.toThrow(CarrierUnavailableError);
  });
});
