import { Logger } from '@nestjs/common';
import Decimal from 'decimal.js';
import type { EntityManager, Repository } from 'typeorm';
import { Order } from '../entities/order.entity';
import { OrderStatus } from '../entities/order-status.enum';
import { PlaceOrderRequest } from '../dtos/place-order-request.dto';
import { ShippingAddressRequest } from '../dtos/shipping-address.dto';
import { ValidationException } from '../exceptions/validation.exception';
import { ConcurrentModificationException } from '../exceptions/concurrent-modification.exception';
import { NotExistValidationException } from '../exceptions/not-exist-validation.exception';
import { PaymentUnavailableException } from '../exceptions/payment-unavailable.exception';
import { OrderService } from './order.service';
import type { ErpGateway } from './external/erp.gateway';
import type { TaxGateway } from './external/tax.gateway';
import type { ClockGateway } from './external/clock.gateway';
import type { PaymentGateway } from './external/payment.gateway';
import type { CarrierGateway } from './external/carrier.gateway';
import { CarrierUnavailableException } from '../exceptions/carrier-unavailable.exception';
import { ShipmentTracker } from './shipment-tracker';
import { CarrierShipmentStatus } from '../dtos/external/carrier-shipment-response.dto';
import type { CouponService } from './coupon.service';
import { IdempotencyKeyStore } from './idempotency-key.store';
import { IdempotencyKey } from '../entities/idempotency-key.entity';
import { QueryFailedError } from 'typeorm';
import type { CurrentUser } from '../../auth/current-user';
import type { OrderPlacedOutbox } from '../outbox/order-placed.outbox';

const CUSTOMER: CurrentUser = {
  subject: 'sub-customer',
  username: 'customer1',
  admin: false,
  email: null,
  firstName: null,
  lastName: null,
  country: null,
};
const OTHER_CUSTOMER: CurrentUser = {
  subject: 'sub-other',
  username: 'customer2',
  admin: false,
  email: null,
  firstName: null,
  lastName: null,
  country: null,
};
const ADMIN: CurrentUser = {
  subject: 'sub-admin',
  username: 'admin1',
  admin: true,
  email: null,
  firstName: null,
  lastName: null,
  country: null,
};

const NORMAL_TIME = new Date('2025-06-15T10:00:00Z');
const DEC_31_YEAR_END_BLACKOUT = new Date('2025-12-31T23:59:00Z');
const DEC_31_CANCEL_BLACKOUT = new Date('2025-12-31T22:15:00Z');

describe('OrderService', () => {
  let service: OrderService;
  let orderPlacedOutbox: jest.Mocked<Pick<OrderPlacedOutbox, 'append'>>;
  let orderRepository: jest.Mocked<
    Pick<
      Repository<Order>,
      'save' | 'update' | 'findOne' | 'find' | 'count' | 'query'
    >
  > & {
    manager: Pick<EntityManager, 'transaction' | 'withRepository'>;
  };
  let erpGateway: jest.Mocked<
    Pick<ErpGateway, 'getProductDetails' | 'getPromotionDetails'>
  >;
  let clockGateway: jest.Mocked<Pick<ClockGateway, 'getCurrentTime'>>;
  let taxGateway: jest.Mocked<Pick<TaxGateway, 'getTaxDetails'>>;
  let paymentGateway: jest.Mocked<Pick<PaymentGateway, 'pay'>>;
  let carrierGateway: jest.Mocked<
    Pick<CarrierGateway, 'createShipment' | 'cancelShipment' | 'getShipment'>
  >;
  let couponService: jest.Mocked<Pick<CouponService, 'getDiscount'>>;
  let idempotencyKeys: jest.Mocked<
    Pick<IdempotencyKeyStore, 'find' | 'findLive' | 'claim'>
  >;

  beforeEach(() => {
    orderRepository = {
      save: jest.fn(),
      update: jest.fn().mockResolvedValue({ affected: 1 }),
      findOne: jest.fn(),
      find: jest.fn(),
      count: jest.fn().mockResolvedValue(1),
      query: jest.fn(),
      // Runs the transaction inline against the same mocked repository.
      manager: {
        transaction: jest.fn(
          (work: (manager: EntityManager) => Promise<unknown>) =>
            work(orderRepository.manager as EntityManager),
        ),
        withRepository: jest.fn(() => orderRepository),
      } as unknown as Pick<EntityManager, 'transaction' | 'withRepository'>,
    };
    erpGateway = {
      getProductDetails: jest.fn(),
      getPromotionDetails: jest.fn(),
    };
    clockGateway = { getCurrentTime: jest.fn() };
    taxGateway = { getTaxDetails: jest.fn() };
    paymentGateway = {
      pay: jest.fn().mockResolvedValue({
        status: 'APPROVED',
        paymentReference: 'PAY-1',
      }),
    };
    carrierGateway = {
      createShipment: jest.fn(),
      cancelShipment: jest.fn(),
      getShipment: jest.fn(),
    };
    couponService = { getDiscount: jest.fn() };
    idempotencyKeys = {
      find: jest.fn().mockResolvedValue(null),
      findLive: jest.fn().mockResolvedValue(null),
      claim: jest.fn().mockResolvedValue(undefined),
    };

    orderPlacedOutbox = { append: jest.fn().mockResolvedValue(undefined) };

    service = new OrderService(
      orderRepository as unknown as Repository<Order>,
      erpGateway as unknown as ErpGateway,
      clockGateway as unknown as ClockGateway,
      taxGateway as unknown as TaxGateway,
      couponService as unknown as CouponService,
      idempotencyKeys as unknown as IdempotencyKeyStore,
      orderPlacedOutbox,
      paymentGateway as unknown as PaymentGateway,
      carrierGateway as unknown as CarrierGateway,
      new ShipmentTracker(
        orderRepository as unknown as Repository<Order>,
        carrierGateway as unknown as CarrierGateway,
      ),
    );
  });

  describe('placeOrder', () => {
    it('returns order number starting with ORD- and saves correct pricing', async () => {
      givenNormalTime();
      givenProductExists('BOOK-123', 10);
      givenNoPromotion();
      givenNoDiscount();
      givenTaxRate('US', 0.1);
      orderRepository.save.mockResolvedValue({} as Order);

      const response = await service.placeOrder(
        buildRequest('BOOK-123', 2, 'US'),
        CUSTOMER,
      );

      expect(response.orderNumber).toMatch(/^ORD-/);
      assertSavedOrder(response.orderNumber);
    });

    it('throws when ordered on year-end blackout', async () => {
      clockGateway.getCurrentTime.mockResolvedValue(DEC_31_YEAR_END_BLACKOUT);

      await expect(
        service.placeOrder(buildRequest('BOOK-123', 1, 'US'), CUSTOMER),
      ).rejects.toThrow('December 31');
    });

    it('throws when the quantity is above the stock', async () => {
      givenNormalTime();
      erpGateway.getProductDetails.mockResolvedValue({
        price: 10,
        availableQuantity: 2,
      });

      const error = await service
        .placeOrder(buildRequest('BOOK-123', 3, 'US'), CUSTOMER)
        .catch((e: unknown) => e);

      expect(error).toBeInstanceOf(ValidationException);
      expect((error as ValidationException).fieldName).toBe('quantity');
      expect((error as ValidationException).message).toBe(
        'Only 2 units are in stock',
      );
    });

    it('uses the singular when one unit is in stock', async () => {
      givenNormalTime();
      erpGateway.getProductDetails.mockResolvedValue({
        price: 10,
        availableQuantity: 1,
      });

      const error = await service
        .placeOrder(buildRequest('BOOK-123', 2, 'US'), CUSTOMER)
        .catch((e: unknown) => e);

      expect((error as ValidationException).message).toBe(
        'Only 1 unit is in stock',
      );
    });

    it('throws when SKU is unknown', async () => {
      givenNormalTime();
      erpGateway.getProductDetails.mockResolvedValue(null);

      const error = await service
        .placeOrder(buildRequest('UNKNOWN', 1, 'US'), CUSTOMER)
        .catch((e: unknown) => e);

      expect(error).toBeInstanceOf(ValidationException);
      expect((error as ValidationException).fieldName).toBe('sku');
    });

    it('throws when country is unknown', async () => {
      givenNormalTime();
      givenProductExists('BOOK-123', 10);
      givenNoPromotion();
      givenNoDiscount();
      taxGateway.getTaxDetails.mockResolvedValue(null);

      const error = await service
        .placeOrder(buildRequest('BOOK-123', 1, 'XX'), CUSTOMER)
        .catch((e: unknown) => e);

      expect(error).toBeInstanceOf(ValidationException);
      expect((error as ValidationException).fieldName).toBe('country');
    });
  });

  describe('placeOrder payment', () => {
    beforeEach(() => {
      givenNormalTime();
      givenProductExists('BOOK-123', 10);
      givenNoPromotion();
      givenTaxRate('US', 0.1);
      orderRepository.save.mockResolvedValue({} as Order);
    });

    it('takes the total with the default token and stores the payment reference', async () => {
      givenNoDiscount();

      await service.placeOrder(buildRequest('BOOK-123', 2, 'US'), CUSTOMER);

      expect(paymentGateway.pay).toHaveBeenCalledWith(22, 'tok_approved');
      expect(orderRepository.save).toHaveBeenCalledWith(
        expect.objectContaining({ paymentReference: 'PAY-1' }),
      );
    });

    it('passes the request token to the provider unchanged', async () => {
      givenNoDiscount();
      const request = buildRequest('BOOK-123', 1, 'US');
      request.paymentToken = 'tok_custom';

      await service.placeOrder(request, CUSTOMER);

      expect(paymentGateway.pay).toHaveBeenCalledWith(11, 'tok_custom');
    });

    it('places no order when the payment is declined', async () => {
      givenNoDiscount();
      paymentGateway.pay.mockResolvedValue({
        status: 'DECLINED',
        reason: 'Card declined',
      });

      const error = await service
        .placeOrder(buildRequest('BOOK-123', 1, 'US'), CUSTOMER)
        .catch((e: unknown) => e);

      expect(error).toBeInstanceOf(ValidationException);
      expect((error as ValidationException).message).toBe(
        'Payment was declined',
      );
      expect(orderRepository.save).not.toHaveBeenCalled();
      expect(orderPlacedOutbox.append).not.toHaveBeenCalled();
    });

    it('places no order when the provider is unavailable', async () => {
      givenNoDiscount();
      paymentGateway.pay.mockRejectedValue(
        new PaymentUnavailableException('down'),
      );

      await expect(
        service.placeOrder(buildRequest('BOOK-123', 1, 'US'), CUSTOMER),
      ).rejects.toThrow(PaymentUnavailableException);
      expect(orderRepository.save).not.toHaveBeenCalled();
    });

    it('takes no payment for a free order', async () => {
      givenNoDiscount();
      erpGateway.getPromotionDetails.mockResolvedValue({
        promotionActive: true,
        discount: 0,
      });

      await service.placeOrder(buildRequest('BOOK-123', 1, 'US'), CUSTOMER);

      expect(paymentGateway.pay).not.toHaveBeenCalled();
      expect(orderRepository.save).toHaveBeenCalledWith(
        expect.objectContaining({ paymentReference: null }),
      );
    });
  });

  describe('placeOrder with a shipping address', () => {
    const address = {
      firstName: 'Ana',
      lastName: 'Novak',
      street: 'Main St 1',
      postalCode: '10115',
      city: 'Berlin',
      country: 'DE',
    };

    function addressRequest(): PlaceOrderRequest {
      const request = new PlaceOrderRequest();
      request.sku = 'BOOK-123';
      request.quantity = 1;
      request.shippingAddress = Object.assign(
        new ShippingAddressRequest(),
        address,
      );
      return request;
    }

    it("taxes at the address's country and stores the address", async () => {
      givenNormalTime();
      givenProductExists('BOOK-123', 50);
      givenNoPromotion();
      givenNoDiscount();
      givenTaxRate('DE', 0.19);

      await service.placeOrder(addressRequest(), CUSTOMER);

      expect(taxGateway.getTaxDetails).toHaveBeenCalledWith('DE');
      const [saved] = orderRepository.save.mock.calls.at(-1) ?? [];
      const order = saved as Order;
      expect(order.country).toBe('DE');
      expect(order.shippingAddress).toEqual(address);
      expect(order.totalPrice.toFixed(2)).toBe('59.50');
    });

    it('reports an unknown address country on shippingAddress.country', async () => {
      givenNormalTime();
      givenProductExists('BOOK-123', 50);
      givenNoPromotion();
      givenNoDiscount();
      taxGateway.getTaxDetails.mockResolvedValue(null);

      const error = await service
        .placeOrder(addressRequest(), CUSTOMER)
        .catch((e: unknown) => e);

      expect(error).toBeInstanceOf(ValidationException);
      expect((error as ValidationException).fieldName).toBe(
        'shippingAddress.country',
      );
      expect((error as ValidationException).message).toBe(
        'Country does not exist: DE',
      );
    });

    it('stores no address for a Quick order', async () => {
      givenNormalTime();
      givenProductExists('BOOK-123', 10);
      givenNoPromotion();
      givenNoDiscount();
      givenTaxRate('US', 0.1);

      await service.placeOrder(buildRequest('BOOK-123', 2, 'US'), CUSTOMER);

      const [saved] = orderRepository.save.mock.calls.at(-1) ?? [];
      expect((saved as Order).shippingAddress).toBeNull();
    });

    it('fingerprints the address, so a changed address is a different request', () => {
      const changed = addressRequest();
      if (changed.shippingAddress) changed.shippingAddress.city = 'Munich';
      expect(IdempotencyKeyStore.fingerprint(changed)).not.toBe(
        IdempotencyKeyStore.fingerprint(addressRequest()),
      );
    });

    it('returns the address in the order details', async () => {
      const order = placedOrder('ORD-001');
      order.owner = CUSTOMER.subject;
      order.shippingAddress = address;
      orderRepository.findOne.mockResolvedValue(order);

      const details = await service.getOrder('ORD-001', CUSTOMER);

      expect(details.shippingAddress).toEqual(address);
    });
  });

  describe('shipOrder', () => {
    it('hands the order to the carrier and stores its tracking number', async () => {
      const order = placedOrder('ORD-001');
      order.version = '3';
      orderRepository.findOne.mockResolvedValue(order);
      carrierGateway.createShipment.mockResolvedValue({
        trackingNumber: 'TRK-000001',
      });

      await service.shipOrder('ORD-001');

      expect(carrierGateway.createShipment).toHaveBeenCalledWith('ORD-001');
      expect(orderRepository.update).toHaveBeenCalledWith(
        expect.objectContaining({ version: '3' }),
        expect.objectContaining({
          status: OrderStatus.SHIPPED,
          trackingNumber: 'TRK-000001',
        }),
      );
    });

    it.each([
      OrderStatus.SHIPPED,
      OrderStatus.CANCELLED,
      OrderStatus.DELIVERED,
    ])(
      'refuses an order that is %s without asking the carrier',
      async (status) => {
        const order = placedOrder('ORD-001');
        order.status = status;
        orderRepository.findOne.mockResolvedValue(order);

        await expect(service.shipOrder('ORD-001')).rejects.toThrow(
          new ValidationException(
            'Order cannot be shipped in its current status',
          ),
        );
        expect(carrierGateway.createShipment).not.toHaveBeenCalled();
      },
    );

    it('leaves the order placed when the carrier is unavailable', async () => {
      orderRepository.findOne.mockResolvedValue(placedOrder('ORD-001'));
      carrierGateway.createShipment.mockRejectedValue(
        new CarrierUnavailableException('shipping', 'down'),
      );

      await expect(service.shipOrder('ORD-001')).rejects.toBeInstanceOf(
        CarrierUnavailableException,
      );
      expect(orderRepository.update).not.toHaveBeenCalled();
    });

    const givenShipment = () => {
      orderRepository.findOne.mockResolvedValue(placedOrder('ORD-001'));
      carrierGateway.createShipment.mockResolvedValue({
        trackingNumber: 'TRK-000001',
      });
    };

    /** The row found when it is locked to release the shipment. */
    const givenShippedMeanwhile = () => {
      const shipped = placedOrder('ORD-001');
      shipped.status = OrderStatus.SHIPPED;
      shipped.trackingNumber = 'TRK-000001';
      orderRepository.findOne
        .mockResolvedValueOnce(placedOrder('ORD-001'))
        .mockResolvedValue(shipped);
    };

    const updatesNothing = () =>
      orderRepository.update.mockResolvedValueOnce({
        affected: 0,
        raw: [],
        generatedMaps: [],
      });

    it('keeps a change made during the carrier call, and cancels the shipment', async () => {
      givenShipment();
      updatesNothing();

      await expect(service.shipOrder('ORD-001')).rejects.toBeInstanceOf(
        ConcurrentModificationException,
      );
      expect(orderRepository.findOne).toHaveBeenCalledWith({
        where: { orderNumber: 'ORD-001' },
        lock: { mode: 'pessimistic_write' },
      });
      expect(orderRepository.update).toHaveBeenLastCalledWith(
        { orderNumber: 'ORD-001' },
        { version: expect.any(Function) as unknown },
      );
      expect(carrierGateway.cancelShipment).toHaveBeenCalledWith('TRK-000001');
    });

    it('cancels the shipment when the shipped order cannot be saved', async () => {
      givenShipment();
      orderRepository.update.mockRejectedValueOnce(new Error('database down'));

      await expect(service.shipOrder('ORD-001')).rejects.toThrow(
        'database down',
      );
      expect(carrierGateway.cancelShipment).toHaveBeenCalledWith('TRK-000001');
    });

    it('does not cancel when the order cannot be locked, and logs it', async () => {
      givenShipment();
      orderRepository.findOne
        .mockReset()
        .mockResolvedValueOnce(placedOrder('ORD-001'))
        .mockRejectedValue(new Error('database still down'));
      orderRepository.update.mockRejectedValueOnce(new Error('database down'));
      const log = jest
        .spyOn(Logger.prototype, 'error')
        .mockImplementation(() => undefined);

      await expect(service.shipOrder('ORD-001')).rejects.toThrow(
        'database down',
      );
      expect(carrierGateway.cancelShipment).not.toHaveBeenCalled();
      expect(log).toHaveBeenCalledWith(
        'Could not update order ORD-001 while releasing shipment TRK-000001',
        expect.stringContaining('database still down'),
      );
      log.mockRestore();
    });

    it('keeps the shipment when another request already shipped the order with it', async () => {
      givenShipment();
      givenShippedMeanwhile();
      updatesNothing();

      await expect(service.shipOrder('ORD-001')).rejects.toBeInstanceOf(
        ConcurrentModificationException,
      );
      expect(carrierGateway.cancelShipment).not.toHaveBeenCalled();
    });

    it('reports the original error when the carrier refuses the cancel', async () => {
      givenShipment();
      updatesNothing();
      carrierGateway.cancelShipment.mockRejectedValue(new Error('refused'));
      const log = jest
        .spyOn(Logger.prototype, 'error')
        .mockImplementation(() => undefined);

      await expect(service.shipOrder('ORD-001')).rejects.toBeInstanceOf(
        ConcurrentModificationException,
      );
      expect(log).toHaveBeenCalledWith(
        'Failed to cancel shipment TRK-000001 of order ORD-001 at the carrier',
        expect.stringContaining('refused'),
      );
      log.mockRestore();
    });

    it('never leaves the order shipped with a shipment that a failed concurrent ship cancelled', async () => {
      const row = placedOrder('ORD-001');
      row.version = '3';
      const bump = () => (row.version = String(Number(row.version) + 1));
      orderRepository.findOne.mockImplementation(() =>
        Promise.resolve(Object.assign(new Order(), row)),
      );
      orderRepository.update.mockImplementation((criteria, patch) => {
        const { version } = criteria as { version?: string };
        const { status, trackingNumber } = patch as Partial<Order>;
        const matches = version === undefined || version === row.version;
        if (matches) {
          bump();
          Object.assign(row, status && { status, trackingNumber });
        }
        return Promise.resolve({
          affected: matches ? 1 : 0,
          raw: [],
          generatedMaps: [],
        });
      });
      // B's answer to the create is held back until A has failed and compensated.
      let answerB: () => void = () => undefined;
      let bAsked: () => void = () => undefined;
      const bIsAsking = new Promise<void>((resolve) => (bAsked = resolve));
      carrierGateway.createShipment
        .mockResolvedValue({ trackingNumber: 'TRK-000001' })
        .mockImplementationOnce(() => {
          bAsked();
          return new Promise((resolve) => {
            answerB = () => resolve({ trackingNumber: 'TRK-000001' });
          });
        });

      const b = service.shipOrder('ORD-001').catch((e: unknown) => e);
      await bIsAsking;
      orderRepository.update.mockRejectedValueOnce(
        new Error('connection lost'),
      );
      await expect(service.shipOrder('ORD-001')).rejects.toThrow(
        'connection lost',
      );
      answerB();

      expect(await b).toBeInstanceOf(ConcurrentModificationException);
      expect(carrierGateway.cancelShipment).toHaveBeenCalledWith('TRK-000001');
      expect(row.status).toBe(OrderStatus.PLACED);
    });

    it('reports an order that does not exist', async () => {
      orderRepository.findOne.mockResolvedValue(null);

      await expect(service.shipOrder('ORD-999')).rejects.toBeInstanceOf(
        NotExistValidationException,
      );
      expect(carrierGateway.createShipment).not.toHaveBeenCalled();
    });
  });

  describe('viewing and tracking a shipment', () => {
    const NOT_SHIPPED = [
      OrderStatus.PLACED,
      OrderStatus.CANCELLED,
      OrderStatus.DELIVERED,
    ];

    function givenOrder(status: OrderStatus, trackingNumber: string | null) {
      const order = placedOrder('ORD-001');
      order.id = 7;
      order.status = status;
      order.trackingNumber = trackingNumber;
      orderRepository.findOne.mockResolvedValue(order);
    }

    const givenCarrierReports = (status: CarrierShipmentStatus) =>
      carrierGateway.getShipment.mockResolvedValue({ status });

    const givenCarrierUnavailable = () =>
      carrierGateway.getShipment.mockRejectedValue(
        new CarrierUnavailableException('tracking', 'down'),
      );

    it('shows a shipped order in transit as shipped, with its tracking number', async () => {
      givenOrder(OrderStatus.SHIPPED, 'TRK-000001');
      givenCarrierReports(CarrierShipmentStatus.IN_TRANSIT);

      await expect(service.getOrder('ORD-001', CUSTOMER)).resolves.toEqual(
        expect.objectContaining({
          status: OrderStatus.SHIPPED,
          trackingNumber: 'TRK-000001',
        }),
      );
      expect(orderRepository.update).not.toHaveBeenCalled();
    });

    it('moves the order to delivered once the carrier reports the delivery', async () => {
      givenOrder(OrderStatus.SHIPPED, 'TRK-000001');
      givenCarrierReports(CarrierShipmentStatus.DELIVERED);

      const details = await service.getOrder('ORD-001', CUSTOMER);

      expect(details.status).toBe(OrderStatus.DELIVERED);
      expect(orderRepository.update).toHaveBeenCalledWith(
        { id: 7, status: OrderStatus.SHIPPED },
        expect.objectContaining({ status: OrderStatus.DELIVERED }),
      );
    });

    it('shows the stored status when the carrier is unavailable', async () => {
      givenOrder(OrderStatus.SHIPPED, 'TRK-000001');
      givenCarrierUnavailable();

      const details = await service.getOrder('ORD-001', CUSTOMER);

      expect(details.status).toBe(OrderStatus.SHIPPED);
    });

    it.each(NOT_SHIPPED)(
      'does not ask the carrier about an order that is %s',
      async (status) => {
        givenOrder(status, null);

        const details = await service.getOrder('ORD-001', CUSTOMER);

        expect(details.status).toBe(status);
        expect(carrierGateway.getShipment).not.toHaveBeenCalled();
      },
    );

    it.each([CUSTOMER, ADMIN])(
      'tells $username where the shipment is',
      async (user) => {
        givenOrder(OrderStatus.SHIPPED, 'TRK-000001');
        givenCarrierReports(CarrierShipmentStatus.IN_TRANSIT);

        await expect(service.trackOrder('ORD-001', user)).resolves.toEqual({
          trackingNumber: 'TRK-000001',
          status: 'IN_TRANSIT',
        });
      },
    );

    it("reports another customer's shipment as a non-existent order", async () => {
      givenOrder(OrderStatus.SHIPPED, 'TRK-000001');

      await expect(
        service.trackOrder('ORD-001', OTHER_CUSTOMER),
      ).rejects.toBeInstanceOf(NotExistValidationException);
      expect(carrierGateway.getShipment).not.toHaveBeenCalled();
    });

    it('knows a delivered shipment without asking the carrier', async () => {
      givenOrder(OrderStatus.DELIVERED, 'TRK-000001');

      await expect(
        service.trackOrder('ORD-001', CUSTOMER),
      ).resolves.toMatchObject({ status: 'DELIVERED' });
      expect(carrierGateway.getShipment).not.toHaveBeenCalled();
    });

    it.each(NOT_SHIPPED)(
      'refuses to track an order that is %s without a shipment',
      async (status) => {
        givenOrder(status, null);

        await expect(service.trackOrder('ORD-001', CUSTOMER)).rejects.toThrow(
          new ValidationException('Order has no shipment to track'),
        );
      },
    );

    it('reports an unavailable carrier when tracking', async () => {
      givenOrder(OrderStatus.SHIPPED, 'TRK-000001');
      givenCarrierUnavailable();

      await expect(
        service.trackOrder('ORD-001', CUSTOMER),
      ).rejects.toBeInstanceOf(CarrierUnavailableException);
    });
  });

  describe('deliverOrder', () => {
    it('transitions status to DELIVERED', async () => {
      const order = placedOrder('ORD-001');
      orderRepository.findOne.mockResolvedValue(order);
      orderRepository.save.mockResolvedValue({} as Order);

      await service.deliverOrder('ORD-001');

      expect(order.status).toBe(OrderStatus.DELIVERED);
      expect(orderRepository.update).toHaveBeenCalled();
    });

    it('throws when order not found', async () => {
      orderRepository.findOne.mockResolvedValue(null);

      await expect(service.deliverOrder('ORD-999')).rejects.toBeInstanceOf(
        NotExistValidationException,
      );
    });

    it('throws when order already delivered', async () => {
      const order = placedOrder('ORD-001');
      order.status = OrderStatus.DELIVERED;
      orderRepository.findOne.mockResolvedValue(order);

      await expect(service.deliverOrder('ORD-001')).rejects.toThrow(
        'cannot be delivered',
      );
    });
  });

  describe('cancelOrder', () => {
    it('transitions status to CANCELLED', async () => {
      givenNormalTime();
      const order = placedOrder('ORD-001');
      orderRepository.findOne.mockResolvedValue(order);
      orderRepository.save.mockResolvedValue({} as Order);

      await service.cancelOrder('ORD-001', CUSTOMER);

      expect(order.status).toBe(OrderStatus.CANCELLED);
      expect(orderRepository.update).toHaveBeenCalled();
    });

    it('reports a concurrent modification when the version no longer matches', async () => {
      givenNormalTime();
      orderRepository.findOne.mockResolvedValue(placedOrder('ORD-001'));
      orderRepository.update.mockResolvedValue({ affected: 0 } as never);

      await expect(
        service.cancelOrder('ORD-001', CUSTOMER),
      ).rejects.toBeInstanceOf(ConcurrentModificationException);
    });

    it('throws during December 31 cancellation blackout', async () => {
      clockGateway.getCurrentTime.mockResolvedValue(DEC_31_CANCEL_BLACKOUT);

      await expect(service.cancelOrder('ORD-001', CUSTOMER)).rejects.toThrow(
        'December 31',
      );
    });

    it('throws when order already cancelled', async () => {
      givenNormalTime();
      const order = placedOrder('ORD-001');
      order.status = OrderStatus.CANCELLED;
      orderRepository.findOne.mockResolvedValue(order);

      await expect(service.cancelOrder('ORD-001', CUSTOMER)).rejects.toThrow(
        'already been cancelled',
      );
    });

    it('throws when order is delivered', async () => {
      givenNormalTime();
      const order = placedOrder('ORD-001');
      order.status = OrderStatus.DELIVERED;
      orderRepository.findOne.mockResolvedValue(order);

      await expect(service.cancelOrder('ORD-001', CUSTOMER)).rejects.toThrow(
        'cannot be cancelled in its current status',
      );
    });
  });

  describe('ownership', () => {
    it("reports another customer's order as non-existent on view and cancel", async () => {
      givenNormalTime();
      orderRepository.findOne.mockResolvedValue(placedOrder('ORD-001'));

      await expect(service.getOrder('ORD-001', OTHER_CUSTOMER)).rejects.toThrow(
        'Order ORD-001 does not exist.',
      );
      await expect(
        service.cancelOrder('ORD-001', OTHER_CUSTOMER),
      ).rejects.toBeInstanceOf(NotExistValidationException);
    });

    it('lets an admin view and cancel any order, including one without an owner', async () => {
      givenNormalTime();
      const order = placedOrder('ORD-001');
      order.owner = null;
      orderRepository.findOne.mockResolvedValue(order);
      orderRepository.save.mockResolvedValue({} as Order);

      await expect(service.getOrder('ORD-001', ADMIN)).resolves.toBeDefined();
      await service.cancelOrder('ORD-001', ADMIN);
      expect(order.status).toBe(OrderStatus.CANCELLED);
    });

    it('hides an order without an owner from customers', async () => {
      const order = placedOrder('ORD-001');
      order.owner = null;
      orderRepository.findOne.mockResolvedValue(order);

      await expect(
        service.getOrder('ORD-001', CUSTOMER),
      ).rejects.toBeInstanceOf(NotExistValidationException);
    });

    it("filters a customer's history by owner and shows the customer to admins", async () => {
      orderRepository.find.mockResolvedValue([placedOrder('ORD-001')]);

      await service.browseOrderHistory(undefined, CUSTOMER);
      expect(orderRepository.find).toHaveBeenLastCalledWith(
        expect.objectContaining({ where: { owner: CUSTOMER.subject } }),
      );

      const result = await service.browseOrderHistory(undefined, ADMIN);
      expect(orderRepository.find).toHaveBeenLastCalledWith(
        expect.objectContaining({ where: {} }),
      );
      expect(result.orders[0]?.customer).toBe('customer1');
    });
  });

  describe('browseOrderHistory customer filter', () => {
    it("filters an admin's history by the chosen customer's username", async () => {
      orderRepository.find.mockResolvedValue([]);

      await service.browseOrderHistory(
        'ORD-1',
        ADMIN,
        undefined,
        undefined,
        '  customer2 ',
      );

      const where = {
        orderNumber: expect.anything() as unknown,
        ownerName: 'customer2',
      };
      expect(orderRepository.count).toHaveBeenLastCalledWith({ where });
      expect(orderRepository.find).toHaveBeenLastCalledWith(
        expect.objectContaining({ where }),
      );
    });

    it('treats a blank customer filter as no filter', async () => {
      orderRepository.find.mockResolvedValue([]);

      await service.browseOrderHistory(
        undefined,
        ADMIN,
        undefined,
        undefined,
        '   ',
      );

      expect(orderRepository.count).toHaveBeenLastCalledWith({ where: {} });
    });

    it('ignores the customer filter for a customer', async () => {
      orderRepository.find.mockResolvedValue([]);

      await service.browseOrderHistory(
        undefined,
        CUSTOMER,
        undefined,
        undefined,
        'customer2',
      );

      expect(orderRepository.count).toHaveBeenLastCalledWith({
        where: { owner: CUSTOMER.subject },
      });
    });
  });

  describe('browseCustomers', () => {
    it('lists the usernames that have placed orders', async () => {
      orderRepository.query.mockResolvedValue([
        { owner_name: 'customer1' },
        { owner_name: 'customer2' },
      ]);

      await expect(service.browseCustomers()).resolves.toEqual([
        'customer1',
        'customer2',
      ]);
    });
  });

  describe('placeOrder with an Idempotency-Key', () => {
    beforeEach(() => {
      givenNormalTime();
      givenProductExists('BOOK-123', 10);
      givenNoPromotion();
      givenNoDiscount();
      givenTaxRate('US', 0.1);
      orderRepository.save.mockResolvedValue({} as Order);
    });

    it('places the order and claims the key in the same transaction', async () => {
      const response = await service.placeOrder(
        buildRequest('BOOK-123', 2, 'US'),
        CUSTOMER,
        'key-1',
      );

      expect(idempotencyKeys.claim).toHaveBeenCalledWith(
        {
          owner: CUSTOMER.subject,
          key: 'key-1',
          fingerprint: IdempotencyKeyStore.fingerprint(
            buildRequest('BOOK-123', 2, 'US'),
          ),
        },
        201,
        JSON.stringify({ orderNumber: response.orderNumber }),
        expect.any(Date),
        expect.anything(),
      );
      expect(orderRepository.save).toHaveBeenCalledTimes(1);
    });

    it('records the OrderPlaced event in the order transaction', async () => {
      const response = await service.placeOrder(
        buildRequest('BOOK-123', 2, 'US'),
        CUSTOMER,
      );

      expect(orderPlacedOutbox.append).toHaveBeenCalledWith(
        orderRepository.manager,
        expect.objectContaining({
          orderNumber: response.orderNumber,
          sku: 'BOOK-123',
          quantity: 2,
          placedAt: expect.any(String) as unknown,
        }),
      );
    });

    it.each([undefined, '', '   '])(
      'treats a missing or blank key (%p) as no key',
      async (key) => {
        await service.placeOrder(
          buildRequest('BOOK-123', 2, 'US'),
          CUSTOMER,
          key,
        );

        expect(idempotencyKeys.findLive).not.toHaveBeenCalled();
        expect(idempotencyKeys.claim).not.toHaveBeenCalled();
        expect(orderRepository.save).toHaveBeenCalledTimes(1);
      },
    );

    it('replays the stored response for the same key and request', async () => {
      idempotencyKeys.findLive.mockResolvedValue(
        storedKey(buildRequest('BOOK-123', 2, 'US'), 'ORD-ORIGINAL'),
      );

      const response = await service.placeOrder(
        buildRequest('BOOK-123', 2, 'US'),
        CUSTOMER,
        'key-1',
      );

      expect(response.orderNumber).toBe('ORD-ORIGINAL');
      expect(orderRepository.save).not.toHaveBeenCalled();
      expect(erpGateway.getProductDetails).not.toHaveBeenCalled();
    });

    it('rejects the same key with a different request', async () => {
      idempotencyKeys.findLive.mockResolvedValue(
        storedKey(buildRequest('BOOK-123', 1, 'US'), 'ORD-ORIGINAL'),
      );

      const error = await service
        .placeOrder(buildRequest('BOOK-123', 2, 'US'), CUSTOMER, 'key-1')
        .catch((e: unknown) => e);

      expect(error).toBeInstanceOf(ValidationException);
      expect((error as ValidationException).fieldName).toBeNull();
      expect((error as ValidationException).message).toBe(
        'Idempotency-Key has already been used with a different request',
      );
      expect(orderRepository.save).not.toHaveBeenCalled();
    });

    it('rejects a key longer than 255 characters on the header field', async () => {
      const error = await service
        .placeOrder(
          buildRequest('BOOK-123', 2, 'US'),
          CUSTOMER,
          'k'.repeat(256),
        )
        .catch((e: unknown) => e);

      expect(error).toBeInstanceOf(ValidationException);
      expect((error as ValidationException).fieldName).toBe('Idempotency-Key');
      expect((error as ValidationException).message).toBe(
        'Idempotency-Key must be at most 255 characters',
      );
    });

    it('answers from the winning row when a concurrent request claimed the key first', async () => {
      idempotencyKeys.claim.mockRejectedValue(uniqueViolation());
      idempotencyKeys.find.mockResolvedValue(
        storedKey(buildRequest('BOOK-123', 2, 'US'), 'ORD-WINNER'),
      );

      const response = await service.placeOrder(
        buildRequest('BOOK-123', 2, 'US'),
        CUSTOMER,
        'key-1',
      );

      expect(response.orderNumber).toBe('ORD-WINNER');
      expect(orderRepository.save).not.toHaveBeenCalled();
    });

    it('rethrows a failure that is not a key conflict, so the key stays free', async () => {
      orderRepository.save.mockRejectedValue(new Error('insert failed'));

      await expect(
        service.placeOrder(
          buildRequest('BOOK-123', 2, 'US'),
          CUSTOMER,
          'key-1',
        ),
      ).rejects.toThrow('insert failed');
      expect(idempotencyKeys.find).not.toHaveBeenCalled();
    });
  });

  describe('browseOrderHistory paging', () => {
    it('defaults to the first page of 50, newest first, and reports the totals', async () => {
      orderRepository.count.mockResolvedValue(120);
      orderRepository.find.mockResolvedValue([placedOrder('ORD-001')]);

      const result = await service.browseOrderHistory(undefined, ADMIN);

      expect(orderRepository.find).toHaveBeenLastCalledWith(
        expect.objectContaining({
          order: { orderTimestamp: 'DESC', id: 'DESC' },
          skip: 0,
          take: 50,
        }),
      );
      expect(result).toMatchObject({
        page: 1,
        size: 50,
        totalElements: 120,
        totalPages: 3,
      });
    });

    it('skips the row query for a page past the end', async () => {
      orderRepository.count.mockResolvedValue(3);

      const result = await service.browseOrderHistory(
        undefined,
        ADMIN,
        '2',
        '10',
      );

      expect(orderRepository.find).not.toHaveBeenCalled();
      expect(result.orders).toEqual([]);
      expect(result).toMatchObject({ page: 2, size: 10, totalPages: 1 });
    });

    it.each([
      ['0', undefined, 'page', 'Page must be 1 or greater'],
      ['abc', undefined, 'page', 'Page must be 1 or greater'],
      [undefined, '0', 'size', 'Page size must be between 1 and 100'],
      [undefined, '101', 'size', 'Page size must be between 1 and 100'],
    ])(
      'rejects page %p / size %p on field %s',
      async (page, size, field, message) => {
        const error = await service
          .browseOrderHistory(undefined, ADMIN, page, size)
          .catch((e: unknown) => e);

        expect(error).toBeInstanceOf(ValidationException);
        expect((error as ValidationException).fieldName).toBe(field);
        expect((error as ValidationException).message).toBe(message);
      },
    );
  });

  function storedKey(
    request: PlaceOrderRequest,
    orderNumber: string,
  ): IdempotencyKey {
    const row = new IdempotencyKey();
    row.owner = CUSTOMER.subject;
    row.key = 'key-1';
    row.requestHash = IdempotencyKeyStore.fingerprint(request);
    row.responseStatus = 201;
    row.responseBody = JSON.stringify({ orderNumber });
    row.createdAt = NORMAL_TIME;
    return row;
  }

  function uniqueViolation(): QueryFailedError {
    return new QueryFailedError('INSERT', [], {
      code: '23505',
      constraint: 'uq_idempotency_keys_owner_key',
    } as unknown as Error);
  }

  function givenNormalTime() {
    clockGateway.getCurrentTime.mockResolvedValue(NORMAL_TIME);
  }

  function givenProductExists(sku: string, price: number) {
    erpGateway.getProductDetails.mockResolvedValue({ price });
  }

  function givenNoPromotion() {
    erpGateway.getPromotionDetails.mockResolvedValue({
      promotionActive: false,
      discount: 1,
    });
  }

  function givenNoDiscount() {
    couponService.getDiscount.mockResolvedValue(new Decimal(0));
  }

  function givenTaxRate(_country: string, rate: number) {
    taxGateway.getTaxDetails.mockResolvedValue({ taxRate: rate });
  }

  function buildRequest(
    sku: string,
    quantity: number,
    country: string,
  ): PlaceOrderRequest {
    const request = new PlaceOrderRequest();
    request.sku = sku;
    request.quantity = quantity;
    request.country = country;
    return request;
  }

  function placedOrder(orderNumber: string): Order {
    const order = new Order();
    order.orderNumber = orderNumber;
    order.orderTimestamp = NORMAL_TIME;
    order.country = 'US';
    order.sku = 'BOOK-123';
    order.quantity = 1;
    order.unitPrice = new Decimal('10.00');
    order.basePrice = new Decimal('10.00');
    order.discountRate = new Decimal('0.0000');
    order.discountAmount = new Decimal('0.00');
    order.subtotalPrice = new Decimal('10.00');
    order.taxRate = new Decimal('0.1000');
    order.taxAmount = new Decimal('1.00');
    order.totalPrice = new Decimal('11.00');
    order.status = OrderStatus.PLACED;
    order.appliedCouponCode = null;
    order.owner = CUSTOMER.subject;
    order.ownerName = CUSTOMER.username;
    return order;
  }

  function assertSavedOrder(expectedOrderNumber: string) {
    expect(orderRepository.save).toHaveBeenCalledWith(
      expect.objectContaining({
        orderNumber: expectedOrderNumber,
        orderTimestamp: NORMAL_TIME,
        sku: 'BOOK-123',
        quantity: 2,
        country: 'US',
        status: OrderStatus.PLACED,
        appliedCouponCode: null,
        owner: CUSTOMER.subject,
        ownerName: CUSTOMER.username,
      }),
    );

    // Amounts are Decimals: compare their fixed-point values, not the objects' internals.
    const [saved] = orderRepository.save.mock.calls.at(-1) ?? [];
    expect(saved).toBeDefined();
    const amounts = saved as Order;
    expect({
      unitPrice: amounts.unitPrice.toFixed(2),
      basePrice: amounts.basePrice.toFixed(2),
      discountRate: amounts.discountRate.toFixed(4),
      discountAmount: amounts.discountAmount.toFixed(2),
      subtotalPrice: amounts.subtotalPrice.toFixed(2),
      taxRate: amounts.taxRate.toFixed(4),
      taxAmount: amounts.taxAmount.toFixed(2),
      totalPrice: amounts.totalPrice.toFixed(2),
    }).toEqual({
      unitPrice: '10.00',
      basePrice: '20.00',
      discountRate: '0.0000',
      discountAmount: '0.00',
      subtotalPrice: '20.00',
      taxRate: '0.1000',
      taxAmount: '2.00',
      totalPrice: '22.00',
    });
  }
});
