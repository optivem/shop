namespace MyCompany.MyShop.Monolith.Pages.Storefront;

/// <summary>Where "Sign in" and "Add to cart" send the visitor back to.</summary>
public static class ReturnUrls
{
    /// <summary>
    /// Only same-site relative paths are accepted as destinations (no open redirect); anything else is "/".
    /// Control characters are rejected too: browsers strip tab, CR and LF from a URL, so "/\t/evil.com"
    /// would be followed as "//evil.com".
    /// </summary>
    public static string Safe(string? value) =>
        value != null && value.StartsWith('/') && !value.StartsWith("//", StringComparison.Ordinal)
            && !value.StartsWith("/\\", StringComparison.Ordinal)
            && !value.Any(c => c < '\u0020' || c == '\u007f')
            ? value
            : "/";
}
