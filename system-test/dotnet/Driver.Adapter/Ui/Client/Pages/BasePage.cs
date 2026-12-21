using Driver.Adapter.Shared.Client.Playwright;

using Common;

using Driver.Port;

using Driver.Port.Dtos.Error;
using Driver.Port.Shared;



namespace Driver.Adapter.Ui.Client.Pages;



public abstract class BasePage

{

    private const string NotificationSelector = "[role='alert'][data-notification-id]";

    private const string NotificationSuccessSelector = "[role='alert'].notification.success";

    private const string NotificationErrorSelector = "[role='alert'].notification.error";

    private const string NotificationErrorMessageSelector = "[role='alert'].notification.error .error-message";

    private const string NotificationErrorFieldSelector = "[role='alert'].notification.error .field-error";

    private const string NotificationIdAttribute = "data-notification-id";

    private const string CartItemCountSelector = "[aria-label='Cart Item Count']";

    private const string UnrecognizedNotificationErrorMessage = "Notification type is not recognized";



    protected readonly PageClient PageClient;

    

    private string? _lastNotificationId;



    protected BasePage(PageClient pageClient)

    {

        PageClient = pageClient;

    }



    public async Task<Result<string, SystemError>> GetResultAsync()

    {

        var notificationId = await WaitForNewNotificationAsync();

        _lastNotificationId = notificationId;



        var isSuccess = await IsSuccessNotificationAsync(notificationId);



        if (isSuccess)

        {

            var successMessage = await ReadSuccessNotificationAsync(notificationId);

            return SystemResults.Success(successMessage);

        }



        var generalMessage = await ReadGeneralErrorMessageAsync(notificationId);

        var fieldErrorTexts = await ReadFieldErrorsAsync(notificationId);



        if (fieldErrorTexts.Count == 0)

        {

            return SystemResults.Failure<string>(generalMessage);

        }



        var fieldErrors = fieldErrorTexts.Select(ParseFieldError).ToList();



        var error = SystemError.Of(generalMessage, fieldErrors);



        return SystemResults.Failure<string>(error);

    }



    private async Task<string> WaitForNewNotificationAsync()

    {

        var selector = _lastNotificationId == null

            ? NotificationSelector

            : $"{NotificationSelector}:not([{NotificationIdAttribute}='{_lastNotificationId}'])";



        await PageClient.WaitForVisibleAsync(selector);



        var notificationId = await PageClient.ReadAttributeAsync(selector, NotificationIdAttribute);

        

        if(notificationId == null) 

        {

            throw new InvalidOperationException($"Notification element does not have {NotificationIdAttribute} attribute");

        }



        return notificationId;

    }



    private async Task<bool> IsSuccessNotificationAsync(string notificationId)

    {

        var successSelector = WithNotificationId(NotificationSuccessSelector, notificationId);

        var isSuccess = await PageClient.IsShownNowAsync(successSelector);



        if (isSuccess)

        {

            return true;

        }



        var errorSelector = WithNotificationId(NotificationErrorSelector, notificationId);

        var isError = await PageClient.IsShownNowAsync(errorSelector);



        if (isError)

        {

            return false;

        }



        throw new InvalidOperationException(UnrecognizedNotificationErrorMessage);

    }



    private async Task<string> ReadSuccessNotificationAsync(string notificationId)

    {

        var selector = WithNotificationId(NotificationSuccessSelector, notificationId);

        return await PageClient.ReadTextContentAsync(selector);

    }



    private async Task<string> ReadGeneralErrorMessageAsync(string notificationId)

    {

        var selector = WithNotificationId(NotificationErrorMessageSelector, notificationId);

        return await PageClient.ReadTextContentAsync(selector);

    }



    private async Task<List<string>> ReadFieldErrorsAsync(string notificationId)

    {

        var selector = WithNotificationId(NotificationErrorFieldSelector, notificationId);



        if (!await PageClient.IsShownNowAsync(selector))

        {

            return new List<string>();

        }

        

        return await PageClient.ReadAllTextContentsAsync(selector);

    }



    private static SystemError.FieldError ParseFieldError(string text)

    {

        var parts = text.Split(':', 2);



        if (parts.Length != 2)

        {

            throw new InvalidOperationException($"Invalid field error format: {text}");

        }



        return new SystemError.FieldError(parts[0].Trim(), parts[1].Trim());

    }



    /// <summary>The notification showing now, without waiting for one: the success text or the error's message; else null.</summary>
    protected async Task<string?> ReadShownNotificationAsync()
    {
        var success = await PageClient.ReadAllTextContentsNoWaitAsync(NotificationSuccessSelector);
        if (success.Count > 0)
        {
            return success[0].Trim();
        }
        var error = await PageClient.ReadAllTextContentsNoWaitAsync(NotificationErrorMessageSelector);
        return error.Count == 0 ? null : error[0].Trim();
    }

    /// <summary>The header's cart badge; 0 when it is not shown.</summary>
    public async Task<int> ReadCartItemCountAsync()
    {
        if (await PageClient.IsHiddenAsync(CartItemCountSelector))
        {
            return 0;
        }
        return int.Parse((await PageClient.ReadTextContentAsync(CartItemCountSelector)).Trim());
    }

    private static string WithNotificationId(string selector, string notificationId)

    {

        var idAttribute = $"[{NotificationIdAttribute}='{notificationId}']";

        return selector.Replace(NotificationSelector, NotificationSelector + idAttribute);

    }

}







