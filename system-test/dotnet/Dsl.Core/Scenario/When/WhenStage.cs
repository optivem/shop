using Dsl.Core.Scenario.Given;
using Dsl.Core.Scenario.When.Steps;
using Dsl.Port.When;
using Dsl.Port.When.Steps;
using Optivem.Testing;
using Driver.Adapter;
using Driver.Port;
using Driver.Port.Shared;

namespace Dsl.Core.Scenario.When
{
    public class WhenStage : BaseClause, IWhenStage
    {
        private readonly UseCaseDsl _app;
        private readonly ScenarioDsl _scenario;
        private readonly DefaultGivens _defaults;
        private readonly Func<Task>? _givenSetup;
        private readonly Func<string, UserIdentity>? _resolveCustomer;
        private readonly Func<UserIdentity>? _defaultCustomer;
        private readonly StagedProducts _stagedProducts;

        public WhenStage(Channel? channel, UseCaseDsl app, ScenarioDsl scenario, DefaultGivens defaults, Func<Task>? givenSetup = null,
            Func<string, UserIdentity>? resolveCustomer = null, StagedProducts? stagedProducts = null,
            Func<UserIdentity>? defaultCustomer = null)
            : base(channel)
        {
            _app = app;
            _scenario = scenario;
            _defaults = defaults;
            _givenSetup = givenSetup;
            _resolveCustomer = resolveCustomer;
            _defaultCustomer = defaultCustomer;
            _stagedProducts = stagedProducts ?? StagedProducts.None;
        }

        public WhenStage(Channel? channel, UseCaseDsl app, ScenarioDsl scenario)
            : this(channel, app, scenario, new DefaultGivens(app, channel), null)
        {
        }

        private async Task EnsureGiven()
        {
            if (_givenSetup != null)
            {
                await _givenSetup();
            }

            await _defaults.EnsureAsync(whenStepRuns: true);
        }

        // Profile steps don't touch the ERP or tax service, so only the givens' own dependents are created.
        private async Task EnsureGivenForProfile()
        {
            if (_givenSetup != null)
            {
                await _givenSetup();
            }

            await _defaults.EnsureAsync(whenStepRuns: false);
            await _defaults.EnsureClockAsync();
        }

        public PlaceOrder PlaceOrder()
        {
            return new PlaceOrder(_app, _scenario, () => EnsureGiven());
        }

        IWhenPlaceOrder IWhenStage.PlaceOrder() => PlaceOrder();

        public CancelOrder CancelOrder()
        {
            return new CancelOrder(_app, _scenario, () => EnsureGiven());
        }

        IWhenCancelOrder IWhenStage.CancelOrder() => CancelOrder();

        public ShipOrder ShipOrder()
        {
            return new ShipOrder(_app, _scenario, () => EnsureGiven());
        }

        IWhenShipOrder IWhenStage.ShipOrder() => ShipOrder();

        public WhenCarrierReportsDelivery CarrierReportsDelivery()
        {
            return new WhenCarrierReportsDelivery(_app, _scenario, () => EnsureGiven());
        }

        IWhenCarrierReportsDelivery IWhenStage.CarrierReportsDelivery() => CarrierReportsDelivery();

        public DeliverOrder DeliverOrder()
        {
            return new DeliverOrder(_app, _scenario, () => EnsureGiven());
        }

        IWhenDeliverOrder IWhenStage.DeliverOrder() => DeliverOrder();

        public WhenBrowseOrderHistory BrowseOrderHistory()
        {
            return new WhenBrowseOrderHistory(_app, _scenario, () => EnsureGiven(), _resolveCustomer, _defaultCustomer);
        }

        IWhenBrowseOrderHistory IWhenStage.BrowseOrderHistory() => BrowseOrderHistory();

        public WhenBrowseCustomers BrowseCustomers()
        {
            return new WhenBrowseCustomers(_app, _scenario, () => EnsureGiven(), _resolveCustomer);
        }

        IWhenBrowseCustomers IWhenStage.BrowseCustomers() => BrowseCustomers();

        public ViewOrder ViewOrder()
        {
            return new ViewOrder(_app, _scenario, () => EnsureGiven());
        }

        IWhenViewOrder IWhenStage.ViewOrder() => ViewOrder();

        public WhenPublishCoupon PublishCoupon()
        {
            return new WhenPublishCoupon(_app, _scenario, () => EnsureGiven());
        }

        IWhenPublishCoupon IWhenStage.PublishCoupon() => PublishCoupon();

        public WhenBrowseCoupons BrowseCoupons()
        {
            return new WhenBrowseCoupons(_app, _scenario, () => EnsureGiven());
        }

        IWhenBrowseCoupons IWhenStage.BrowseCoupons() => BrowseCoupons();

        public WhenViewProfile ViewProfile()
        {
            return new WhenViewProfile(_app, _scenario, () => EnsureGivenForProfile());
        }

        IWhenViewProfile IWhenStage.ViewProfile() => ViewProfile();

        public WhenUpdateProfile UpdateProfile()
        {
            return new WhenUpdateProfile(_app, _scenario, () => EnsureGivenForProfile());
        }

        IWhenUpdateProfile IWhenStage.UpdateProfile() => UpdateProfile();

        /// <summary>The catalog lists only the products the scenario staged, so no default product or tax rate is created.</summary>
        public WhenBrowseCatalog BrowseCatalog()
        {
            return new WhenBrowseCatalog(_app, _scenario, () => EnsureGivenForProfile());
        }

        IWhenBrowseCatalog IWhenStage.BrowseCatalog() => BrowseCatalog();

        /// <summary>The product page shows only the products the scenario staged, so no default product or tax rate is created.</summary>
        public WhenViewProduct ViewProduct()
        {
            return new WhenViewProduct(_app, _scenario, () => EnsureGivenForProfile());
        }

        IWhenViewProduct IWhenStage.ViewProduct() => ViewProduct();

        /// <summary>The cart shows only the products the scenario staged, so no default product or tax rate is created.</summary>
        public WhenManageCart ManageCart()
        {
            return new WhenManageCart(_app, _scenario, () => EnsureGivenForProfile(), _stagedProducts);
        }

        IWhenManageCart IWhenStage.ManageCart() => ManageCart();

        /// <summary>The checkout shows only the products the scenario staged, so no default product or tax rate is created.</summary>
        public WhenCheckOut CheckOut()
        {
            return new WhenCheckOut(_app, _scenario, () => EnsureGivenForProfile(), _stagedProducts);
        }

        IWhenCheckOut IWhenStage.CheckOut() => CheckOut();
    }
}
