using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace MyCompany.MyShop.Backend.Controllers;

[ApiController]
[AllowAnonymous]
[Route("")]
public class HealthController : ControllerBase
{
    [HttpGet("health")]
    [ProducesResponseType<HealthStatus>(StatusCodes.Status200OK)]
    public IActionResult CheckHealth()
    {
        return Ok(new HealthStatus("UP"));
    }
}

public sealed record HealthStatus(string Status);
