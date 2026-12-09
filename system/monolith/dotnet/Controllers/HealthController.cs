using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace MyCompany.MyShop.Monolith.Controllers;

[ApiController]
[Route("")]
public class HealthController : ControllerBase
{
    [AllowAnonymous]
    [HttpGet("health")]
    [ProducesResponseType<HealthStatus>(StatusCodes.Status200OK)]
    public IActionResult CheckHealth()
    {
        return Ok(new HealthStatus("UP"));
    }
}

public sealed record HealthStatus(string Status);
