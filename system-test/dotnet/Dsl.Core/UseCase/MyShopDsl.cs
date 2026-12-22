using Driver.Port;
using Dsl.Core.UseCase.UseCases;
using Dsl.Core.Shared;
using Driver.Port.Shared;

namespace Dsl.Core.UseCase;

public class MyShopDsl : IAsyncDisposable
{
    private readonly IMyShopDriver _driver;
    private readonly UseCaseContext _context;

    private MyShopDsl(IMyShopDriver driver, UseCaseContext context)
    {
        _driver = driver;
        _context = context;
    }

    public static Task<MyShopDsl> CreateAsync(IMyShopDriver driver, UseCaseContext context)
    {
        return Task.FromResult(new MyShopDsl(driver, context));
    }

    public async ValueTask DisposeAsync()
    {
        if (_driver != null)
            await _driver.DisposeAsync();
        GC.SuppressFinalize(this);
    }

    public void ActAs(UserIdentity identity) => _driver.ActAs(identity);

    public GoToMyShop GoToMyShop() => new(_driver, _context);

    public PlaceOrder PlaceOrder() => new(_driver, _context);

    public CancelOrder CancelOrder() => new(_driver, _context);

    public ShipOrder ShipOrder() => new(_driver, _context);

    public DeliverOrder DeliverOrder() => new(_driver, _context);

    public ViewOrder ViewOrder() => new(_driver, _context);

    public BrowseOrderHistory BrowseOrderHistory() => new(_driver, _context);

    public PublishCoupon PublishCoupon() => new(_driver, _context);

    public BrowseCoupons BrowseCoupons() => new(_driver, _context);

    public BrowseCustomers BrowseCustomers() => new(_driver, _context);

    public ViewProfile ViewProfile() => new(_driver, _context);

    public UpdateProfile UpdateProfile() => new(_driver, _context);

    public RegisterCustomer RegisterCustomer() => new(_driver, _context);

    public BrowseCatalog BrowseCatalog() => new(_driver, _context);

    public ViewProduct ViewProduct() => new(_driver, _context);

    public ManageCart ManageCart() => new(_driver, _context);

    public CheckOut CheckOut() => new(_driver, _context);

    public CheckAccessibility CheckAccessibility() => new(_driver, _context);
}



