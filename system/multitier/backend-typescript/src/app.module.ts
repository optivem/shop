import { Module } from '@nestjs/common';
import { APP_GUARD } from '@nestjs/core';
import { ConfigModule, ConfigService } from '@nestjs/config';
import { TypeOrmModule } from '@nestjs/typeorm';
import { AppController } from './app.controller';
import { AppService } from './app.service';
import { HealthController } from './api/controller/health.controller';
import { OrderController } from './api/controller/order.controller';
import { CouponController } from './api/controller/coupon.controller';
import { ProductController } from './api/controller/product.controller';
import { AdminController } from './api/controller/admin.controller';
import { ProfileController } from './api/controller/profile.controller';
import { StatusController } from './api/controller/status.controller';
import { OpenApiController } from './api/controller/openapi.controller';
import { OrderService } from './core/services/order.service';
import { ShipmentTracker } from './core/services/shipment-tracker';
import { ProductService } from './core/services/product.service';
import { CouponService } from './core/services/coupon.service';
import { StatusService } from './core/services/status.service';
import { ProfileService } from './core/services/profile.service';
import { ErpGateway } from './core/services/external/erp.gateway';
import { ClockGateway } from './core/services/external/clock.gateway';
import { TaxGateway } from './core/services/external/tax.gateway';
import { PaymentGateway } from './core/services/external/payment.gateway';
import { CarrierGateway } from './core/services/external/carrier.gateway';
import { Order } from './core/entities/order.entity';
import { Coupon } from './core/entities/coupon.entity';
import { IdempotencyKey } from './core/entities/idempotency-key.entity';
import { CustomerProfile } from './core/entities/customer-profile.entity';
import { IdempotencyKeyStore } from './core/services/idempotency-key.store';
import { IdempotencyKeyPurge } from './core/services/idempotency-key.purge';
import { OrderPlacedOutbox } from './core/outbox/order-placed.outbox';
import { OutboxRelayScheduler } from './core/outbox/outbox-relay.scheduler';
import { AuthGuard } from './auth/auth.guard';
import { loadAuthConfig } from './auth/auth.config';
import { JwtVerifier } from './auth/jwt-verifier';

// Environment values are strings; a port that is not a number fails at startup, not on first connect.
function parsePort(value: string): number {
  const port = Number(value);
  if (!Number.isInteger(port) || port <= 0) {
    throw new Error(
      `POSTGRES_DB_PORT must be a positive integer, got: ${value}`,
    );
  }
  return port;
}

@Module({
  imports: [
    ConfigModule.forRoot({
      isGlobal: true,
    }),
    TypeOrmModule.forRootAsync({
      imports: [ConfigModule],
      inject: [ConfigService],
      useFactory: (configService: ConfigService) => {
        const host = configService.get<string>('POSTGRES_DB_HOST', 'localhost');
        const port = parsePort(
          configService.get<string>('POSTGRES_DB_PORT', '5432'),
        );
        const database = configService.get<string>('POSTGRES_DB_NAME', 'app');
        const username = configService.get<string>('POSTGRES_DB_USER', 'app');
        const password = configService.get<string>(
          'POSTGRES_DB_PASSWORD',
          'app',
        );
        return {
          type: 'postgres' as const,
          host,
          port,
          database,
          username,
          password,
          entities: [Order, Coupon, IdempotencyKey, CustomerProfile],
          synchronize: false,
          logging: configService.get<string>('NODE_ENV') !== 'production',
        };
      },
    }),
    TypeOrmModule.forFeature([Order, Coupon, IdempotencyKey, CustomerProfile]),
  ],
  controllers: [
    AppController,
    HealthController,
    StatusController,
    OrderController,
    CouponController,
    AdminController,
    ProductController,
    ProfileController,
    OpenApiController,
  ],
  providers: [
    AppService,
    OrderService,
    ShipmentTracker,
    CouponService,
    ProductService,
    ProfileService,
    StatusService,
    IdempotencyKeyStore,
    IdempotencyKeyPurge,
    OrderPlacedOutbox,
    OutboxRelayScheduler,
    ErpGateway,
    ClockGateway,
    TaxGateway,
    PaymentGateway,
    CarrierGateway,
    {
      provide: JwtVerifier,
      inject: [ConfigService],
      useFactory: (config: ConfigService) =>
        new JwtVerifier(loadAuthConfig(config)),
    },
    { provide: APP_GUARD, useClass: AuthGuard },
  ],
})
export class AppModule {}
