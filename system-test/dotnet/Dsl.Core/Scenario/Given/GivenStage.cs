using Dsl.Core.Scenario.When;
using Dsl.Core.Scenario.Then;
using Dsl.Port.Given;
using Dsl.Port.Given.Steps;
using Dsl.Port.Then;
using Dsl.Port.When;
using Driver.Adapter;
using Driver.Port;
using Dsl.Core.Scenario.Given;
using Optivem.Testing;
using Driver.Port.Shared;

namespace Dsl.Core.Scenario.Given
{
    public class GivenStage : BaseClause, IGivenStage
    {
        private readonly UseCaseDsl _app;
        private readonly ScenarioDsl _scenario;
        private readonly List<GivenProduct> _products;
        private readonly List<GivenProducts> _productLists;
        private readonly List<GivenOrder> _orders;
        private readonly List<GivenCountry> _countries;
        private readonly List<GivenCoupon> _coupons;
        private readonly List<GivenProfile> _profiles = [];
        private readonly DefaultGivens _defaults;
        private GivenClock? _clock;
        private GivenErp? _erp;
        private GivenPayment? _payment;
        private GivenPromotion _promotion;
        private GivenNewCustomer? _newCustomer;
        private readonly CustomerAliases _customers = new();
        private Func<Task<UserIdentity>> _loggedIn = () => Task.FromResult(UserIdentity.Default);
        private bool _loggedInChosen;

        public GivenStage(Channel? channel, UseCaseDsl app, ScenarioDsl scenario)
            : base(channel)
        {
            _app = app;
            _scenario = scenario;
            _products = new List<GivenProduct>();
            _productLists = new List<GivenProducts>();
            _orders = new List<GivenOrder>();
            _countries = new List<GivenCountry>();
            _coupons = new List<GivenCoupon>();
            _clock = null;
            _promotion = new GivenPromotion(this);
            _defaults = new DefaultGivens(app, channel);
        }

        public GivenErp Erp()
        {
            _erp = new GivenErp(this);
            return _erp;
        }

        IGivenErp IGivenStage.Erp() => Erp();

        public GivenPayment Payment()
        {
            _payment = new GivenPayment(this);
            return _payment;
        }

        IGivenPayment IGivenStage.Payment() => Payment();

        public GivenProduct Product()
        {
            _defaults.MarkProduct();
            var productBuilder = new GivenProduct(this);
            _products.Add(productBuilder);
            return productBuilder;
        }

        IGivenProduct IGivenStage.Product() => Product();

        /// <summary>Stages the ERP product list; it replaces the default product, so a list scenario sees only what it stages.</summary>
        public GivenProducts Products()
        {
            _defaults.MarkProduct();
            var productList = new GivenProducts(this);
            _productLists.Add(productList);
            return productList;
        }

        IGivenProducts IGivenStage.Products() => Products();

        public GivenOrder Order()
        {
            _defaults.MarkOrder();
            var orderBuilder = new GivenOrder(this);
            _orders.Add(orderBuilder);
            return orderBuilder;
        }

        IGivenOrder IGivenStage.Order() => Order();

        public GivenClock Clock()
        {
            _defaults.MarkClock();
            _clock = new GivenClock(this);
            return _clock;
        }

        IGivenClock IGivenStage.Clock() => Clock();

        public GivenCountry Country()
        {
            _defaults.MarkTaxRate();
            var countryBuilder = new GivenCountry(this);
            _countries.Add(countryBuilder);
            return countryBuilder;
        }

        IGivenCountry IGivenStage.Country() => Country();

        public GivenPromotion Promotion()
        {
            _promotion = new GivenPromotion(this);
            return _promotion;
        }

        IGivenPromotion IGivenStage.Promotion() => Promotion();

        public GivenCoupon Coupon()
        {
            _defaults.MarkCoupon();
            var couponBuilder = new GivenCoupon(this);
            _coupons.Add(couponBuilder);
            return couponBuilder;
        }

        IGivenCoupon IGivenStage.Coupon() => Coupon();

        public GivenProfile Profile()
        {
            var profileBuilder = new GivenProfile(this);
            _profiles.Add(profileBuilder);
            return profileBuilder;
        }

        IGivenProfile IGivenStage.Profile() => Profile();

        public GivenNewCustomer NewCustomer()
        {
            if (_newCustomer == null)
            {
                _newCustomer = new GivenNewCustomer(this);
                _customers.UseNewDefaultCustomer();
            }
            return _newCustomer;
        }

        IGivenNewCustomer IGivenStage.NewCustomer() => NewCustomer();

        public GivenStage LoggedInAsCustomer()
        {
            _customers.ReserveDefaultCustomer();
            return LoggedInAs(DefaultCustomer);
        }

        IGivenStage IGivenStage.LoggedInAsCustomer() => LoggedInAsCustomer();

        public GivenStage LoggedInAsCustomer(string alias)
        {
            _customers.Register(alias);
            return LoggedInAs(() => _customers.Resolve(alias));
        }

        IGivenStage IGivenStage.LoggedInAsCustomer(string alias) => LoggedInAsCustomer(alias);

        public GivenStage LoggedInAsAdmin() => LoggedInAs(_app.AdminAsync);

        IGivenStage IGivenStage.LoggedInAsAdmin() => LoggedInAsAdmin();

        public GivenStage NotLoggedIn() => LoggedInAs(() => UserIdentity.Anonymous);

        IGivenStage IGivenStage.NotLoggedIn() => NotLoggedIn();

        private GivenStage LoggedInAs(Func<UserIdentity> identity) => LoggedInAs(() => Task.FromResult(identity()));

        private GivenStage LoggedInAs(Func<Task<UserIdentity>> identity)
        {
            _loggedIn = identity;
            _loggedInChosen = true;
            return this;
        }

        /// <summary>Registers a customer alias for an order placed in this scenario.</summary>
        internal void RegisterCustomer(string alias) => _customers.Register(alias);

        /// <summary>Resolves the customer behind an alias; only valid once the scenario is being set up.</summary>
        internal UserIdentity ResolveCustomer(string alias) => _customers.Resolve(alias);

        /// <summary>
        /// Resolves an alias first named in the when or then stage (e.g. filtering on a customer who placed no order),
        /// registering it on first use.
        /// </summary>
        private UserIdentity RegisterAndResolveCustomer(string alias)
        {
            _customers.Register(alias);
            return _customers.Resolve(alias);
        }

        /// <summary>The default customer: the new customer when the scenario has one (once set up), else customer1.</summary>
        internal UserIdentity DefaultCustomer() => _newCustomer?.Identity() ?? CustomerAliases.DefaultCustomer();

        public WhenStage When()
        {
            return new WhenStage(Channel, _app, _scenario, _defaults, SetupGiven, RegisterAndResolveCustomer,
                new StagedProducts(ChangeProductPriceAsync, WithdrawProductAsync), DefaultCustomer);
        }

        private async Task WithdrawProductAsync(string skuAlias)
        {
            if (_productLists.Count == 0)
            {
                await StagedProducts.None.WithdrawAsync(skuAlias);
            }
            foreach (var productList in _productLists)
            {
                await productList.ExecuteWithoutAsync(_app, skuAlias);
            }
            (await _app.Erp().ReturnsProductNotFound().Sku(skuAlias).Execute()).ShouldSucceed();
        }

        private async Task ChangeProductPriceAsync(string skuAlias, string unitPrice)
        {
            if (_productLists.Count == 0)
            {
                await StagedProducts.None.ChangePriceAsync(skuAlias, unitPrice);
            }
            foreach (var productList in _productLists)
            {
                await productList.ExecuteWithPriceAsync(_app, skuAlias, unitPrice);
            }
        }

        IWhenStage IGivenStage.When() => When();

        public ThenStageBase Then()
        {
            return new ThenStageBase(_app, SetupGiven);
        }

        IThenStage IGivenStage.Then() => Then();

        private async Task SetupGiven()
        {
            if (_newCustomer != null)
            {
                await _newCustomer.Execute(_app);
            }
            ReserveDefaultCustomerIfUsed();
            await SetupClock();
            await SetupPromotion();
            await SetupErp();
            await SetupTax();
            await SetupMyShop();
            await SetupPayment();
            _app.ActAs(await _loggedIn());
        }

        /// <summary>Operations with no explicit customer run as the default customer, so customer1 must stay theirs.</summary>
        private void ReserveDefaultCustomerIfUsed()
        {
            if (!_loggedInChosen || _orders.Any(o => o.IsPlacedByDefaultCustomer) || _profiles.Any(p => p.IsSavedByDefaultCustomer))
            {
                _customers.ReserveDefaultCustomer();
            }
        }

        private async Task SetupPromotion()
        {
            await _promotion.Execute(_app);
            _defaults.MarkPromotion();
        }

        private async Task SetupClock()
        {
            if (_clock != null)
            {
                await _clock.Execute(_app);
            }
        }

        private async Task SetupErp()
        {
            foreach (var product in _products)
            {
                await product.Execute(_app);
            }

            foreach (var productList in _productLists)
            {
                await productList.Execute(_app);
            }

            if (_erp != null)
            {
                await _erp.Execute(_app);
            }
        }

        // After the orders given are placed, so a declining or unavailable provider fails only the scenario's own.
        private async Task SetupPayment()
        {
            if (_payment != null)
            {
                await _payment.Execute(_app);
            }
        }

        private async Task SetupTax()
        {
            foreach (var country in _countries)
            {
                await country.Execute(_app);
            }
        }

        private async Task SetupMyShop()
        {
            await SetupCoupons();
            await SetupOrders();
            await SetupProfiles();
        }

        private async Task SetupProfiles()
        {
            foreach (var profile in _profiles)
            {
                await profile.Execute(_app);
            }
        }

        private async Task SetupCoupons()
        {
            await _defaults.EnsureAsync(whenStepRuns: false);

            foreach (var coupon in _coupons)
            {
                await coupon.Execute(_app);
            }
        }

        private async Task SetupOrders()
        {
            foreach (var order in _orders)
            {
                await order.Execute(_app);
            }
        }
    }
}
