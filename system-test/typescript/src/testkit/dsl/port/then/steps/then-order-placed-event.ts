/** The OrderPlaced event of the order the executed operation placed. */
export interface ThenOrderPlacedEvent extends PromiseLike<void> {
  isPublished(): this;
}
