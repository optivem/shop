import { mkdir } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import type { Page } from '@playwright/test';
import { TestUsers, type TestUser } from '../http/test-user.js';

const USERNAME_SELECTOR = '#username';
const PASSWORD_SELECTOR = '#password';
const SUBMIT_SELECTOR = '#kc-login';
const REGISTER_FORM_SELECTOR = '#kc-register-form';
const REGISTER_SUBMIT_SELECTOR = "#kc-register-form [type='submit']";
/** The field errors Keycloak shows on a rejected registration (e.g. a username that is taken). */
const REGISTER_ERROR_SELECTOR = '#kc-register-form .kc-feedback-text';
const PASSWORD_CONFIRM_SELECTOR = '#password-confirm';
const EMAIL_SELECTOR = '#email';
const FIRST_NAME_SELECTOR = '#firstName';
const LAST_NAME_SELECTOR = '#lastName';
const COUNTRY_SELECTOR = '#country';
/** The storefront's header link for anonymous visitors; apps that force login on every page never show it. */
const SIGN_IN_SELECTOR = "[data-testid='sign-in']";
/**
 * The alert the app shows when the OIDC code exchange fails (the code stays in the URL, the app never shows).
 * Only this alert: a page's own alert (e.g. the catalog's "Products are temporarily unavailable.") is not a
 * failed sign-in, so the wait goes on for the app.
 */
const SIGN_IN_ERROR_SELECTOR = "[data-testid='sign-in-error']";
const TIMEOUT_MS = 30_000;

class SignInFailedError extends Error {}

/** Logs the browser in on the Keycloak login form when the app redirects there. */
export class KeycloakUiLogin {
  private constructor(
    private readonly keycloakBaseUrl: string,
    private readonly user: TestUser,
  ) {}

  /** Returns undefined when no Keycloak URL is configured (the system under test has no login). */
  static forBaseUrl(keycloakBaseUrl: string | undefined, user: TestUser = TestUsers.CUSTOMER): KeycloakUiLogin | undefined {
    if (!keycloakBaseUrl) return undefined;
    return new KeycloakUiLogin(keycloakBaseUrl, user);
  }

  getUser(): TestUser {
    return this.user;
  }

  /**
   * Waits until the Keycloak login form, the app-ready selector or the "Sign In" link shows, and logs in if needed.
   * An app with an anonymous storefront shows "Sign In" instead of redirecting, so it is clicked to reach the login.
   */
  async ensureLoggedIn(page: Page, appReadySelector: string): Promise<void> {
    await page.waitForSelector(`${SUBMIT_SELECTOR}, ${appReadySelector}, ${SIGN_IN_SELECTOR}`, { timeout: TIMEOUT_MS });
    if (!this.isLoginPage(page) && !(await page.isVisible(appReadySelector)) && (await page.isVisible(SIGN_IN_SELECTOR))) {
      await page.click(SIGN_IN_SELECTOR);
      // Keycloak shows its form, or sends the browser straight back when it already has a session.
      await page.waitForSelector(`${SUBMIT_SELECTOR}, ${appReadySelector}`, { timeout: TIMEOUT_MS });
    }
    if (this.isLoginPage(page)) {
      await this.login(page);
      await this.awaitAppReady(page, appReadySelector);
    }
  }

  /**
   * Waits for the app after a login. When the app does not show (a blank or intermediate page after the redirect
   * back), the sign-in is retried once: the login form again if the browser is still on Keycloak, else a reload.
   * If the app still does not show, fails with the page URL and a screenshot file.
   */
  private async awaitAppReady(page: Page, appReadySelector: string): Promise<void> {
    try {
      await this.waitForApp(page, appReadySelector);
      return;
    } catch (failure) {
      if (failure instanceof SignInFailedError) throw failure;
      console.error(`Sign-in did not return to the app at ${page.url()}; retrying once`);
    }
    if (this.isLoginPage(page)) {
      await this.login(page);
    } else {
      await page.reload();
    }
    try {
      await this.waitForApp(page, appReadySelector);
    } catch (retryFailure) {
      if (retryFailure instanceof SignInFailedError) throw retryFailure;
      throw new Error(
        `Sign-in did not return to the app (waiting for '${appReadySelector}'). Page URL: ${page.url()}. Screenshot: ${await saveScreenshot(page)}`,
        { cause: retryFailure },
      );
    }
  }

  /** Waits for the app; fails at once with the alert's text when the app shows a sign-in error instead. */
  private async waitForApp(page: Page, appReadySelector: string): Promise<void> {
    await page.waitForSelector(`${appReadySelector}, ${SIGN_IN_ERROR_SELECTOR}`, { timeout: TIMEOUT_MS });
    if (!(await page.isVisible(appReadySelector))) {
      const alertText = (await page.locator(SIGN_IN_ERROR_SELECTOR).first().innerText()).trim();
      throw new SignInFailedError(`Sign-in failed: the app showed an error alert: '${alertText}'. Page URL: ${page.url()}`);
    }
  }

  /**
   * Fills in and submits Keycloak's registration form (UC-013) for this login's user, then waits until the app
   * shows `appReadySelector`.
   * @returns undefined when the app was reached, else the errors the registration form showed
   */
  async register(
    page: Page,
    email: string,
    firstName: string,
    lastName: string,
    country: string,
    appReadySelector: string,
  ): Promise<string | undefined> {
    await page.waitForSelector(REGISTER_FORM_SELECTOR, { timeout: TIMEOUT_MS });
    await page.fill(USERNAME_SELECTOR, this.user.username);
    await page.fill(PASSWORD_SELECTOR, this.user.password);
    await page.fill(PASSWORD_CONFIRM_SELECTOR, this.user.password);
    await page.fill(EMAIL_SELECTOR, email);
    await page.fill(FIRST_NAME_SELECTOR, firstName);
    await page.fill(LAST_NAME_SELECTOR, lastName);
    await page.selectOption(COUNTRY_SELECTOR, country);
    await page.click(REGISTER_SUBMIT_SELECTOR);
    await page.waitForSelector(`${appReadySelector}, ${REGISTER_ERROR_SELECTOR}`, { timeout: TIMEOUT_MS });
    if (this.isLoginPage(page)) {
      return (await page.locator(REGISTER_ERROR_SELECTOR).allInnerTexts()).join('; ');
    }
    return undefined;
  }

  /** Waits for the login form, without filling it in. */
  async waitForLoginForm(page: Page): Promise<void> {
    await page.waitForSelector(SUBMIT_SELECTOR, { timeout: TIMEOUT_MS });
  }

  isLoginPage(page: Page): boolean {
    return page.url().startsWith(this.keycloakBaseUrl);
  }

  private async login(page: Page): Promise<void> {
    await page.waitForSelector(SUBMIT_SELECTOR, { timeout: TIMEOUT_MS });
    await page.fill(USERNAME_SELECTOR, this.user.username);
    await page.fill(PASSWORD_SELECTOR, this.user.password);
    await page.click(SUBMIT_SELECTOR);
    await page.waitForURL((url) => !url.toString().startsWith(this.keycloakBaseUrl), { timeout: TIMEOUT_MS });
  }
}

async function saveScreenshot(page: Page): Promise<string> {
  try {
    const path = resolve('test-results', `keycloak-login-failure-${Date.now()}.png`);
    await mkdir(dirname(path), { recursive: true });
    await page.screenshot({ path });
    return path;
  } catch (e) {
    return `not saved (${e instanceof Error ? e.message : String(e)})`;
  }
}

const HOME_READY_SELECTOR = "a[href='/order-history']";

/** For raw Playwright tests: logs in when the app redirects to Keycloak; does nothing when auth is not configured. */
export async function loginToMyShopUiIfRequired(page: Page, keycloakBaseUrl: string | undefined): Promise<void> {
  await KeycloakUiLogin.forBaseUrl(keycloakBaseUrl)?.ensureLoggedIn(page, HOME_READY_SELECTOR);
}
