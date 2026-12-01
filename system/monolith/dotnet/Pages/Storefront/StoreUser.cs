using System.Security.Claims;
using MyCompany.MyShop.Monolith.Api.Security;

namespace MyCompany.MyShop.Monolith.Pages.Storefront;

/// <summary>Who the header shows as signed in, and which links they get (storefront-ux §3).</summary>
public sealed record StoreUser(string Username, bool Admin, bool CanPlaceOrder, string? GivenName = null, string? FamilyName = null)
{
    private string FullName => string.Join(' ', new[] { GivenName, FamilyName }.Where(part => !string.IsNullOrWhiteSpace(part))).Trim();

    /// <summary>The name the account nav shows: given + family name, else the username.</summary>
    public string DisplayName => FullName.Length > 0 ? FullName : Username.Trim();

    /// <summary>The account nav avatar's initials: of given + family name, else the username's first letter.</summary>
    public string Initials
    {
        get
        {
            var initials = FullName.Length > 0 ? FirstLetter(GivenName) + FirstLetter(FamilyName) : FirstLetter(DisplayName);
            return initials.ToUpperInvariant();
        }
    }

    private static string FirstLetter(string? text) => string.IsNullOrWhiteSpace(text) ? string.Empty : text.Trim()[..1];

    /// <summary>The signed-in user, or null for an anonymous visitor.</summary>
    public static StoreUser? Of(ClaimsPrincipal principal)
    {
        if (principal.Identity?.IsAuthenticated != true)
        {
            return null;
        }

        var username = principal.FindFirst("preferred_username")?.Value ?? principal.Identity.Name ?? string.Empty;
        return new StoreUser(username, principal.IsInRole(Roles.Admin), principal.IsInRole(Roles.Customer),
            principal.FindFirst("given_name")?.Value, principal.FindFirst("family_name")?.Value);
    }
}
