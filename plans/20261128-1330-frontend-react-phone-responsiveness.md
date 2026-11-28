# 2026-11-28 13:30 UTC — Phone responsiveness pass (frontend-react)
> 🤖 **Picked up by agent** — `Valentina_Desk` at `2026-11-28T12:52:58Z`

## TL;DR

**Why:** A screenshot audit of every storefront screen at 360 / 768 / 1280 px (en, de, fr, sr) showed that phone layouts lose space and content: a table runs off-screen, the header eats a third of the first screen, and long translations break buttons.
**End result:** Every `system/multitier/frontend-react` screen fits a 360 px phone in all four languages with no sideways page scroll, no cut-off text, and the first product visible without scrolling past the header.

## Outcomes

- No screen scrolls sideways at 360 px; tables either become cards or scroll inside their own container with all columns reachable.
- The phone header (utility strip + logo row + account row + search) is noticeably shorter than today's ~330 px.
- Button labels stay on one line, or wrap deliberately, in German and French.
- English text, `aria-label`s, `data-testid`s and class names the e2e drivers use stay unchanged, so system tests are unaffected.

## Already done (2026-11-28, `564438e5`, quick-deployed)

- Language picker shows the short code only (EN / DE / FR / СР), with the native name as the accessible label.
- Wake-up dialog on phones hides the big node icons and wraps node names instead of ellipsizing them.

## ▶ Next executable step (resume here)

Step 1.

## Steps

- [ ] Step 1: **Order history table on phones.** At 360 px the table (`OrderHistoryTable.tsx`) overflows to the right; the SKU column header is cut ("SK") and later columns are only reachable by sideways scrolling. Recommended: below 576 px render each order as a stacked card (order number, date, status, total) and keep the table for wider screens, because a 5+ column table can't be read at phone width. Check `CouponTable.tsx` (admin coupons) for the same pattern and apply the same fix.
- [ ] Step 2: **Shorter phone header.** At 360 px the header is ~330 px tall before any content: the utility strip wraps into two rows (free shipping, 30-day returns, language picker), and the signed-in name + Sign out button take their own row under the logo. Recommended: on phones show only one utility message (or none) beside the language picker, and move the user name / Sign out into the hamburger menu or an icon button next to the cart, so logo, account and cart share one row.
- [ ] Step 3: **Product card buttons in de/fr.** In the two-column phone grid, "Ajouter au panier" and the German equivalent wrap onto two lines, making the buttons tall and uneven. Recommended: on phones use a shorter label or an icon-plus-short-text button (keep the English text and `aria-label` byte-identical for the e2e tests), or drop to slightly smaller button padding/font so it fits on one line.
- [ ] Step 4: **Review the screens not yet inspected.** Checkout, new order (quick order), account, admin coupons and order details were captured but not reviewed. Re-capture them at 360 px in en and de, and add any issues found as new steps here.
- [ ] Step 5: **Verify and ship.** `npx tsc --noEmit` and `npx vitest run` in `system/multitier/frontend-react`, re-capture every screen at 360 / 768 / 1280 px in en and de to confirm no regressions, commit via `/commit`, then dispatch `quick-deploy-multitier-typescript.yml`.

## How the audit was done

A throwaway Playwright script (using `system-test/typescript/node_modules`) against the local multitier stack on `:3311`: for each width and language it set `localStorage['shop.language']`, visited every route from `App.tsx` (anonymous, then signed in as `customer1` and `admin1` via the Keycloak form), took full-page screenshots, and flagged elements extending past the viewport, text spilling or ellipsized in its box, and tap targets under 32 px. The wake-up dialog was captured by delaying `/api/products` with `page.route`. Re-create it the same way if needed; it is not checked in.

## Related

- `plans/20261128-0152-frontend-react-language-switcher.md` Step 9 (manual phone-width check per language) overlaps Step 4 here; tick both when done.
