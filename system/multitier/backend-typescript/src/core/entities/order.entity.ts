import Decimal from 'decimal.js';
import { Column, Entity, PrimaryGeneratedColumn } from 'typeorm';
import { OrderStatus } from './order-status.enum';
import { numericTransformer } from './numeric.transformer';
import type { ShippingAddress } from '../dtos/shipping-address.dto';

@Entity('orders')
export class Order {
  @PrimaryGeneratedColumn('identity')
  id!: number;

  @Column({
    name: 'order_number',
    type: 'varchar',
    length: 255,
    unique: true,
    nullable: false,
  })
  orderNumber!: string;

  @Column({ name: 'order_timestamp', type: 'timestamptz', nullable: false })
  orderTimestamp!: Date;

  @Column({
    name: 'country',
    type: 'varchar',
    length: 255,
    nullable: false,
    default: () => "'US'",
  })
  country!: string;

  @Column({ name: 'sku', type: 'varchar', length: 255, nullable: false })
  sku!: string;

  @Column({ name: 'quantity', nullable: false })
  quantity!: number;

  @Column({
    name: 'unit_price',
    type: 'numeric',
    precision: 10,
    scale: 2,
    nullable: false,
    transformer: numericTransformer(2),
  })
  unitPrice!: Decimal;

  @Column({
    name: 'base_price',
    type: 'numeric',
    precision: 10,
    scale: 2,
    nullable: false,
    transformer: numericTransformer(2),
    default: 0,
  })
  basePrice!: Decimal;

  @Column({
    name: 'discount_rate',
    type: 'numeric',
    precision: 5,
    scale: 4,
    nullable: false,
    transformer: numericTransformer(4),
    default: 0,
  })
  discountRate!: Decimal;

  @Column({
    name: 'discount_amount',
    type: 'numeric',
    precision: 10,
    scale: 2,
    nullable: false,
    transformer: numericTransformer(2),
    default: 0,
  })
  discountAmount!: Decimal;

  @Column({
    name: 'subtotal_price',
    type: 'numeric',
    precision: 10,
    scale: 2,
    nullable: false,
    transformer: numericTransformer(2),
    default: 0,
  })
  subtotalPrice!: Decimal;

  @Column({
    name: 'tax_rate',
    type: 'numeric',
    precision: 5,
    scale: 4,
    nullable: false,
    transformer: numericTransformer(4),
    default: 0,
  })
  taxRate!: Decimal;

  @Column({
    name: 'tax_amount',
    type: 'numeric',
    precision: 10,
    scale: 2,
    nullable: false,
    transformer: numericTransformer(2),
    default: 0,
  })
  taxAmount!: Decimal;

  @Column({
    name: 'total_price',
    type: 'numeric',
    precision: 10,
    scale: 2,
    nullable: false,
    transformer: numericTransformer(2),
  })
  totalPrice!: Decimal;

  @Column({ name: 'status', type: 'varchar', length: 50, nullable: false })
  status!: OrderStatus;

  @Column({
    name: 'applied_coupon_code',
    type: 'varchar',
    length: 255,
    nullable: true,
    default: null,
  })
  appliedCouponCode!: string | null;

  /** Optimistic-locking counter; bigint, so the driver returns it as a string. */
  @Column({ name: 'version', type: 'bigint', nullable: false, default: 0 })
  version!: string;

  /** Token subject of the customer who placed the order; null for orders that predate ownership. */
  @Column({
    name: 'owner',
    type: 'varchar',
    length: 255,
    nullable: true,
    default: null,
  })
  owner!: string | null;

  @Column({
    name: 'owner_name',
    type: 'varchar',
    length: 255,
    nullable: true,
    default: null,
  })
  ownerName!: string | null;

  /** The address the order ships to; null for Quick orders and orders that predate addresses. */
  @Column({
    name: 'shipping_address',
    type: 'jsonb',
    nullable: true,
    default: null,
  })
  shippingAddress!: ShippingAddress | null;

  /** The payment provider's reference for the payment taken when the order was placed; null for older and free orders. */
  @Column({
    name: 'payment_reference',
    type: 'varchar',
    length: 255,
    nullable: true,
    default: null,
  })
  paymentReference!: string | null;

  /** The carrier's tracking number for the order's shipment; null until the order is shipped. */
  @Column({
    name: 'tracking_number',
    type: 'varchar',
    length: 255,
    nullable: true,
    default: null,
  })
  trackingNumber!: string | null;
}
