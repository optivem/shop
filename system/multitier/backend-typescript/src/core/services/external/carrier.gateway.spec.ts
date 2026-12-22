import * as http from 'node:http';
import type { AddressInfo } from 'node:net';
import type { ConfigService } from '@nestjs/config';
import { CarrierGateway } from './carrier.gateway';
import { CarrierUnavailableException } from '../../exceptions/carrier-unavailable.exception';

// Runs the gateway against a real HTTP server on a random port, so fetch, status handling and
// timeouts all run for real.
type Handler = (res: http.ServerResponse) => void;

describe('CarrierGateway', () => {
  let server: http.Server;
  let handler: Handler;
  let requests: { method?: string; path?: string; body: string }[];
  let keys: (string | string[] | undefined)[];
  let carrierGateway: CarrierGateway;

  beforeEach(async () => {
    requests = [];
    keys = [];
    server = http.createServer((req, res) => {
      let body = '';
      req.on('data', (chunk: Buffer) => (body += chunk.toString()));
      req.on('end', () => {
        requests.push({ method: req.method, path: req.url, body });
        keys.push(req.headers['idempotency-key']);
        handler(res);
      });
    });
    await new Promise<void>((resolve) => server.listen(0, resolve));
    const { port } = server.address() as AddressInfo;
    const config: Record<string, string> = {
      CARRIER_API_URL: `http://localhost:${port}/carrier`,
      EXTERNAL_TIMEOUT_MS: '200',
    };
    const configService = {
      get: (key: string, defaultValue?: string) => config[key] ?? defaultValue,
    } as unknown as ConfigService;
    carrierGateway = new CarrierGateway(configService);
  });

  afterEach(async () => {
    server.closeAllConnections();
    await new Promise<void>((resolve) => server.close(() => resolve()));
  });

  const respond =
    (status: number, body: unknown = {}): Handler =>
    (res) => {
      res.writeHead(status, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify(body));
    };

  describe('createShipment', () => {
    it('posts the order number and returns the tracking number', async () => {
      handler = respond(201, {
        trackingNumber: 'TRK-000001',
        orderNumber: 'ORD-1',
        status: 'IN_TRANSIT',
      });

      const shipment = await carrierGateway.createShipment('ORD-1');

      expect(shipment.trackingNumber).toBe('TRK-000001');
      expect(requests).toEqual([
        {
          method: 'POST',
          path: '/carrier/api/shipments',
          body: JSON.stringify({ orderNumber: 'ORD-1' }),
        },
      ]);
      expect(keys).toEqual(['ORD-1']);
    });

    it.each([200, 400, 404, 503])(
      'reports the carrier as unavailable on status %i, without retrying',
      async (status) => {
        handler = respond(status, {
          trackingNumber: 'TRK-000001',
          status: 'IN_TRANSIT',
        });

        await expect(
          carrierGateway.createShipment('ORD-1'),
        ).rejects.toMatchObject({
          name: 'CarrierUnavailableException',
          operation: 'shipping',
        });
        expect(requests).toHaveLength(1);
      },
    );

    it('reports the carrier as unavailable when it does not answer in time', async () => {
      handler = () => undefined;

      await expect(carrierGateway.createShipment('ORD-1')).rejects.toThrow(
        CarrierUnavailableException,
      );
      expect(requests).toHaveLength(2);
    });

    it('repeats a create that timed out once, with the same key, to learn the tracking number', async () => {
      handler = (res) => {
        if (requests.length > 1) {
          respond(201, { trackingNumber: 'TRK-000001' })(res);
        }
      };

      await expect(
        carrierGateway.createShipment('ORD-1'),
      ).resolves.toMatchObject({ trackingNumber: 'TRK-000001' });
      expect(keys).toEqual(['ORD-1', 'ORD-1']);
    });

    it('accepts a tracking number as long as the column that stores it', async () => {
      const trackingNumber = 'T'.repeat(255);
      handler = respond(201, { trackingNumber, status: 'IN_TRANSIT' });

      await expect(
        carrierGateway.createShipment('ORD-1'),
      ).resolves.toMatchObject({ trackingNumber });
    });

    it.each([
      ['missing', undefined],
      ['blank', '  '],
      ['a number', 123],
      ['too long to store', 'T'.repeat(256)],
    ])(
      'refuses a tracking number that is %s',
      async (_case, trackingNumber) => {
        handler = respond(201, { trackingNumber, status: 'IN_TRANSIT' });

        await expect(carrierGateway.createShipment('ORD-1')).rejects.toThrow(
          CarrierUnavailableException,
        );
      },
    );
  });

  describe('cancelShipment', () => {
    it('posts to the cancel route of the shipment', async () => {
      handler = respond(200, { status: 'CANCELLED' });

      await expect(
        carrierGateway.cancelShipment('TRK/1'),
      ).resolves.toBeUndefined();
      expect(requests).toEqual([
        {
          method: 'POST',
          path: '/carrier/api/shipments/TRK%2F1/cancel',
          body: '',
        },
      ]);
    });

    it.each([404, 409, 503])('fails on status %i', async (status) => {
      handler = respond(status);

      await expect(
        carrierGateway.cancelShipment('TRK-1'),
      ).rejects.toMatchObject({ status });
    });
  });

  describe('getShipment', () => {
    it.each(['IN_TRANSIT', 'DELIVERED'])(
      'returns a shipment that is %s',
      async (status) => {
        handler = respond(200, { trackingNumber: 'TRK/1', status });

        await expect(carrierGateway.getShipment('TRK/1')).resolves.toEqual({
          trackingNumber: 'TRK/1',
          status,
        });
        expect(requests[0]).toMatchObject({
          method: 'GET',
          path: '/carrier/api/shipments/TRK%2F1',
        });
      },
    );

    it('retries a read that failed', async () => {
      handler = (res) =>
        requests.length === 1
          ? respond(503)(res)
          : respond(200, { status: 'DELIVERED' })(res);

      await expect(carrierGateway.getShipment('TRK-1')).resolves.toMatchObject({
        status: 'DELIVERED',
      });
      expect(requests).toHaveLength(2);
    });

    it('reports the carrier as unavailable for a tracking number it does not know', async () => {
      handler = respond(404);

      await expect(carrierGateway.getShipment('TRK-1')).rejects.toMatchObject({
        name: 'CarrierUnavailableException',
        operation: 'tracking',
      });
    });

    it.each([undefined, null, 'LOST', 1, '1'])(
      'refuses the status %p',
      async (status) => {
        handler = respond(200, { trackingNumber: 'TRK-1', status });

        await expect(carrierGateway.getShipment('TRK-1')).rejects.toThrow(
          CarrierUnavailableException,
        );
      },
    );
  });
});
