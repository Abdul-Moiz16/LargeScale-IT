# Roadmap: every file the finished project needs

Companion to [DESIGN.md](DESIGN.md): the design says *what* the system does; this file says *which files* build it, in which lab, in what order.

**Status:** done · in progress · to do · later (waiting for the course to cover it)

## 1. The finished tree at a glance

```
LargeScale-IT/
├── pom.xml                          [done] build + dependencies (grows in Lab 3 and 4)
├── README.md                        [done] how to run (env vars added later)
├── .gitignore                       [done]
├── .env.example                     [to do] list of required env vars, no values
├── mvnw, mvnw.cmd, .mvn/            [to do] Maven wrapper (reproducible builds)
├── Dockerfile                       [later] multi-stage container build
├── .dockerignore                    [later]
├── .gitlab-ci.yml                   [later] build → test → image → deploy
├── infra/                           [later] OpenTofu: cloud resources as code
│   ├── main.tf
│   ├── variables.tf
│   └── outputs.tf
├── docs/
│   ├── DESIGN.md                    [done] process, entities, API, S3 layout, decision log
│   ├── ROADMAP.md                   [done] this file
│   ├── evidence/                    [to do] screenshots for the report (403s, restarts, pipeline)
│   └── *.pdf, image.png             [done] course material + rubric
└── src/
    ├── main/
    │   ├── java/lsit/
    │   │   ├── Main.java            [done]
    │   │   ├── Config.java          [to do] Lab 3: security + GitLab role mapping
    │   │   ├── S3Config.java        [to do] Lab 4: shared S3 client
    │   │   ├── Models/              [in progress] business entities (core)
    │   │   ├── Exceptions/          [to do] NotFound / Conflict
    │   │   ├── Repositories/        [in progress] storage interfaces + implementations
    │   │   └── Controllers/         [in progress] REST endpoints
    │   └── resources/
    │       └── application.yml      [to do] Lab 3 + 4 settings (from env vars)
    └── test/java/lsit/              [to do] automated tests (needed for the CI test stage)
```

## 2. Source code: `src/main/java/lsit/`

### Root package

| File | What it's for | Lab | Status |
|---|---|---|---|
| `Main.java` | Starts Spring Boot (`@SpringBootApplication`). Nothing else ever goes here. | 2 | done |
| `Config.java` | Security: the filter chain (login via GitLab, which URLs need login), and `gitlabUserService`, which turns GitLab groups into `ROLE_…` and builds the `issuer#sub` user id. Copy the *lambda* style from Live Coding 2 section 5 (the old `.oauth2Login()` style doesn't compile on Spring Security 7). | 3 | to do |
| `S3Config.java` | Builds **one** `S3Client` bean (endpoint, credentials, path-style, region) from `application.yml`, shared by all three S3 repos instead of each building its own. Only active when `repositories.type=s3`. | 4 | to do |

### `Models/`: the business entities (core, depends on nothing)

| File | What it's for | DDD type | Lab | Status |
|---|---|---|---|---|
| `Address.java` | Street, house number, postal code, city. Embedded in `Restaurant` and `Order`. | Value object | 2 | done |
| `Restaurant.java` | id, ownerId, name, address, open. | Entity, aggregate root | 2 | done |
| `MenuItem.java` | id, restaurantId, name, description, priceCents, available. | Entity, aggregate root | 2 | to do |
| `OrderStatus.java` | Enum: `PLACED, ACCEPTED, REJECTED, CANCELLED, READY_FOR_PICKUP, PICKED_UP, DELIVERED`. | Enum | 2 | to do |
| `OrderLine.java` | menuItemId, name, unitPriceCents, quantity: a snapshot copied from the menu at order time. | Value object | 2 | to do |
| `Order.java` | All order fields (DESIGN.md §5) **plus the lifecycle methods**: `accept()`, `reject(reason)`, `cancel()`, `markReady()`, `claim(courierId)`, `pickUp()`, `deliver()`. Each checks the current status and throws `ConflictException` on an illegal move, so the rules live in one place. | Entity, aggregate root | 2 | to do |
| `Views.java` | Empty marker interfaces for `@JsonView`: `Customer`, `RestaurantOwner`, `Courier`. Decide which fields each role sees (DESIGN.md §7). | — | 2 | to do |

### `Exceptions/`: domain errors (core)

| File | What it's for | Lab | Status |
|---|---|---|---|
| `NotFoundException.java` | "No such restaurant / menu item / order", or "not yours" (we answer 404 for both, decision in DESIGN.md §11). | 2 | to do |
| `ConflictException.java` | Illegal status change, order already claimed, or a concurrent write lost the race. | 2 | to do |

Input errors (missing name, quantity < 1) use Spring's `ResponseStatusException(BAD_REQUEST)` directly in the controller; no extra class is needed.

### `Repositories/`: storage (interfaces = core, implementations = infrastructure)

| File | What it's for | Lab | Status |
|---|---|---|---|
| `IRestaurantRepo.java` | `create`, `getById`, `getAll`, `setOpen`. | 2 | done |
| `InMemoryRestaurantRepo.java` | `ConcurrentHashMap` implementation. Generates ids, starts restaurants closed. | 2 | in progress (empty class) |
| `IMenuItemRepo.java` | `create`, `getById(restaurantId, itemId)`, `getByRestaurant(restaurantId)`, `update(item)` (price/availability only). **Do this early: orders depend on it.** | 2 | to do |
| `InMemoryMenuItemRepo.java` | In-memory implementation of the above. | 2 | to do |
| `IOrderRepo.java` | `create`, `getById`, `getByCustomer(userId)`, `getActiveByRestaurant(restaurantId)`, `getClaimable()`, `update(order)`. `update` throws `ConflictException` if the order changed since it was read: this is the contract the S3 conditional write fulfils later. | 2 | to do |
| `InMemoryOrderRepo.java` | In-memory implementation. Uses a version number per order and `ConcurrentHashMap.replace(key, old, new)`, so the conflict rule already holds in memory. | 2 | to do |
| `S3Store.java` | Small shared helper for the S3 repos: read JSON + ETag, write JSON (optionally with `If-Match` / `If-None-Match`), list keys under a prefix, put/delete empty marker objects, hash user ids. Avoids writing the same S3 code three times. | 4 | to do |
| `S3RestaurantRepo.java` | `restaurants/<rid>` + `index/open-restaurants/<rid>` markers. | 4 | to do |
| `S3MenuItemRepo.java` | `menu-items/<rid>/<itemId>`. | 4 | to do |
| `S3OrderRepo.java` | `orders/<oid>` + `index/customer-orders/…`, `index/restaurant-active/…`, `index/claimable/…` markers; conditional writes; marker order from DESIGN.md §9. The hardest file in the project. | 4 | to do |

Every in-memory repo gets `@ConditionalOnProperty(name="repositories.type", havingValue="inmemory", matchIfMissing=true)` and every S3 repo `havingValue="s3"` (Lab 4). Until then, plain `@Repository` is enough.

### `Controllers/`: the REST endpoints (outer layer)

| File | What it's for | Lab | Status |
|---|---|---|---|
| `HomeController.java` | `GET /` hello. In Lab 3, temporarily also `GET /user` to inspect what GitLab sends, removed or restricted afterwards. | 2/3 | done |
| `RestaurantController.java` | Steps 1–6: register restaurant, open/close, add menu item, change price/availability, browse open restaurants, view menu. | 2 | to do |
| `OrderController.java` | Steps 7–17: place, track, cancel, see incoming (`GET /restaurants/{id}/orders` lives here because it needs the order repo), accept, reject, ready, claimable, claim, pick up, deliver. Each step = one method, calling one `Order` lifecycle method. | 2 | to do |
| `ApiExceptionHandler.java` | `@RestControllerAdvice`: turns `NotFoundException` → 404 and `ConflictException` → 409 with a small JSON body `{ "error": "…" }`, in one place instead of try/catch in every method. | 2 | to do |
| `CurrentUser.java` | Helper that reads the logged-in user's `issuer#sub` (the `id` attribute set in `Config.gitlabUserService`) so controllers can set and check `ownerId` / `customerId` / `courierId`. | 3 | to do |

## 3. Configuration and build

| File | What it's for | Lab | Status |
|---|---|---|---|
| `pom.xml` | Java 25, Spring Boot 4.1.2, webmvc, springdoc. **Lab 2:** add `spring-boot-starter-test` (test scope). **Lab 3:** add `spring-boot-starter-security`, `spring-boot-starter-oauth2-client`. **Lab 4:** add `software.amazon.awssdk:s3` `2.57.8` (pinned, not managed by Spring Boot). | 2–4 | done (base) |
| `src/main/resources/application.yml` | **Lab 3:** GitLab OIDC registration (`${GITLAB_CLIENT_ID}`, `${GITLAB_CLIENT_SECRET}`, issuer `https://gitlab.maastrichtuniversity.nl`, `user-name-attribute: sub`). **Lab 4:** `repositories.type: s3` and the S3 settings (`${S3_BUCKET}`, `${S3_ACCESS_KEY}`, `${S3_SECRET_KEY}`, endpoint, prefix). Never contains real secrets. | 3–4 | to do |
| `.env.example` | Names of every env var the app needs, with empty values, so a teammate knows what to set. The real `.env` is gitignored. | 3 | to do |
| `mvnw`, `mvnw.cmd`, `.mvn/wrapper/` | Maven wrapper (`mvn wrapper:wrapper`): builds with the same Maven version everywhere, including CI. Rubric: "reproducible codebase". | any | to do |
| `README.md` | How to run locally, which env vars, link to DESIGN/ROADMAP. Update after Lab 3 and 4. | all | done (base) |

## 4. Tests: `src/test/java/lsit/`

Needed because the CI pipeline must *build, test and deploy* (rubric).

| File | What it tests | Lab | Status |
|---|---|---|---|
| `Models/OrderTest.java` | Every allowed status change works; every illegal one throws `ConflictException`; `claim` only once. Plain JUnit, no Spring: fast. | 2 | to do |
| `Repositories/InMemoryOrderRepoTest.java` | Two updates from the same old version: the second gets `ConflictException` (the "two couriers" case). | 2 | to do |
| `Controllers/RestaurantControllerTest.java` | `MockMvc`: 201/200 on valid input, 400 on missing name, 404 on unknown id. | 2 | to do |
| `Controllers/OrderControllerTest.java` | Happy path PLACED → DELIVERED; 409 on illegal step. From Lab 3: 403 for wrong role (`@WithMockUser(roles=…)` / `oauth2Login()`). | 2–3 | to do |
| `MainTest.java` | `@SpringBootTest` context loads (catches wiring mistakes like two repos for one interface). | 2 | to do |

## 5. Deployment and automation (waiting for the course)

| File | What it's for | Status |
|---|---|---|
| `Dockerfile` | Multi-stage: stage 1 builds the jar with Maven, stage 2 copies only the jar onto a slim Java 25 runtime. Config comes from env vars, so the same image runs anywhere. | later |
| `.dockerignore` | Keeps `target/`, `docs/`, `.git/` out of the image build. | later |
| `.gitlab-ci.yml` | Pipeline on every push: `build` (mvn verify, runs the tests) → `package` (docker build, push to GitLab container registry) → `deploy` (tofu apply + run the new image). Secrets come from masked CI/CD variables. | later |
| `infra/main.tf` | OpenTofu description of the cloud resources (compute/container service, S3 bucket, network). Running it twice changes nothing (idempotent). | later |
| `infra/variables.tf`, `infra/outputs.tf` | Inputs (region, image tag, secrets passed in from CI) and outputs (the public URL, which is also added as a redirect URI to the GitLab Application). | later |

## 6. Report material

| File | What it's for | Status |
|---|---|---|
| `docs/DESIGN.md` §11 | Decision log: add a row whenever you make a choice. This is the raw material for the 45-point report. | ongoing |
| `docs/evidence/` | Screenshots as you go: login redirect, 403 for wrong role, data surviving a restart, two app copies on one bucket, green pipeline. | to do |
| Report (5–10 pages) | Sections from the rubric: Business Process · Flow & API Mapping · Identity Management · Persistence · Automation & IaC. Focus on *why* and trade-offs, not description. | to do end |

## 7. Build order

Each milestone ends with something you can try in Swagger UI.

- [x] **Lab 1:** design: DESIGN.md
- [ ] **Lab 2a, restaurants:** `InMemoryRestaurantRepo` → `RestaurantController` (steps 1, 2, 5)
- [ ] **Lab 2b, menu:** `MenuItem` → `IMenuItemRepo` → `InMemoryMenuItemRepo` → menu endpoints (steps 3, 4, 6)
- [ ] **Lab 2c, errors:** `Exceptions/` + `ApiExceptionHandler`; switch existing `null` checks to `NotFoundException`
- [ ] **Lab 2d, orders:** `OrderStatus`, `OrderLine`, `Order` (+ lifecycle) → `IOrderRepo` → `InMemoryOrderRepo` → `OrderController` (steps 7–17)
- [ ] **Lab 2e, views and tests:** `Views.java` + `@JsonView`; `OrderTest`, controller tests
- [ ] **Lab 3:** GitLab group + subgroups + Application → `pom.xml` + `application.yml` → `Config.java` → `@PreAuthorize` everywhere → `CurrentUser` + ownership checks → test redirect/403/200 per role
- [ ] **Lab 4:** verify conditional writes on MinIO → `S3Config` + `S3Store` → `S3RestaurantRepo`, `S3MenuItemRepo`, `S3OrderRepo` → `repositories.type: s3` as primary → restart test + two-copies test
- [ ] **Later:** Maven wrapper → `Dockerfile` → `.gitlab-ci.yml` → `infra/*.tf` → deploy stage
- [ ] **End:** report, final README, everyone can explain every file

Lab 3 and the restaurant/menu half of Lab 4 don't depend on each other. Once Lab 2a/2b are done, they can be worked on in parallel.
