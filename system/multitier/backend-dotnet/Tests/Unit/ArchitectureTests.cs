using System.Reflection;
using NetArchTest.Rules;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit;

/// <summary>
/// Layering of this backend, as it exists today: Core (entities, dtos, exceptions, services) is the
/// centre; Data holds the EF context over the entities; Api and Controllers are the outer web layers.
/// </summary>
public class ArchitectureTests
{
    private const string Root = "MyCompany.MyShop.Backend";

    private static readonly Assembly Production = typeof(MyCompany.MyShop.Backend.Core.Entities.Order).Assembly;

    private static void AssertNoDependency(string from, params string[] on)
    {
        var result = Types.InAssembly(Production)
            .That().ResideInNamespaceStartingWith(from)
            .ShouldNot().HaveDependencyOnAny(on)
            .GetResult();

        Assert.True(result.IsSuccessful,
            $"{from} must not depend on {string.Join(", ", on)}; offending types: {string.Join(", ", result.FailingTypeNames ?? [])}");
    }

    [Fact]
    public void Core_does_not_depend_on_the_web_layers() =>
        AssertNoDependency($"{Root}.Core", $"{Root}.Api", $"{Root}.Controllers");

    [Fact]
    public void Entities_are_the_innermost_layer() =>
        AssertNoDependency($"{Root}.Core.Entities", $"{Root}.Core.Services", $"{Root}.Core.Dtos", $"{Root}.Data");

    [Fact]
    public void Data_depends_only_on_entities() =>
        AssertNoDependency($"{Root}.Data", $"{Root}.Core.Services", $"{Root}.Core.Dtos", $"{Root}.Api", $"{Root}.Controllers");

    [Fact]
    public void Controllers_do_not_reach_data() =>
        AssertNoDependency($"{Root}.Controllers", $"{Root}.Data");

    [Fact]
    public void Api_does_not_depend_on_controllers() =>
        AssertNoDependency($"{Root}.Api", $"{Root}.Controllers");

}
