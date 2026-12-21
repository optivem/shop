using Driver.Port.External.Payment.Dtos.Error;
using Common;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Payment.UseCases.Base;

public class PaymentUseCaseResult<TSuccessResponse, TSuccessVerification>
    : UseCaseResult<TSuccessResponse, PaymentErrorResponse, TSuccessVerification, ErrorVerification<PaymentErrorResponse>>
    where TSuccessVerification : ResponseVerification<TSuccessResponse>
{
    public PaymentUseCaseResult(
        Result<TSuccessResponse, PaymentErrorResponse> result,
        UseCaseContext context,
        Func<TSuccessResponse, UseCaseContext, TSuccessVerification> verificationFactory)
        : base(result, context, verificationFactory, (error, ctx) => new ErrorVerification<PaymentErrorResponse>(error, ctx, e => e.Message))
    {
    }
}
