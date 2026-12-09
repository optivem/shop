// Where the browser goes back to after the Keycloak login (storefront-ux §6.4).

/**
 * Only same-app paths are followed, so a crafted returnUrl can't send the visitor to another site. Control
 * characters are rejected too: browsers strip tab, CR and LF from a URL, so '/\t/evil.com' would become '//evil.com'.
 */
export function safeReturnUrl(value: unknown, fallback = '/'): string {
  if (
    typeof value !== 'string' ||
    !value.startsWith('/') ||
    value.startsWith('//') ||
    value.startsWith('/\\') ||
    [...value].some((c) => c < '\u0020' || c === '\u007f')
  ) {
    return fallback;
  }
  return value;
}

/** The login state carried through Keycloak: the page to come back to. */
export interface SigninState {
  returnUrl: string;
}

export function returnUrlFromState(state: unknown): string | undefined {
  if (typeof state !== 'object' || state === null) return undefined;
  const returnUrl = (state as Partial<SigninState>).returnUrl;
  return typeof returnUrl === 'string' ? safeReturnUrl(returnUrl) : undefined;
}

export function currentPath(): string {
  return `${globalThis.location.pathname}${globalThis.location.search}`;
}
