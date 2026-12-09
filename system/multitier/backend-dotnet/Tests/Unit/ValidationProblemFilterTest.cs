using System.Text.Json;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.Abstractions;
using Microsoft.AspNetCore.Mvc.Filters;
using Microsoft.AspNetCore.Routing;
using MyCompany.MyShop.Backend.Api.Exception;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit;

/// <summary>The type-mismatch message names the target type of the field, not always "integer".</summary>
public class ValidationProblemFilterTest
{
    private static string[] MessagesFor(string field, string modelError)
    {
        var http = new DefaultHttpContext();
        var actionContext = new ActionContext(http, new RouteData(), new ActionDescriptor());
        actionContext.ModelState.AddModelError(field, modelError);
        var context = new ActionExecutingContext(actionContext, new List<IFilterMetadata>(), new Dictionary<string, object?>(), new object());

        new ValidationProblemFilter().OnActionExecuting(context);

        var result = Assert.IsType<ContentResult>(context.Result);
        using var json = JsonDocument.Parse(result.Content!);
        return json.RootElement.GetProperty("errors").EnumerateArray()
            .Select(e => e.GetProperty("message").GetString()!).ToArray();
    }

    [Fact]
    public void IntegerFieldMismatch_SaysInteger()
    {
        var messages = MessagesFor("quantity",
            "The JSON value could not be converted to System.Int32. Path: $.quantity | LineNumber: 0 | BytePositionInLine: 5.");

        Assert.Equal("Quantity must be an integer", Assert.Single(messages));
    }

    [Fact]
    public void DateFieldMismatch_SaysDateTime()
    {
        var messages = MessagesFor("time",
            "The JSON value could not be converted to System.DateTime. Path: $.time | LineNumber: 0 | BytePositionInLine: 5.");

        Assert.Equal("Time must be a valid date-time", Assert.Single(messages));
    }
}
