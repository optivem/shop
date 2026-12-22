import { loadConfiguration, type TestConfig } from '../../config/configuration-loader.js';
import { ScenarioDsl, AppContext } from './dsl/scenario-dsl.js';
import type { ChannelMode } from './dsl/scenario-dsl.js';
import { UseCaseContext } from './dsl/core/shared/use-case-context.js';
import { MyShopApiDriver } from './driver/adapter/api/my-shop-api-driver.js';
import { MyShopUiDriver } from './driver/adapter/ui/my-shop-ui-driver.js';
import { ErpRealDriver } from './driver/adapter/external/erp/erp-real-driver.js';
import { ErpStubDriver } from './driver/adapter/external/erp/erp-stub-driver.js';
import { ClockRealDriver } from './driver/adapter/external/clock/clock-real-driver.js';
import { ClockStubDriver } from './driver/adapter/external/clock/clock-stub-driver.js';
import { TaxRealDriver } from './driver/adapter/external/tax/tax-real-driver.js';
import { TaxStubDriver } from './driver/adapter/external/tax/tax-stub-driver.js';
import { PaymentRealDriver } from './driver/adapter/external/payment/payment-real-driver.js';
import { PaymentStubDriver } from './driver/adapter/external/payment/payment-stub-driver.js';
import { CarrierRealDriver } from './driver/adapter/external/carrier/carrier-real-driver.js';
import { CarrierStubDriver } from './driver/adapter/external/carrier/carrier-stub-driver.js';
import { KafkaOrderPlacedEventsDriver } from './driver/adapter/events/kafka-order-placed-events-driver.js';
import { KeycloakIdentityProviderDriver } from './driver/adapter/external/identity/keycloak-identity-provider-driver.js';
import type { ErpDriver } from './driver/port/external/erp/erp-driver.js';
import type { ClockDriver } from './driver/port/external/clock/clock-driver.js';
import type { TaxDriver } from './driver/port/external/tax/tax-driver.js';
import type { PaymentDriver } from './driver/port/external/payment/payment-driver.js';
import type { CarrierDriver } from './driver/port/external/carrier/carrier-driver.js';
import { test, type Browser } from '@playwright/test';
import { ChannelType, type ChannelTypeValue } from './channel/channel-type.js';
import { channelModeFromEnv } from './dsl/core/env.js';
import type { ExternalSystemMode } from './dsl/port/external-system-mode.js';

export type Channel = ChannelTypeValue;
export type { ChannelMode } from './dsl/scenario-dsl.js';
export type { ExternalSystemMode } from './dsl/port/external-system-mode.js';

export interface ScenarioOptions {
  channel?: Channel;
  channelMode?: ChannelMode;
  externalSystemMode?: ExternalSystemMode;
  browser?: Browser;
}

export function createScenario(options: ScenarioOptions = {}): ScenarioDsl {
  const mode = options.externalSystemMode ?? 'real';
  const config = loadConfiguration({ externalSystemMode: mode });

  const channelMode = options.channelMode ?? channelModeFromEnv();
  const channel = options.channel ?? ChannelType.API;

  const app = new AppContext({
    channelMode,
    channel,
    myShopDriverFactory: (ch) => createMyShopDriverForChannel(config, ch as Channel, options),
    erpDriver: createErpDriver(config, mode),
    clockDriver: createClockDriver(config, mode),
    taxDriver: createTaxDriver(config, mode),
    identityProviderDriverFactory: () => new KeycloakIdentityProviderDriver(config.keycloakUrl),
    orderPlacedEventsDriverFactory: () => createOrderPlacedEventsDriver(config),
    paymentDriverFactory: () => createPaymentDriver(config, mode),
    carrierDriverFactory: () => createCarrierDriver(config, mode),
  });

  const useCaseContext = new UseCaseContext(mode);
  return new ScenarioDsl(app, useCaseContext);
}

/** KAFKA_BOOTSTRAP_SERVERS value of a stack that runs no Kafka broker. */
const NO_KAFKA = 'none';

/**
 * A stack with no Kafka broker (the cloud stacks: KAFKA_BOOTSTRAP_SERVERS_<MODE>=none) skips the test that reads the
 * order-placed topic; any other value, unreachable included, is consumed and fails the test when no event arrives.
 */
function createOrderPlacedEventsDriver(config: TestConfig) {
  test.skip(
    config.kafka.bootstrapServers === NO_KAFKA,
    `This stack has no Kafka broker (KAFKA_BOOTSTRAP_SERVERS=${NO_KAFKA}): the OrderPlaced event is not checked here.`,
  );
  return new KafkaOrderPlacedEventsDriver(config.kafka.bootstrapServers);
}

function createMyShopDriverForChannel(config: TestConfig, channel: Channel, options: ScenarioOptions) {
  if (channel === ChannelType.UI) {
    if (!options.browser) throw new Error('Browser is required for UI channel');
    return new MyShopUiDriver(config.myShop.frontendUrl, options.browser, config.keycloakUrl);
  }
  return new MyShopApiDriver(config.myShop.backendApiUrl, config.keycloakUrl);
}

function createErpDriver(config: TestConfig, mode: ExternalSystemMode): ErpDriver {
  if (mode === 'stub') return new ErpStubDriver(config.externalSystems.erp.url);
  return new ErpRealDriver(config.externalSystems.erp.url);
}

function createClockDriver(config: TestConfig, mode: ExternalSystemMode): ClockDriver {
  if (mode === 'stub') return new ClockStubDriver(config.externalSystems.clock.url);
  return new ClockRealDriver();
}

function createTaxDriver(config: TestConfig, mode: ExternalSystemMode): TaxDriver {
  if (mode === 'stub') return new TaxStubDriver(config.externalSystems.tax.url);
  return new TaxRealDriver(config.externalSystems.tax.url);
}

function createPaymentDriver(config: TestConfig, mode: ExternalSystemMode): PaymentDriver {
  if (mode === 'stub') return new PaymentStubDriver(config.externalSystems.payment.url);
  return new PaymentRealDriver(config.externalSystems.payment.url);
}

function createCarrierDriver(config: TestConfig, mode: ExternalSystemMode): CarrierDriver {
  if (mode === 'stub') return new CarrierStubDriver(config.externalSystems.carrier.url);
  return new CarrierRealDriver(config.externalSystems.carrier.url);
}
