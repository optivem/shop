using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Logging;
using MyCompany.MyShop.Backend.Core.Entities;
using MyCompany.MyShop.Backend.Core.Exceptions;
using MyCompany.MyShop.Backend.Core.Services.External;
using MyCompany.MyShop.Backend.Data;

namespace MyCompany.MyShop.Backend.Core.Services;

public class CouponService
{
    private const string FieldCouponCode = "couponCode";
    private const string FieldValidTo = "validTo";
    private const string MsgValidToBeforeValidFrom = "Valid to must not be before valid from";
    private const string MsgCouponDoesNotExist = "Coupon code {0} does not exist";
    private const string MsgCouponNotYetValid = "Coupon code {0} is not yet valid";
    private const string MsgCouponExpired = "Coupon code {0} has expired";
    private const string MsgCouponUsageLimitReached = "Coupon code {0} has exceeded its usage limit";
    private const string MsgCouponCodeAlreadyExists = "Coupon code {0} already exists";

    private readonly AppDbContext _dbContext;
    private readonly ClockGateway _clockGateway;
    private readonly ILogger<CouponService>? _logger;

    public CouponService(AppDbContext dbContext, ClockGateway clockGateway) : this(dbContext, clockGateway, null)
    {
    }

    public CouponService(AppDbContext dbContext, ClockGateway clockGateway, ILogger<CouponService>? logger)
    {
        _dbContext = dbContext;
        _clockGateway = clockGateway;
        _logger = logger;
    }

    public virtual async Task<decimal> GetDiscountAsync(string? couponCode)
    {
        if (string.IsNullOrWhiteSpace(couponCode))
        {
            return 0m;
        }

        var coupon = await _dbContext.Coupons.FirstOrDefaultAsync(c => c.Code == couponCode);

        if (coupon == null)
        {
            ThrowCouponValidationException(MsgCouponDoesNotExist, couponCode);
        }

        var now = await _clockGateway.GetCurrentTimeAsync();

        if (coupon!.ValidFrom.HasValue && now < coupon.ValidFrom.Value)
        {
            ThrowCouponValidationException(MsgCouponNotYetValid, couponCode);
        }

        if (coupon.ValidTo.HasValue && now > coupon.ValidTo.Value)
        {
            ThrowCouponValidationException(MsgCouponExpired, couponCode);
        }

        if (coupon.UsageLimit.HasValue && coupon.UsedCount >= coupon.UsageLimit.Value)
        {
            ThrowCouponValidationException(MsgCouponUsageLimitReached, couponCode);
        }

        return coupon.DiscountRate;
    }

    public virtual async Task IncrementUsageCountAsync(string couponCode)
    {
        var updated = await _dbContext.Coupons
            .Where(c => c.Code == couponCode && (c.UsageLimit == null || c.UsedCount < c.UsageLimit))
            .ExecuteUpdateAsync(s => s.SetProperty(c => c.UsedCount, c => c.UsedCount + 1));

        if (updated == 0)
        {
            ThrowCouponValidationException(MsgCouponUsageLimitReached, couponCode);
        }
    }

    public async Task CreateCouponAsync(string couponCode, decimal discountRate, DateTime? validFrom, DateTime? validTo, int? usageLimit)
    {
        if (validFrom.HasValue && validTo.HasValue && validTo.Value < validFrom.Value)
        {
            throw new ValidationException(FieldValidTo, MsgValidToBeforeValidFrom);
        }

        var existing = await _dbContext.Coupons.FirstOrDefaultAsync(c => c.Code == couponCode);
        if (existing != null)
        {
            ThrowCouponValidationException(MsgCouponCodeAlreadyExists, couponCode);
        }

        var limit = usageLimit ?? int.MaxValue;

        var coupon = new Coupon
        {
            Code = couponCode,
            DiscountRate = discountRate,
            ValidFrom = validFrom,
            ValidTo = validTo,
            UsageLimit = limit,
            UsedCount = 0
        };

        _dbContext.Coupons.Add(coupon);
        await _dbContext.SaveChangesAsync();
    }

    /// <summary>One page of coupons, newest first, and how many there are in total.</summary>
    public async Task<(List<Coupon> Coupons, long TotalElements)> BrowseCouponsAsync(int page, int size)
    {
        var totalElements = await _dbContext.Coupons.LongCountAsync();
        var offset = (long)(page - 1) * size;
        if (offset >= totalElements)
        {
            return (new List<Coupon>(), totalElements);
        }

        var coupons = await _dbContext.Coupons
            .OrderByDescending(c => c.Id)
            .Skip((int)offset)
            .Take(size)
            .ToListAsync();
        return (coupons, totalElements);
    }

    /// <summary>The Clock's time; this server's own when the Clock can't be reached, as the coupon page falls back to the browser's.</summary>
    public async Task<DateTime> CurrentTimeOrOwnAsync()
    {
        try
        {
            return await _clockGateway.GetCurrentTimeAsync();
        }
        catch (Exception ex)
        {
            _logger?.LogWarning(ex, "Coupon status: the Clock is unreachable, using the server's time: {Reason}", ex.Message);
            return DateTime.UtcNow;
        }
    }

    /// <summary>Not Yet Valid before the valid-from time, Expired after the valid-to time, Limit Reached once used up, else Active.</summary>
    public static string StatusOf(Coupon coupon, DateTime now)
    {
        if (coupon.ValidFrom.HasValue && now < coupon.ValidFrom.Value) return "Not Yet Valid";
        if (coupon.ValidTo.HasValue && now > coupon.ValidTo.Value) return "Expired";
        if (coupon.UsageLimit.HasValue && coupon.UsedCount >= coupon.UsageLimit.Value) return "Limit Reached";
        return "Active";
    }

    private static void ThrowCouponValidationException(string messageFormat, string couponCode)
    {
        throw new ValidationException(FieldCouponCode, string.Format(messageFormat, couponCode));
    }
}
