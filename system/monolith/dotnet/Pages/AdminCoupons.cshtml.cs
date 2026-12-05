using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc.RazorPages;
using MyCompany.MyShop.Monolith.Api.Security;
using MyCompany.MyShop.Monolith.Core.Services.External;

namespace MyCompany.MyShop.Monolith.Pages
{
    [Authorize(Roles = Roles.Admin)]
    public class AdminCouponsModel : PageModel
    {
        private readonly ClockGateway _clockGateway;

        public AdminCouponsModel(ClockGateway clockGateway)
        {
            _clockGateway = clockGateway;
        }

        /// <summary>
        /// The Clock's time as the page renders (ISO-8601), which the coupon table's Status column is worked out
        /// against; null when the Clock can't be reached, so the page still opens and the status falls back to the
        /// browser's time.
        /// </summary>
        public string? ClockNow { get; private set; }

        public async Task OnGetAsync()
        {
            try
            {
                ClockNow = (await _clockGateway.GetCurrentTimeAsync()).ToUniversalTime().ToString("o");
            }
            catch (Exception)
            {
                ClockNow = null;
            }
        }
    }
}
