/**
 * Marker base type for port-layer "Given" steps. Subtypes (GivenClock,
 * GivenCountry, etc.) extend this. Kept as a common anchor; the port
 * interfaces do not share a concrete
 * contract because each step exposes domain-specific methods.
 */
export type GivenStep = object;
