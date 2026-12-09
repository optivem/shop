import Decimal from 'decimal.js';
import { Injectable, Logger } from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { EntityManager, Repository } from 'typeorm';
import { Coupon } from '../entities/coupon.entity';
import { PublishCouponRequest } from '../dtos/publish-coupon-request.dto';
import { ValidationException } from '../exceptions/validation.exception';
import { ClockGateway } from './external/clock.gateway';
import { PageSpec } from './page-spec';
import type {
  BrowseCouponsItemResponse,
  BrowseCouponsResponse,
} from '../dtos/browse-coupons-response.dto';

@Injectable()
export class CouponService {
  private static readonly FIELD_COUPON_CODE = 'couponCode';
  private static readonly FIELD_VALID_TO = 'validTo';
  private static readonly MSG_VALID_TO_BEFORE_VALID_FROM =
    'Valid to must not be before valid from';
  private static readonly MSG_COUPON_DOES_NOT_EXIST =
    'Coupon code %s does not exist';
  private static readonly MSG_COUPON_NOT_YET_VALID =
    'Coupon code %s is not yet valid';
  private static readonly MSG_COUPON_EXPIRED = 'Coupon code %s has expired';
  private static readonly MSG_COUPON_USAGE_LIMIT_REACHED =
    'Coupon code %s has exceeded its usage limit';
  private static readonly MSG_COUPON_CODE_ALREADY_EXISTS =
    'Coupon code %s already exists';

  private readonly logger = new Logger(CouponService.name);

  constructor(
    @InjectRepository(Coupon)
    private readonly couponRepository: Repository<Coupon>,
    private readonly clockGateway: ClockGateway,
  ) {}

  async getDiscount(couponCode?: string): Promise<Decimal> {
    if (!couponCode || couponCode.trim() === '') {
      return new Decimal(0);
    }

    const coupon = await this.couponRepository.findOne({
      where: { code: couponCode },
    });

    if (!coupon) {
      this.throwCouponValidationException(
        CouponService.MSG_COUPON_DOES_NOT_EXIST,
        couponCode,
      );
    }

    const now = await this.clockGateway.getCurrentTime();

    if (coupon.validFrom && now < coupon.validFrom) {
      this.throwCouponValidationException(
        CouponService.MSG_COUPON_NOT_YET_VALID,
        couponCode,
      );
    }

    if (coupon.validTo && now > coupon.validTo) {
      this.throwCouponValidationException(
        CouponService.MSG_COUPON_EXPIRED,
        couponCode,
      );
    }

    if (coupon.usageLimit !== null && coupon.usedCount >= coupon.usageLimit) {
      this.throwCouponValidationException(
        CouponService.MSG_COUPON_USAGE_LIMIT_REACHED,
        couponCode,
      );
    }

    return coupon.discountRate;
  }

  // The limit check and the increment are a single conditional UPDATE, so concurrent orders
  // cannot exceed the usage limit.
  async claimUsage(couponCode: string, manager: EntityManager): Promise<void> {
    const result = await manager
      .createQueryBuilder()
      .update(Coupon)
      .set({ usedCount: () => 'used_count + 1' })
      .where('code = :couponCode', { couponCode })
      .andWhere('(usage_limit IS NULL OR used_count < usage_limit)')
      .execute();

    if (result.affected !== 1) {
      this.throwCouponValidationException(
        CouponService.MSG_COUPON_USAGE_LIMIT_REACHED,
        couponCode,
      );
    }
  }

  async createCoupon({
    code,
    discountRate,
    validFrom,
    validTo,
    usageLimit,
  }: PublishCouponRequest): Promise<void> {
    if (validFrom && validTo && validTo.getTime() < validFrom.getTime()) {
      throw new ValidationException(
        CouponService.FIELD_VALID_TO,
        CouponService.MSG_VALID_TO_BEFORE_VALID_FROM,
      );
    }

    const existing = await this.couponRepository.findOne({ where: { code } });
    if (existing) {
      this.throwCouponValidationException(
        CouponService.MSG_COUPON_CODE_ALREADY_EXISTS,
        code,
      );
    }

    const coupon = new Coupon();
    coupon.code = code;
    coupon.discountRate = discountRate;
    coupon.validFrom = validFrom ?? null;
    coupon.validTo = validTo ?? null;
    coupon.usageLimit = usageLimit ?? null;
    coupon.usedCount = 0;

    await this.couponRepository.save(coupon);
  }

  /** One page of coupons, newest first, so a freshly published coupon is on the first page. */
  async browseCoupons(
    page?: string,
    size?: string,
  ): Promise<BrowseCouponsResponse> {
    const pageSpec = PageSpec.of(page, size);
    const totalElements = await this.couponRepository.count();
    const coupons = pageSpec.isPastEnd(totalElements)
      ? []
      : await this.couponRepository.find({
          order: { id: 'DESC' },
          skip: pageSpec.offset(),
          take: pageSpec.size,
        });
    const now = await this.currentTimeOrOwn();
    const items: BrowseCouponsItemResponse[] = coupons.map((c) => ({
      code: c.code,
      discountRate: c.discountRate,
      validFrom: c.validFrom ? new Date(c.validFrom).toISOString() : null,
      validTo: c.validTo ? new Date(c.validTo).toISOString() : null,
      usageLimit: c.usageLimit,
      usedCount: c.usedCount,
      status: CouponService.statusOf(c, now),
    }));
    return {
      coupons: items,
      page: pageSpec.page,
      size: pageSpec.size,
      totalElements,
      totalPages: pageSpec.totalPages(totalElements),
    };
  }

  /** The Clock's time; this server's own when the Clock can't be reached, as the coupon page falls back to the browser's. */
  private async currentTimeOrOwn(): Promise<Date> {
    try {
      return await this.clockGateway.getCurrentTime();
    } catch (error) {
      this.logger.warn(
        `Coupon status: the Clock is unreachable, using the server's time: ${error instanceof Error ? error.message : String(error)}`,
      );
      return new Date();
    }
  }

  /** Not Yet Valid before the valid-from time, Expired after the valid-to time, Limit Reached once used up, else Active. */
  static statusOf(
    coupon: Pick<Coupon, 'validFrom' | 'validTo' | 'usageLimit' | 'usedCount'>,
    now: Date,
  ): string {
    if (coupon.validFrom && now < coupon.validFrom) return 'Not Yet Valid';
    if (coupon.validTo && now > coupon.validTo) return 'Expired';
    if (coupon.usageLimit !== null && coupon.usedCount >= coupon.usageLimit) {
      return 'Limit Reached';
    }
    return 'Active';
  }

  private throwCouponValidationException(
    messageTemplate: string,
    couponCode: string,
  ): never {
    throw new ValidationException(
      CouponService.FIELD_COUPON_CODE,
      messageTemplate.replace('%s', couponCode),
    );
  }
}
