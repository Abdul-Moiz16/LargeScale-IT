# Roadmap: every file the finished project needs

Companion to [DESIGN.md](DESIGN.md): the design says *what* the system does; this file says *which files* build it, in which lab, in what order.

**Status:** done · in progress · to do · later (waiting for the course to cover it)

## 0. What is left to finish the project

Where we stand (2026-12-03): the application is complete **and deployed**. All 17 process steps, GitLab login with roles and ownership, S3 storage and 38 tests are on `main`; every push to `main` is tested, built and deployed to our CSlab VM (http://145.98.112.167/) by the GitLab pipeline. What is left is **polish** (G7), the **report** (G8) and the **hand-in** (G9).

| # | Goal | Done when | Rubric part | Status |
|---|---|---|---|---|
| G1 | **Role check proof** (Lab 3) | An account without the courier role calls `GET /orders/claimable` and gets 403; screenshot in `docs/evidence/` | 2 (RBAC end to end) | done: `lab3-403.png` shows `POST /restaurants` → 403 for an account without the restaurant role (same check, other role) |
| G2 | **Persistence proof** (Lab 4) | With real S3: data survives an app restart; two app copies on one bucket see the same orders; a conditional write (`If-Match`) is refused by the real service. Screenshots in `docs/evidence/` | 2 (persists across restarts) | done: `lab4-restart-*.png`, `lab4-two-copies-claimable.png`, `lab4-claim-200.png`, `lab4-claim-409.png`; `If-Match` refusal checked on MinIO play (DESIGN.md §9) |
| G3 | **Container image** | `mvnw` (Maven wrapper), multi-stage `Dockerfile`, `.dockerignore`; the image builds and runs locally (`docker run --env-file .env ...`; Podman uses the same file) and login + Swagger work | 2 (reproducible), 3 (clean Dockerfiles) | done 2026-12-03: image `food-delivery` (about 410 MB: Ubuntu 117, JRE 201, jar 50 of which our classes 94 kB), runs as non-root user `app`, login and Swagger work from the container |
| G4 | **VM on FSE CSlab** | A Debian 13 VM `i<student number>-...` exists; GitLab Runner and Podman are installed; our image runs on it; the VM's address is added as a redirect URI to the GitLab Application, so login works on the deployed app | 3 (deploys the stack) | done 2026-12-03: VM `i6375558-food` (145.98.112.167), GitLab Runner with shell executor as user `gitlab-runner`, app on port 80, login works on the VM, comes back by itself after `sudo reboot` |
| G5 | **CI pipeline** | `.gitlab-ci.yml` runs on every push: build → test → build image → deploy to the VM, without manual steps; secrets are masked CI/CD variables; pipeline is green (screenshot) | 3 (green pipeline, no manual steps) | done 2026-12-03: `test` → `build` → `deploy`, deploy only on `main` (same commit: 2 stages on a branch, 3 on `main`), protected + masked variables, `curl --fail` check after deploy; `pipeline-green.png` |
| G6 | **Infrastructure as code** | The VM's starting state and setup are files in the repo; running the setup twice changes nothing | 3 (idempotent IaC) | done 2026-12-03: `infra/cloudinit.yaml` + `infra/setup-vm.sh`; a second run on the live VM installed and changed nothing (`setup-idempotent.png`). As in Live Coding 4, the course's IaC is cloud-init + setup commands, not OpenTofu |
| G7 | **Polish** | Malformed JSON gives our own `{ "error": ... }` 400 instead of Spring's default; decision on login sessions with several app copies (DESIGN.md §8) | 2 (error handling and validation) | to do (small) |
| G8 | **Report** (5–10 pages) | Sections Business Process · Flow & API Mapping · Identity Management · Persistence · Automation & IaC, each explaining *why* and the trade-offs, using DESIGN.md §11 and `docs/evidence/` | 1 (45 points) | to do |
| G9 | **Hand-in** | README final, `main` on GitLab up to date, both of us can explain every file | all | to do |

Order: G1 and G2 done on 2026-12-02, G3 to G6 on 2026-12-03. G7 is small and independent. G8 has all its material now (DESIGN.md §11 and §12, `docs/evidence/`).

### Working with the CSlab VM
- **Network:** the VM and https://xoa.fse-cslab.nl are only reachable from eduroam / UMnet. From elsewhere: `netbird up` (first time `netbird up --management-url https://vpn.fse-cslab.nl`, log in with UM SSO; the session lasts 24 h).
- **SSH:** `ssh moiz@145.98.112.167` with a key listed in the VM's `~/.ssh/authorized_keys`. A teammate sends their **public** key (`~/.ssh/id_ed25519.pub`) and it is appended to that file.
- **The app container** belongs to the runner user: `sudo -iu gitlab-runner`, then `podman ps` / `podman logs <name>`. As your own user `podman ps` shows nothing.
- **Rebuild from scratch:** new VM in XOA with `infra/cloudinit.yaml`, then `./setup-vm.sh <runner token>`, update the redirect URI if the IP changed, run the pipeline on `main`.
- **VM rules that matter:** max 2 CPU / 2 GB RAM / 20 GB disk; hostname starts with a student number; no backups (fine for us: code in Git, data in S3); never touch the `admin` account or the Wazuh agent.

## 1. The finished tree at a glance

```
LargeScale-IT/
├── pom.xml                          [done] build + dependencies incl. test lib (grows in Lab 3 and 4)
├── README.md                        [done] how to run (env vars added later)
├── .gitignore                       [done]
├── .env.example                     [done] list of required env vars (GitLab + S3), no secrets
├── mvnw, mvnw.cmd, .mvn/            [done] Maven wrapper, pins Maven 3.10.0
├── Dockerfile                       [done] multi-stage container build
├── .dockerignore                    [done] keeps .env and build output out of the image
├── .gitlab-ci.yml                   [done] test → build image → deploy (main only) on the CSlab VM
├── compose.yml                      [done] which container runs on the VM, port 80 → 8080, settings from CI variables
├── infra/                           [done] infrastructure as code for the CSlab VM
│   ├── cloudinit.yaml               [done] the VM's starting state (user, SSH keys, Wazuh)
│   └── setup-vm.sh                  [done] Podman, runner, port 80, reboot survival; safe to run twice
├── docs/                            project documentation (in Git)
│   ├── DESIGN.md                    [done] process, entities, API, S3 layout, decision log
│   ├── ROADMAP.md                   [done] this file
│   └── evidence/                    [in progress] screenshots for the report (403, restarts, pipeline, setup)
├── course-docs/                     [local only, gitignored] course PDFs (labs, live coding, summaries) + rubric.png
└── src/
    ├── main/
    │   ├── java/lsit/
    │   │   ├── Main.java            [done]
    │   │   ├── Config.java          [done] Lab 3: security + GitLab role mapping
    │   │   ├── Roles.java           [done] Lab 3: @Roles.Customer / Restaurant / Courier
    │   │   ├── S3Config.java        [done] Lab 4: shared S3 client
    │   │   ├── Models/              [done] business entities (core)
    │   │   ├── Exceptions/          [done] NotFound / Conflict
    │   │   ├── Repositories/        [done] interfaces + in-memory + S3 versions
    │   │   └── Controllers/         [done] all 17 process steps, role + ownership checks
    │   └── resources/
    │       └── application.yaml     [done] Lab 3 login settings + Lab 4 S3 settings
    └── test/java/lsit/              [done] 38 tests (needed for the CI test stage)
```

## 2. Source code: `src/main/java/lsit/`

### Root package

| File | What it's for | Lab | Status |
|---|---|---|---|
| `Main.java` | Starts Spring Boot (`@SpringBootApplication`). Nothing else ever goes here. | 2 | done |
| `Config.java` | Security: the filter chain (login via GitLab; `/restaurants/**` and `/orders/**` need login, `/` and Swagger stay open; CSRF off as in LC2), and `gitlabUserService`, which turns owned GitLab groups into `ROLE_…` and builds the `issuer#sub` user id. Lambda style from Live Coding 2 section 5 (the old `.oauth2Login()` style doesn't compile on Spring Security 7). | 3 | done |
| `Roles.java` | Three annotations, `@Roles.Customer`, `@Roles.Restaurant`, `@Roles.Courier`, each wrapping `@PreAuthorize("hasRole('food-delivery-g13/...')")`. The GitLab group path appears only here. | 3 | done |
| `S3Config.java` | Builds **one** `S3Client` bean (endpoint, credentials, path-style, region) from `application.yaml`, shared by all three S3 repos instead of each building its own. Only active when `repositories.type=s3`. | 4 | done |

### `Models/`: the business entities (core, depends on nothing)

| File | What it's for | DDD type | Lab | Status |
|---|---|---|---|---|
| `Address.java` | Street, house number, postal code, city. Embedded in `Restaurant` and `Order`. | Value object | 2 | done |
| `Restaurant.java` | id, ownerId, name, address, open. | Entity, aggregate root | 2 | done |
| `MenuItem.java` | id, restaurantId, name, description, priceCents, available. | Entity, aggregate root | 2 | done |
| `OrderStatus.java` | Enum: `PLACED, ACCEPTED, REJECTED, CANCELLED, READY_FOR_PICKUP, PICKED_UP, DELIVERED`. | Enum | 2 | done |
| `OrderLine.java` | menuItemId, name, unitPriceCents, quantity: a snapshot copied from the menu at order time. `lineTotalCents()` = price × quantity. | Value object | 2 | done |
| `Order.java` | All order fields (DESIGN.md §5), the factory `Order.place(customerId, restaurantId, lines, deliveryAddress)` (status `PLACED`, total computed) **and the lifecycle methods**: `accept()`, `reject(reason)`, `cancel()`, `markReady()`, `claim(courierId)`, `pickUp()`, `deliver()`. Each checks the current status and throws `ConflictException` on an illegal move, so the rules live in one place. `claimable()` tells whether a courier may still claim it. No `version` field: concurrency is handled by `IOrderRepo.update(id, change)`. | Entity, aggregate root | 2 | done |
| `Views.java` | Marker interfaces for `@JsonView`: `Everyone`, plus `Customer`, `RestaurantOwner`, `Courier` (each extends `Everyone`). Fields without a view (internal ids) are never sent (DESIGN.md §7). | — | 2 | done |

### `Exceptions/`: domain errors (core)

| File | What it's for | Lab | Status |
|---|---|---|---|
| `NotFoundException.java` | "No such restaurant / menu item / order", or "not yours" (we answer 404 for both, decision in DESIGN.md §11). Extends `RuntimeException`. | 2 | done |
| `ConflictException.java` | Illegal status change, order already claimed, or a concurrent write lost the race. Extends `RuntimeException`. | 2 | done |

Input errors (missing name, quantity < 1) use Spring's `ResponseStatusException(BAD_REQUEST)` directly in the controller; no extra class is needed.

### `Repositories/`: storage (interfaces = core, implementations = infrastructure)

| File | What it's for | Lab | Status |
|---|---|---|---|
| `IRestaurantRepo.java` | `create`, `getById`, `getAll`, `getOpen` (Lab 4: so the S3 version answers `?open=true` from the open markers instead of reading every restaurant), `setOpen`. | 2–4 | done |
| `InMemoryRestaurantRepo.java` | `ConcurrentHashMap` implementation. Generates ids, starts restaurants closed. | 2 | done |
| `IMenuItemRepo.java` | `create`, `getById(restaurantId, itemId)` (null if missing or another restaurant's), `getByRestaurant(restaurantId)`, `update(item)` (price/availability only). | 2 | done |
| `InMemoryMenuItemRepo.java` | In-memory implementation of the above. New items start available. | 2 | done |
| `IOrderRepo.java` | `create`, `getById`, `getByCustomer(customerId)`, `getActiveByRestaurant(restaurantId)` (PLACED / ACCEPTED / READY_FOR_PICKUP), `getClaimable()`, and `update(UUID id, Consumer<Order> change)`: the controller passes the change (e.g. `o -> o.claim(courierId)`) and the repo applies it atomically. This one contract hides the concurrency mechanism, so the S3 version can implement it with ETag + `If-Match`. | 2 | done |
| `InMemoryOrderRepo.java` | In-memory implementation. `update` is `orders.computeIfPresent(id, (k, o) -> { change.accept(o); return o; })`, which runs the change while holding that one order, so two simultaneous claims are handled one after the other. | 2 | done |
| `S3Store.java` | Small shared helper for the S3 repos: read JSON + ETag, write JSON (optionally with `If-Match` / `If-None-Match`), list keys under a prefix, put/delete empty marker objects, hash user ids. Avoids writing the same S3 code three times. Creates the bucket at startup if missing. Uses Jackson 3 (`tools.jackson`, the version Spring Boot 4 ships) with dates as ISO text. A rejected conditional write (412, or 409 on some S3 services) returns `false`; every other S3 error is thrown on. | 4 | done |
| `S3RestaurantRepo.java` | `restaurants/<rid>` + `index/open-restaurants/<rid>` markers (added before opening, removed after closing). `getOpen` re-checks every restaurant behind a marker. | 4 | done |
| `S3MenuItemRepo.java` | `menu-items/<rid>/<itemId>`. The restaurant id in the key makes another restaurant's item simply not found. | 4 | done |
| `S3OrderRepo.java` | `orders/<oid>` + `index/customer-orders/…`, `index/restaurant-active/…`, `index/claimable/…` markers; marker order from DESIGN.md §9. `update(id, change)` = read with ETag → apply change → write with `If-Match`; on a rejected write, re-read and retry (5 tries, then 409). Readers re-check status and owner and skip stale markers. The hardest file in the project. | 4 | done |

Every in-memory repo gets `@ConditionalOnProperty(name="repositories.type", havingValue="inmemory", matchIfMissing=true)` and every S3 repo `havingValue="s3"`. Since Lab 4 `application.yaml` sets the type to `s3` unless `REPOSITORIES_TYPE` says otherwise, so `matchIfMissing` only matters when the yaml is not loaded at all.

### `Controllers/`: the REST endpoints (outer layer)

| File | What it's for | Lab | Status |
|---|---|---|---|
| `HomeController.java` | `GET /` hello. The temporary Lab 3 debug endpoint `GET /user` (it showed everything GitLab sends about a user) was used to check the roles and id, then removed. | 2/3 | done |
| `RestaurantController.java` | Steps 1–6: register restaurant, open/close, add menu item, change price/availability, browse open restaurants, view menu (available items only). Input validation → 400; every method has `@JsonView(Views.Everyone.class)`. | 2 | done |
| `OrderController.java` | Steps 7–17: place, track, cancel, see incoming (`GET /restaurants/{id}/orders` lives here because it needs the order repo), accept, reject, ready, claimable, claim, pick up, deliver. Each step = one method that calls `orders.update(id, o -> o.<lifecycleMethod>())`, with the role's view (`Customer` / `RestaurantOwner` / `Courier`). Placing an order copies name and price from the menu. Each endpoint carries its role annotation; the ownership helpers `ownOrder` / `restaurantOrder` / `courierOrder` compare with `CurrentUser.id()` (404 if not yours). | 2–3 | done |
| `ApiExceptionHandler.java` | `@RestControllerAdvice`: turns `NotFoundException` → 404, `ConflictException` → 409 and `ResponseStatusException` → its status, all with a small JSON body `{ "error": "…" }`, in one place instead of try/catch in every method. | 2 | done |
| `CurrentUser.java` | Interface with one method, `id()`: the logged-in user's `issuer#sub`. Controllers use it to set and check `ownerId` / `customerId` / `courierId`; tests pass a lambda such as `() -> "user-1"`. | 3 | done |
| `GitLabCurrentUser.java` | The real `CurrentUser` (`@Component`): reads the `id` attribute that `Config.gitlabUserService` put on the logged-in user, via `SecurityContextHolder`. | 3 | done |

## 3. Configuration and build

| File | What it's for | Lab | Status |
|---|---|---|---|
| `pom.xml` | `<java.version>25</java.version>` (not `maven.compiler.source/target`: the Spring Boot parent's default `release=17` would override them), Spring Boot 4.1.2, webmvc, springdoc. **Lab 2 (done):** `spring-boot-starter-test` (test scope). **Lab 3 (done):** `spring-boot-starter-security`, `spring-boot-starter-oauth2-client`. **Lab 4 (done):** `software.amazon.awssdk:s3` `2.57.8` (pinned, not managed by Spring Boot). | 2–4 | done |
| `src/main/resources/application.yaml` | **Lab 3 (done):** loads `.env` (`spring.config.import: optional:file:.env[.properties]`); GitLab OIDC registration (`${GITLAB_CLIENT_ID}`, `${GITLAB_CLIENT_SECRET}`, `scope: openid+profile+email` as in LC2, issuer `https://gitlab.maastrichtuniversity.nl`, `user-name-attribute: sub`). **Lab 4 (done):** `repositories.type: ${REPOSITORIES_TYPE:s3}` and the S3 settings (`${S3_ENDPOINT}`, `${S3_REGION:us-east-1}`, `${S3_BUCKET}`, `${S3_ACCESS_KEY}`, `${S3_SECRET_KEY}`, `${S3_PREFIX:food/}`). Never contains real secrets. | 3–4 | done |
| `.env.example` | Names of every env var the app needs, with empty values, so a teammate knows what to set. The real `.env` (gitignored) holds the GitLab Application id and secret from group `food-delivery-g13` → Settings → Applications; share them privately. Lab 4 added the S3 names, with safe defaults for type, region and prefix. | 3–4 | done |
| `mvnw`, `mvnw.cmd`, `.mvn/wrapper/` | Maven wrapper (`mvn wrapper:wrapper`): builds with the same Maven version everywhere, including CI. Rubric: "reproducible codebase". Pins Maven 3.10.0 (`distributionType=only-script`, so no wrapper jar in Git). | 5 | done |
| `README.md` | How to run locally, which env vars, link to DESIGN/ROADMAP. Update after Lab 3 and 4. | all | done (base) |

## 4. Tests: `src/test/java/lsit/`

Needed because the CI pipeline must *build, test and deploy* (rubric).

| File | What it tests | Lab | Status |
|---|---|---|---|
| `Models/OrderTest.java` | `place(...)` computes the total and sets `PLACED`; the happy path ends `DELIVERED`; cancel after accept, a second claim, and pick-up without courier throw `ConflictException`. Plain JUnit, no Spring: fast. | 2 | done (5 tests) |
| `Repositories/InMemoryOrderRepoTest.java` | Unknown id returns null; a claimed order leaves the claimable list; a second claim fails; **20 couriers claiming at the same moment on virtual threads: exactly one wins** (proves `update` is atomic). | 2 | done (4 tests) |
| `Controllers/RestaurantControllerTest.java` | Calls the controller directly with in-memory repos (no Spring): new restaurant gets an id and starts closed; open restaurant appears in the open list; unknown id → `NotFoundException`; missing name → 400; sold-out item disappears from the menu; **the registering user becomes owner** (even if the body says otherwise); **another user can't open my restaurant**. | 2–3 | done (7 tests) |
| `Controllers/OrderControllerTest.java` | Same style: full process PLACED → DELIVERED; price comes from the menu, not the client; closed restaurant → `ConflictException`; quantity 0 → 400; no cancel after accept; no pick-up before ready; a claimed order leaves the claimable list; **another restaurant can't accept, another customer can't see, another courier can't pick up** my order (404, via `asUser(...)`). Not covered: the 403 role check, which only runs inside Spring (would need `@SpringBootTest` + `@WithMockUser`); proven manually with a second account instead. | 2–3 | done (10 tests) |
| `Repositories/S3OrderRepoTest.java` | The same checks as `InMemoryOrderRepoTest`, against `S3OrderRepo` on `FakeS3Client` (an in-memory S3 that answers 412 when `If-Match` / `If-None-Match` fail, like real S3). Plus: JSON round trip, markers added and removed at the right steps, customer id hashed in keys, stale marker skipped, a second app copy sees the same orders, **20 couriers on 20 app copies: exactly one wins**. Without the `If-Match` check this test fails with 9 winners. | 4 | done (10 tests) |
| `MainTest.java` | `@SpringBootTest` starts the whole app twice, once per `repositories.type`, and checks each repo interface gets exactly the right implementation (catches two repos for one interface, or none). Uses a fake GitLab registration (no network, no secret) and, for S3, `@TestBean` swaps in `FakeS3Client`. | 2–4 | done (2 tests) |

Run all tests with `mvn clean test`. Use `clean`: VS Code compiles into the same `target/` folder, and a stale class file from it can cause a fake "Unresolved compilation problem".

## 5. Deployment and automation (Lab 5)

Built on 2026-12-03, following Live Coding 4. A virtual machine on **FSE CSlab** (`i6375558-food`, Debian 13, 2 CPU / 2 GB / 20 GB) runs a **GitLab Runner** (shell executor) and **Podman**. On every push the runner tests the code and builds the image on the VM; on `main` it also replaces the running container. How and why: DESIGN.md §12.

| File / item | What it's for | Status |
|---|---|---|
| `mvnw`, `mvnw.cmd`, `.mvn/wrapper/` | See §3. The pipeline builds with `./mvnw`, so no Maven install is needed on the runner. | done |
| `Dockerfile` | Multi-stage: stage 1 builds the jar with Maven, stage 2 copies only the jar onto a slim Java 25 runtime. Config comes from env vars (`GITLAB_*`, `S3_*`), so the same image runs on a laptop and on the VM. No volume needed: all data is in S3. Full image names (`docker.io/library/eclipse-temurin:25-jdk` / `25-jre`) so Podman needs no registry guess; `pom.xml` copied before `src` so the dependency download stays cached; runs as non-root user `app`; tests skipped in the image build because the CI test stage runs them. | done |
| `.dockerignore` | Keeps `target/`, `docs/`, `course-docs/`, `.git/` and **`.env`** out of the image build. | done |
| `.gitlab-ci.yml` | Three stages. `test`: `./mvnw -B verify` inside a throwaway `eclipse-temurin:25-jdk` container (the VM has no Java; `~/.m2` is mounted so libraries are downloaded once). `build`: `podman build --tag food-delivery:latest .` (the image stays on the VM: the university registry is not reachable from the lab network). `deploy`, **only on `main`**: `podman compose down` / `up -d`, print the logs, then `curl --fail http://localhost/` so a dead app turns the job red. | done |
| `compose.yml` | One service `app`: image `localhost/food-delivery:latest`, ports `80:8080`, the six settings as `${...}` filled from the CI/CD variables at deploy time, `restart: always`. | done |
| FSE CSlab VM | Not a file: `i6375558-food`, 145.98.112.167, created in XOA from `infra/cloudinit.yaml`, set up with `infra/setup-vm.sh`. No backups by the infra team, which is fine: code in Git, data in S3. | done |
| GitLab Application redirect URI | Not a file: `http://145.98.112.167/login/oauth2/code/gitlab` (no port, the VM serves on 80) next to the two localhost ones, in group `food-delivery-g13` → Settings → Applications (`food-delivery`). | done |
| CI/CD variables | Not a file: `GITLAB_CLIENT_ID` (masked), `GITLAB_CLIENT_SECRET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` (masked and hidden), `S3_ENDPOINT`, `S3_BUCKET` (visible). All **protected**, so only `main` receives them. | done |
| `infra/cloudinit.yaml` | The VM's starting state as given to XOA: user with passwordless sudo, SSH public keys, no password login, the lab's Wazuh agent. Placeholders instead of real keys. | done |
| `infra/setup-vm.sh` | Everything installed by hand on the VM, as one script: `podman`, `podman-compose`, `git`, the runner binary and user, removing the lab's `.bash_logout`, runner service and registration (token as argument, never in Git), `loginctl enable-linger`, port 80 in `/etc/sysctl.d/`, `podman-restart.service`. Every step checks first, so a second run changes nothing. | done |

## 6. Report material

| File | What it's for | Status |
|---|---|---|
| `docs/DESIGN.md` §11 | Decision log: add a row whenever you make a choice. This is the raw material for the 45-point report. | ongoing |
| `docs/evidence/` | Screenshots as you go. So far: `lab3-403.png` (missing role → 403), `lab4-restart-before.png` / `lab4-restart-after.png` (order survives a restart), `lab4-two-copies-claimable.png`, `lab4-claim-200.png`, `lab4-claim-409.png` (copy on 8080 claims, copy on 8081 sees it and gets 409). Lab 5: `pipeline-green.png` (the pipeline growing from 1 to 3 stages; the same commit with 2 stages on a branch and 3 on `main`), `setup-idempotent.png` (second run of `setup-vm.sh`: nothing installed). Still useful: a reboot screenshot (`uptime` + `podman ps`) and Swagger with login on the VM. | in progress |
| Report (5–10 pages) | Sections from the rubric: Business Process · Flow & API Mapping · Identity Management · Persistence · Automation & IaC. Focus on *why* and trade-offs, not description. | to do end |

## 7. Build order

Each milestone ends with something you can try in Swagger UI.

- [x] **Lab 1:** design: DESIGN.md
- [x] **Lab 2a, restaurants:** `InMemoryRestaurantRepo` → `RestaurantController` (steps 1, 2, 5) + tests
- [x] **Lab 2b, menu:** `MenuItem` → `IMenuItemRepo` → `InMemoryMenuItemRepo` → menu endpoints (steps 3, 4, 6) + test
- [x] **Lab 2c, errors and views:** `Exceptions/` + `ApiExceptionHandler`; `Views.java` + `@JsonView` on the restaurant endpoints
- [x] **Lab 2d-1, order models:** `OrderStatus`, `OrderLine`, `Order` (+ `place` and lifecycle)
- [x] **Lab 2d-2, order storage:** `IOrderRepo` (with `update(id, change)`) → `InMemoryOrderRepo` → `OrderTest`, `InMemoryOrderRepoTest`
- [x] **Lab 2d-3, order endpoints:** `OrderController` (customer steps 7–9, restaurant steps 10–13, courier steps 14–17) + `OrderControllerTest`. **Lab 2 complete: 21 tests, merged to `main` (PR #2).**
- [x] **Lab 3a, GitLab:** top-level group `food-delivery-g13`, subgroups `customer` / `restaurant` / `courier`, Application registered, `.env` + `.env.example`
- [x] **Lab 3b, login:** `pom.xml` + `application.yaml` → `Config.java` (login + group → role mapping) → a temporary `/user` page showed the three roles and the `issuer#sub` id (removed afterwards)
- [x] **Lab 3c, roles:** URL rules + `Roles.java` annotations on every process step
- [x] **Lab 3d, ownership:** `CurrentUser` / `GitLabCurrentUser` replace `DEV_USER`; owner checks; 26 tests
- [x] **Lab 3e, cleanup:** `/user` debug endpoint removed
- [x] **Lab 3f, proof:** 403 with an account missing a role (`docs/evidence/lab3-403.png`). The code is already on `main`. (G1)
- [x] **Lab 4a, setup:** `pom.xml` + `application.yaml` + `.env.example` → `S3Config` + `S3Store` → `@ConditionalOnProperty` on the in-memory repos
- [x] **Lab 4b, restaurants and menu:** `S3RestaurantRepo` (+ `getOpen`), `S3MenuItemRepo`
- [x] **Lab 4c, orders:** `S3OrderRepo` + `FakeS3Client` + `S3OrderRepoTest`
- [x] **Lab 4d, primary:** `repositories.type` defaults to `s3`; `MainTest`; 38 tests
- [x] **Lab 4 merged:** `feature/s3` fast-forwarded into `main` and pushed to GitLab
- [x] **Lab 4e, proof:** conditional writes verified on MinIO play; restart test + two-copies test passed (screenshots in `docs/evidence/`) (G2)
- [x] **Lab 5a, image:** Maven wrapper → `Dockerfile` + `.dockerignore` → built and run locally with Docker, login + Swagger work (G3)
- [x] **Lab 5b, VM:** CSlab VM via VPN → Podman → GitLab Runner (shell executor) → port 80, linger → redirect URI for login (G4)
- [x] **Lab 5c, pipeline:** `.gitlab-ci.yml` grown one push at a time: hello → test + build → deploy → deploy only on `main`; CI/CD variables protected (G5)
- [x] **Lab 5d, reboot and IaC:** `podman-restart.service`, reboot test; `infra/cloudinit.yaml` + `infra/setup-vm.sh`, second run changes nothing (G6)
- [ ] **Polish:** own 400 body for malformed JSON; session decision for several copies (G7)
- [ ] **End:** report (G8), final README, everyone can explain every file (G9)

## 8. Git workflow

- One branch per piece of work (`feature/orders`, `feature/s3`, …), started from an up-to-date `main`.
- Merge into `main` through a pull request that the other person looks at first.
- Commit messages use Conventional Commits: `feat:` new functionality, `fix:` bug fix, `test:` tests, `refactor:` restructuring without behaviour change, `docs:` documentation, `chore:`/`build:` build setup.
- GitLab (`origin`, project `largescaleit-2026/projects/group-13-cs`) is the working and graded remote: feature branches are pushed there. `github` is only a mirror, updated with `git push github main`.
- From Lab 5 on, every push to GitLab also runs the pipeline, so a red pipeline on `main` should be fixed first.
