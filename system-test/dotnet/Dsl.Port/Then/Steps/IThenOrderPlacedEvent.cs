using System.Runtime.CompilerServices;

namespace Dsl.Port.Then.Steps;

/// <summary>The OrderPlaced event of the order the executed operation placed.</summary>
public interface IThenOrderPlacedEvent
{
    /// <summary>The event, carrying the order number, is published on the order-placed topic.</summary>
    IThenOrderPlacedEvent IsPublished();

    TaskAwaiter GetAwaiter();
}
