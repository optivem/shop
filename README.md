# MyShop

[![Latest release](https://img.shields.io/github/v/release/optivem/shop?label=release)](https://github.com/optivem/shop/releases/latest)

A catalog of project templates organized by two independent dimensions: **system** (the application) and **system-test** (the test harness). Each template is self-contained and copy-paste-ready.

**Interviewing or reviewing this repo?** Start with the [guided tour](docs/tour.md).

## Verification

[![meta-prerelease-stage](https://github.com/optivem/shop/actions/workflows/meta-prerelease-stage.yml/badge.svg)](https://github.com/optivem/shop/actions/workflows/meta-prerelease-stage.yml)
[![meta-release-stage](https://github.com/optivem/shop/actions/workflows/meta-release-stage.yml/badge.svg?event=push)](https://github.com/optivem/shop/actions/workflows/meta-release-stage.yml)

**meta-prerelease-stage** — runs the prerelease pipeline (local → commit → Docker Compose acceptance gates) across all languages and architectures; tags the SHA as `meta-v<VERSION>-rc.<N>` on success. Does not release to production. Flavor RCs come only from the manually dispatched cloud acceptance stages (see [Acceptance Stage](docs/pipeline/acceptance-stage.md)).
**meta-release-stage** — takes a meta-rc tag, orchestrates production releases across all 6 flavor prod-stages, tags `meta-v<VERSION>`, and bumps the root meta VERSION via `bump-patch-version-meta`. Each flavor's prod-stage bumps its own per-system VERSION (`system/<arch>/<lang>/VERSION`) post-release. This is the single canonical release path.

## Cleanup

[![cleanup](https://github.com/optivem/shop/actions/workflows/cleanup.yml/badge.svg?event=schedule)](https://github.com/optivem/shop/actions/workflows/cleanup.yml)

Daily cleanup (23:00 UTC) of superseded deployments, prerelease git tags, GitHub releases, and Docker image tags.

## Claude Code on the web (cloud sessions)

A Claude Code cloud session (claude.ai/code) runs in a container whose network is limited to package registries plus the hosts its environment allows. The three languages need different setup. The Java, .NET and Node versions the repo builds with are declared in [toolchains.yaml](toolchains.yaml), which `.claude/cloud-setup.sh` reads:

| Language | Works out of the box? | What to set up |
|---|---|---|
| Java | No | The image ships JDK 21, Gradle and Maven, and Maven Central is an allowed package registry, but every Java project (`system/monolith/java`, `system/multitier/backend-java`, `system/multitier/backend-clean-java`, `system-test/java`, `system-test-legacy/java`) needs a JDK toolchain of the `java` version in [toolchains.yaml](toolchains.yaml), which the image lacks and Gradle can't download here (`api.adoptium.net` is not allowed): `.claude/cloud-setup.sh` installs that `openjdk-<version>-jdk-headless` from apt, otherwise CI is their compile check. |
| TypeScript | Yes | Nothing. The image ships Node 22, and npm is an allowed package registry, so `npm ci && npm run typecheck` works. `.claude/cloud-setup.sh` installs the `node` version in [toolchains.yaml](toolchains.yaml). |
| .NET | No | The image has no .NET SDK, and the SDK download host is not a package registry. Allow it, then install the SDK (below). NuGet restores need no extra host. |

**.NET setup**: in the environment's settings (claude.ai/code, the environment's network access), add the allowed hosts `dot.net` and `builds.dotnet.microsoft.com`. Then add this line to the environment's setup script, so every new session gets the SDK, with `N` replaced by the `dotnet` version in [toolchains.yaml](toolchains.yaml):

```bash
curl -fsSL https://dot.net/v1/dotnet-install.sh | bash -s -- --channel N.0 --install-dir /usr/local/dotnet && ln -sf /usr/local/dotnet/dotnet /usr/local/bin/dotnet || true
```

**System tests (all languages)**: the image ships Docker, but its daemon isn't running at start; run `dockerd > /tmp/dockerd.log 2>&1 &` once per session. Docker Hub images pull out of the box. Keycloak's image comes from quay.io, so also allow `quay.io`, `cdn01.quay.io`, `cdn02.quay.io` and `cdn03.quay.io`; without them the stack can't start and the system tests (`gh optivem test --all-configs`, `system-test run --sample`) run only locally or in CI. The `gh optivem` extension isn't preinstalled either.

The full environment then looks like this: allowed hosts `dot.net`, `builds.dotnet.microsoft.com`, `quay.io`, `cdn01.quay.io`, `cdn02.quay.io`, `cdn03.quay.io` (package registries stay allowed), and the setup script ends with the .NET line above.

## AI testing demos

- [Playwright MCP with Claude Code](docs/ai/playwright-mcp.md): Claude Code drives a real browser to write the shop's E2E tests and triage failing or flaky ones. Setup is in `.mcp.json`; start Claude Code in the repo root and approve the `playwright` server. Cost: Playwright MCP is free and runs locally; Claude Code usage counts against your own plan; the tests it writes run in the normal CI at no extra cost.
- [LLM eval for AI-generated tests](docs/ai/llm-eval.md): scores the E2E tests Claude Code writes from acceptance criteria (deterministic checks: expected DSL steps present, typecheck, runs green). Run `node evals/e2e-test-generation/run-eval.mjs`; each case counts against your Claude plan, `--reference` is free. Not part of CI.
- [AI test-gap review on pull requests](docs/ai/test-gap-review.md): run `scripts/ai-test-gap-review.sh <pr-number>` on your PC; Claude Code reads the PR's diff and comments with the acceptance or E2E tests missing for the change. Comment only, never blocks a merge, never runs in CI.
- [Test environment MCP server](docs/ai/test-env-mcp.md): read-only database queries and container logs of the local Docker stack for Claude Code (`tools/test-env-mcp`, registered in `.mcp.json`; build once with `npm ci && npm run build`). Local only, no secrets, free.

## Test Users

Local Docker, acceptance and QA sign in through Keycloak, which is seeded from [`docker/keycloak/shop-realm.json`](docker/keycloak/shop-realm.json) with these demo test accounts (not real credentials):

| Username | Password | Role |
|---|---|---|
| `customer1` | `customer1-test-password` | `CUSTOMER` |
| `customer2` | `customer2-test-password` | `CUSTOMER` |
| `admin1` | `admin1-test-password` | `ADMIN` |

If you change them, change them in `shop-realm.json`. The system tests sign in as `customer1` and `customer2`, but never as `admin1`: each test that needs an admin creates its own in Keycloak and deletes it afterwards. `admin1` stays in the realm so that people can sign in as an admin by hand (local demos, QA).

Local Docker, acceptance and QA also let a visitor **sign up** (UC-013 Register Customer): the header's "Sign up" link opens Keycloak's registration form, which asks for a shipping country (US, DE or GB). Every new account gets the realm's default role, which holds `CUSTOMER`, so the system tests take it away from each admin they create. Keycloak's *Verify Profile* action is off, so accounts without a country (the seeded users, the ones the tests create) still sign in without a profile form. The cloud acceptance and QA realms already exist and a realm import never updates them, so `deploy-keycloak` applies sign-up to them ([`reconcile-sign-up.sh`](.github/actions/deploy-keycloak/reconcile-sign-up.sh)).

Production (https://shop.optivem.com, realm `shop-prod`) has **none** of these users: [`prod-realm.jq`](docker/keycloak/prod-realm.jq) strips them and [`prod-realm-check.jq`](docker/keycloak/prod-realm-check.jq) fails the image build if any come back. Self-registration is off (decided 2026-11-24: the production Keycloak is shared, so public sign-up there is a separate decision), and new production accounts get no `CUSTOMER` role by default; production accounts are created by hand in the Keycloak admin console. `prod-realm-check.jq` fails the build if either changes.

## Architecture

### Monolith

```mermaid
graph LR
    User -->|UI / API| Monolith
    Monolith -->|REST| ERP
    Monolith -->|REST| Clock
```

### Multitier

```mermaid
graph LR
    User -->|UI| Frontend
    User -->|API| Backend
    Frontend -->|REST| Backend
    Backend -->|REST| ERP
    Backend -->|REST| Clock
```

## Use Cases

All use cases, with their narratives, business rules and acceptance criteria, are indexed in [Use Cases](docs/shared/specs/use-cases/README.md).

```mermaid
graph LR
    Visitor([Visitor])
    Customer([Customer])
    Admin([Admin])

    subgraph Orders
        PlaceOrder(UC-001 Place Order)
        ViewOrder(UC-002 View Order)
        CancelOrder(UC-003 Cancel Order)
        BrowseOrderHistory(UC-011 Browse Order History)
        ShipOrder(UC-012 Ship Order)
        TrackOrder(UC-015 Track Order)
    end

    subgraph Coupons
        PublishCoupon(UC-004 Publish Coupon)
        BrowseCoupons(UC-005 Browse Coupons)
    end

    subgraph Catalog["Catalog and cart"]
        BrowseCatalog(UC-006 Browse Catalog)
        ViewProduct(UC-007 View Product)
        ManageCart(UC-008 Manage Cart)
        CheckOut(UC-009 Check Out)
    end

    subgraph Accounts
        ManageProfile(UC-010 Manage Profile)
        RegisterCustomer(UC-013 Register Customer)
        CreateAdmin(UC-014 Create Admin)
        BrowseCustomers(UC-016 Browse Customers)
    end

    ERP([ERP])
    Tax([Tax])
    Clock([Clock])
    Payment([Payment])
    Carrier([Carrier])
    Email([Email])

    Visitor --> BrowseCatalog
    Visitor --> ViewProduct
    Visitor --> ManageCart
    Visitor --> RegisterCustomer

    Customer --> PlaceOrder
    Customer --> ViewOrder
    Customer --> CancelOrder
    Customer --> TrackOrder
    Customer --> CheckOut
    Customer --> ManageProfile

    Admin --> PublishCoupon
    Admin --> BrowseCoupons
    Admin --> BrowseOrderHistory
    Admin --> ShipOrder
    Admin --> CreateAdmin
    Admin --> BrowseCustomers

    CheckOut -.->|includes| PlaceOrder

    PlaceOrder --> ERP
    BrowseCatalog --> ERP
    ViewProduct --> ERP
    ManageCart --> ERP
    PlaceOrder --> Tax
    PlaceOrder --> Clock
    CancelOrder --> Clock
    PlaceOrder --> Payment
    ShipOrder --> Carrier
    TrackOrder --> Carrier
    PlaceOrder --> Email
    CancelOrder --> Email
    ShipOrder --> Email
```

### Use case dependencies

An acceptance test of one use case often runs others: to set the scenario up (Given) or to check its outcome (Then). The tree reads leaves first: no Given of Create Admin or Register Customer runs another use case, and every arrow points from a use case to the use cases whose tests run it. Solid arrows are Givens, dotted arrows are Thens. Arrows implied by others are left out (Create Admin → Place Order goes through Publish Coupon), and so are a use case's runs of itself. Each use case's narrative lists its full **Dependencies**, including the external systems it stubs; see [how they are derived](docs/shared/specs/use-cases/README.md#dependencies).

```mermaid
graph LR
    CreateAdmin(UC-014 Create Admin)
    CreateCustomer(UC-013 Register Customer)
    PublishCoupon(UC-004 Publish Coupon)
    PlaceOrder(UC-001 Place Order)
    ViewOrder(UC-002 View Order)
    CancelOrder(UC-003 Cancel Order)
    ShipOrder(UC-012 Ship Order)
    BrowseCoupons(UC-005 Browse Coupons)
    ViewAllOrders(UC-011 Browse Order History)
    ManageProfile(UC-010 Manage Profile)
    CheckOut(UC-009 Check Out)

    CreateAdmin --> PublishCoupon
    CreateCustomer --> ManageProfile
    CreateCustomer --> ViewOrder
    CreateCustomer --> ViewAllOrders
    PublishCoupon --> PlaceOrder
    PublishCoupon --> CheckOut
    PlaceOrder --> ViewOrder
    PlaceOrder --> CancelOrder
    PlaceOrder --> ShipOrder
    PlaceOrder --> BrowseCoupons
    PlaceOrder --> ViewAllOrders
    CancelOrder <--> ShipOrder
    CancelOrder --> ViewOrder
    ShipOrder --> ViewOrder
    ManageProfile --> CheckOut

    ViewOrder -.-> PlaceOrder
    ViewOrder -.-> CancelOrder
    ViewOrder -.-> ShipOrder
    ViewOrder -.-> CheckOut
    ViewOrder -.-> ManageProfile
    ViewOrder -.-> CreateCustomer
    BrowseCoupons -.-> PlaceOrder
    BrowseCoupons -.-> PublishCoupon
    BrowseCoupons -.-> CheckOut
```

Browse Catalog (UC-006), View Product (UC-007) and Manage Cart (UC-008) run no other use case; their tests stub only the ERP.

## UX

The four UIs share one storefront UX spec: [Storefront UX](docs/design/shared/storefront-ux.md). It covers routes, page wireframes, visual tokens, and the selector contract the system-test UI drivers depend on.

## System Templates

Pick based on your architecture and language:

### Monolith

| Language | Directory | Framework | Port | SonarCloud |
|---|---|---|---|---|
| Java | `system/monolith/java/` | Spring Boot + Thymeleaf (SSR) | 8080 | [shop-monolith-java](https://sonarcloud.io/project/overview?id=optivem_shop-monolith-java) |
| .NET | `system/monolith/dotnet/` | ASP.NET Core Razor Pages | 8080 | [shop-monolith-dotnet](https://sonarcloud.io/project/overview?id=optivem_shop-monolith-dotnet) |
| TypeScript | `system/monolith/typescript/` | Next.js (SSR) | 3000 | [shop-monolith-typescript](https://sonarcloud.io/project/overview?id=optivem_shop-monolith-typescript) |

### Multitier

#### Frontend

| Language | Directory | Framework | Port | SonarCloud |
|---|---|---|---|---|
| TypeScript | `system/multitier/frontend-react/` | React + Nginx | 8080 | [shop-multitier-frontend-react](https://sonarcloud.io/project/overview?id=optivem_shop-multitier-frontend-react) |

#### Backend

| Language | Directory | Framework | Port | SonarCloud |
|---|---|---|---|---|
| Java | `system/multitier/backend-java/` | Spring Boot API | 8081 | [shop-multitier-backend-java](https://sonarcloud.io/project/overview?id=optivem_shop-multitier-backend-java) |
| .NET | `system/multitier/backend-dotnet/` | ASP.NET Core API | 8081 | [shop-multitier-backend-dotnet](https://sonarcloud.io/project/overview?id=optivem_shop-multitier-backend-dotnet) |
| TypeScript | `system/multitier/backend-typescript/` | NestJS API | 8081 | [shop-multitier-backend-typescript](https://sonarcloud.io/project/overview?id=optivem_shop-multitier-backend-typescript) |

## System-Test Templates

Pick based on your preferred test language (independent of system language):

| Language | Directory | Framework |
|---|---|---|
| Java | `system-test/java/` | JUnit 5 + Playwright |
| .NET | `system-test/dotnet/` | xUnit + Playwright |
| TypeScript | `system-test/typescript/` | Jest + Playwright |

The legacy suites used by the course's migration exercises are separate projects, `system-test-legacy/java/`, `system-test-legacy/dotnet/` and `system-test-legacy/typescript/`. Delete that folder and `system-test/` is unaffected.

Each system-test includes docker-compose files for both architectures in `local` and `pipeline` variants (e.g. `docker-compose.local.monolith.real.yml`, `docker-compose.pipeline.multitier.stub.yml`). Remove the files for the architecture you don't need.

## CI/CD Pipelines

The `.github/workflows/` directory contains runnable pipelines for all 6 matched-language combinations (system + system-test):

### Monolith Java

[![monolith-commit-stage](https://github.com/optivem/shop/actions/workflows/monolith-java-commit-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-java-commit-stage.yml)
[![acceptance-stage](https://github.com/optivem/shop/actions/workflows/monolith-java-acceptance-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-java-acceptance-stage.yml)
[![acceptance-stage-docker-compose](https://github.com/optivem/shop/actions/workflows/monolith-java-acceptance-stage-docker-compose.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-java-acceptance-stage-docker-compose.yml)
[![acceptance-stage-docker-compose-legacy](https://github.com/optivem/shop/actions/workflows/monolith-java-acceptance-stage-docker-compose-legacy.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-java-acceptance-stage-docker-compose-legacy.yml)
[![qa-stage](https://github.com/optivem/shop/actions/workflows/monolith-java-qa-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-java-qa-stage.yml)
[![qa-signoff](https://github.com/optivem/shop/actions/workflows/monolith-java-qa-signoff.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-java-qa-signoff.yml)
[![prod-stage](https://github.com/optivem/shop/actions/workflows/monolith-java-prod-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-java-prod-stage.yml)

### Monolith .NET

[![monolith-commit-stage](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-commit-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-commit-stage.yml)
[![acceptance-stage](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-acceptance-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-acceptance-stage.yml)
[![acceptance-stage-docker-compose](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-acceptance-stage-docker-compose.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-acceptance-stage-docker-compose.yml)
[![acceptance-stage-docker-compose-legacy](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-acceptance-stage-docker-compose-legacy.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-acceptance-stage-docker-compose-legacy.yml)
[![qa-stage](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-qa-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-qa-stage.yml)
[![qa-signoff](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-qa-signoff.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-qa-signoff.yml)
[![prod-stage](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-prod-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-dotnet-prod-stage.yml)

### Monolith TypeScript

[![monolith-commit-stage](https://github.com/optivem/shop/actions/workflows/monolith-typescript-commit-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-typescript-commit-stage.yml)
[![acceptance-stage](https://github.com/optivem/shop/actions/workflows/monolith-typescript-acceptance-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-typescript-acceptance-stage.yml)
[![acceptance-stage-docker-compose](https://github.com/optivem/shop/actions/workflows/monolith-typescript-acceptance-stage-docker-compose.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-typescript-acceptance-stage-docker-compose.yml)
[![acceptance-stage-docker-compose-legacy](https://github.com/optivem/shop/actions/workflows/monolith-typescript-acceptance-stage-docker-compose-legacy.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-typescript-acceptance-stage-docker-compose-legacy.yml)
[![qa-stage](https://github.com/optivem/shop/actions/workflows/monolith-typescript-qa-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-typescript-qa-stage.yml)
[![qa-signoff](https://github.com/optivem/shop/actions/workflows/monolith-typescript-qa-signoff.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-typescript-qa-signoff.yml)
[![prod-stage](https://github.com/optivem/shop/actions/workflows/monolith-typescript-prod-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/monolith-typescript-prod-stage.yml)

### Multitier Java

[![backend-commit-stage](https://github.com/optivem/shop/actions/workflows/multitier-backend-java-commit-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-backend-java-commit-stage.yml)
[![frontend-commit-stage](https://github.com/optivem/shop/actions/workflows/multitier-frontend-react-commit-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-frontend-react-commit-stage.yml)
[![acceptance-stage](https://github.com/optivem/shop/actions/workflows/multitier-java-acceptance-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-java-acceptance-stage.yml)
[![acceptance-stage-docker-compose](https://github.com/optivem/shop/actions/workflows/multitier-java-acceptance-stage-docker-compose.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-java-acceptance-stage-docker-compose.yml)
[![acceptance-stage-docker-compose-legacy](https://github.com/optivem/shop/actions/workflows/multitier-java-acceptance-stage-docker-compose-legacy.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-java-acceptance-stage-docker-compose-legacy.yml)
[![qa-stage](https://github.com/optivem/shop/actions/workflows/multitier-java-qa-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-java-qa-stage.yml)
[![qa-signoff](https://github.com/optivem/shop/actions/workflows/multitier-java-qa-signoff.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-java-qa-signoff.yml)
[![prod-stage](https://github.com/optivem/shop/actions/workflows/multitier-java-prod-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-java-prod-stage.yml)

### Multitier .NET

[![backend-commit-stage](https://github.com/optivem/shop/actions/workflows/multitier-backend-dotnet-commit-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-backend-dotnet-commit-stage.yml)
[![frontend-commit-stage](https://github.com/optivem/shop/actions/workflows/multitier-frontend-react-commit-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-frontend-react-commit-stage.yml)
[![acceptance-stage](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-acceptance-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-acceptance-stage.yml)
[![acceptance-stage-docker-compose](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-acceptance-stage-docker-compose.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-acceptance-stage-docker-compose.yml)
[![acceptance-stage-docker-compose-legacy](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-acceptance-stage-docker-compose-legacy.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-acceptance-stage-docker-compose-legacy.yml)
[![qa-stage](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-qa-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-qa-stage.yml)
[![qa-signoff](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-qa-signoff.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-qa-signoff.yml)
[![prod-stage](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-prod-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-dotnet-prod-stage.yml)

### Multitier TypeScript

[![backend-commit-stage](https://github.com/optivem/shop/actions/workflows/multitier-backend-typescript-commit-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-backend-typescript-commit-stage.yml)
[![frontend-commit-stage](https://github.com/optivem/shop/actions/workflows/multitier-frontend-react-commit-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-frontend-react-commit-stage.yml)
[![acceptance-stage](https://github.com/optivem/shop/actions/workflows/multitier-typescript-acceptance-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-typescript-acceptance-stage.yml)
[![acceptance-stage-docker-compose](https://github.com/optivem/shop/actions/workflows/multitier-typescript-acceptance-stage-docker-compose.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-typescript-acceptance-stage-docker-compose.yml)
[![acceptance-stage-docker-compose-legacy](https://github.com/optivem/shop/actions/workflows/multitier-typescript-acceptance-stage-docker-compose-legacy.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-typescript-acceptance-stage-docker-compose-legacy.yml)
[![qa-stage](https://github.com/optivem/shop/actions/workflows/multitier-typescript-qa-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-typescript-qa-stage.yml)
[![qa-signoff](https://github.com/optivem/shop/actions/workflows/multitier-typescript-qa-signoff.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-typescript-qa-signoff.yml)
[![prod-stage](https://github.com/optivem/shop/actions/workflows/multitier-typescript-prod-stage.yml/badge.svg?branch=main)](https://github.com/optivem/shop/actions/workflows/multitier-typescript-prod-stage.yml)

- **Commit stages** trigger automatically on push via path filters
- **Docker Compose acceptance gates** (`acceptance-stage-docker-compose`, `-legacy`) run in every prerelease pipeline run, on the GitHub runner. They are free and tag nothing
- **Cloud acceptance stage** (`acceptance-stage`, Cloud Run) is manual; run it on a commit that passed both gates. It is the only workflow that creates release candidates
- **QA, QA sign-off and production stages** are manual and deploy to Cloud Run; each has a commented-out Docker Compose alternative, which is only a zero-cost stand-in

Details: [Commit Stage](docs/pipeline/commit-stage.md), [Acceptance Stage](docs/pipeline/acceptance-stage.md) (including why legacy is a separate, deletable workflow), [QA and Production Stages](docs/pipeline/qa-and-prod-stages.md), the [Environments](docs/environments.md) (acceptance, E2E, QA, production) and their URLs, the cloud setup and [cost model](https://github.com/optivem/gh-optivem/blob/main/internal/scaffolding/cloudsetup/bundle/terraform/README.md#cost), the opt-in [edge rate limiting](docs/operations/edge-rate-limiting.md) (login limits are Keycloak's brute-force detection), and the operations runbooks: [deploy](docs/operations/deploy.md), [rollback](docs/operations/rollback.md), [DB restore](docs/operations/db-restore.md), [dependency outage](docs/operations/dependency-outage.md), [SLOs and alerts](docs/operations/slos.md).

Events: the [OrderPlaced event](docs/events/order-placed.md) (its schema, the Kafka broker in Docker Compose and the Pact message contract).
