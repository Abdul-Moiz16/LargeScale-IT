# Food Delivery: LSIT Group Project

A small food delivery backend: **customers** order from **restaurants**, and **couriers** deliver the orders. It is a REST API (no web shop front end) that you use through Swagger UI in the browser. Login goes through the university GitLab, and your GitLab group memberships decide which role you have.

Group project for *Large Scale IT and Cloud Computing* (BCS3239), Maastricht University 2026–27.

- Java 25, Spring Boot 4, Maven (comes with the project)
- Login: GitLab OpenID Connect, roles from GitLab groups
- Data: S3 object storage (or in memory for a quick try)
- Deployed automatically by a GitLab pipeline to a VM on FSE CSlab

**Just want to see it?** The live version runs at **http://145.98.112.167/swagger-ui/index.html**. It is only reachable from eduroam / UMnet or through the CSlab VPN ([Deployment](#deployment)), and you need a role ([step 3](#3-get-a-role)).

---

## Run it on your own computer

### 1. Install Java 25
Check what you have:
```bash
java -version
```
It must say version **25**. If not, install it:
- **Any system:** the Temurin 25 JDK from https://adoptium.net
- **Arch Linux:** `sudo pacman -S jdk25-openjdk`
- **macOS (Homebrew):** `brew install openjdk@25`

You do **not** need to install Maven: the project's `./mvnw` downloads the right version (3.10.0) by itself the first time.

### 2. Get the code
```bash
git clone https://gitlab.maastrichtuniversity.nl/largescaleit-2026/projects/group-13-cs.git
cd group-13-cs
```
If git asks for a password, use a GitLab **personal access token** (GitLab → avatar → Preferences → Access tokens, scopes `read_repository` and `write_repository`).

### 3. Get a role
Every API call needs a role, and roles come from GitLab. Ask a team member to add you as **Owner** of the subgroups you need:

| Role | GitLab subgroup | Can do |
|---|---|---|
| Customer | `food-delivery-g13/customer` | browse restaurants and menus, place, track and cancel orders |
| Restaurant | `food-delivery-g13/restaurant` | register a restaurant, open/close it, manage the menu, accept/reject orders, mark them ready |
| Courier | `food-delivery-g13/courier` | see claimable orders, claim, pick up, deliver |

You must be Owner of the **subgroup itself**. Being Owner of `food-delivery-g13` only (inherited) gives no role. To try the whole process alone, become Owner of all three.

---

## Deployment

The live version runs on our VM on FSE CSlab: **http://145.98.112.167/**. The lab network is closed, so you need eduroam / UMnet or the **CSlab VPN**: install NetBird, run `netbird up --management-url https://vpn.fse-cslab.nl`, and log in with your UM account (the session lasts a day; next time `netbird up` is enough).

Nobody deploys by hand. Every push to GitLab starts the pipeline in `.gitlab-ci.yml` on our own GitLab Runner on that VM:
1. **test**: `./mvnw verify` in a throwaway Java container
2. **build**: `podman build` → image `food-delivery:latest` on the VM
3. **deploy**, only on `main`: `podman compose down` / `up -d` with `compose.yml`, then a check that the app answers

Results are in GitLab → Build → Pipelines (green = every step passed). The settings come from the project's CI/CD variables (Settings → CI/CD → Variables): `GITLAB_CLIENT_ID`, `GITLAB_CLIENT_SECRET`, `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`. They are masked and protected, so only `main` receives them.


### 4. Settings (`.env`)
The app needs a few settings that are secret and therefore not in Git. Copy the template:
```bash
cp .env.example .env
```
Open `.env` and fill in the values.

| Setting | What it is |
|---|---|
| `GITLAB_CLIENT_ID`, `GITLAB_CLIENT_SECRET` | the app's registration at GitLab (group `food-delivery-g13` → Settings → Applications) |
| `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` | where the data is stored |
| `REPOSITORIES_TYPE` | `s3` (default) or `inmemory` |

**No S3 access?** Set `REPOSITORIES_TYPE=inmemory` and leave the `S3_` lines empty. Everything works, but the data is gone when the app stops. You still need the two `GITLAB_` values for login.

Write the lines as `KEY=value`, without spaces around `=` and without quotes.

### 5. Start the app
```bash
./mvnw spring-boot:run
```
(Windows: `mvnw.cmd spring-boot:run`.) The first start downloads Maven and all libraries, which takes a few minutes. It is ready when the log shows `Started Main in ... seconds`. Leave this terminal open; `Ctrl+C` stops the app.

### 6. Log in and use the API
1. Open **http://localhost:8080/oauth2/authorization/gitlab**. You are sent to GitLab and the university login, then back to the app, which shows `Hello World`. That means you are logged in.
2. Open **http://localhost:8080/swagger-ui/index.html**. Swagger lists every endpoint and reuses your login. For each call: click it → **Try it out** → fill in the fields → **Execute**. The answer appears below.

---

## Try the whole process in Swagger

You need all three roles for this (or three accounts). Prices are in **cents** (`950` = 9.50). Every `{id}` below is a value copied from an earlier answer.

**As a restaurant**
1. `POST /restaurants` with
   ```json
   { "name": "Pizza Roma", "address": { "street": "Markt", "houseNumber": "1", "postalCode": "6211CK", "city": "Maastricht" } }
   ```
   Copy the `id` from the answer: this is the **restaurant id**.
2. `POST /restaurants/{id}/open`: a new restaurant starts closed.
3. `POST /restaurants/{id}/menu` with
   ```json
   { "name": "Margherita", "description": "tomato, mozzarella", "priceCents": 950 }
   ```
   Copy the `id`: this is the **menu item id**.

**As a customer**

4. `GET /restaurants` with `open = true`: your restaurant is listed.
5. `GET /restaurants/{id}/menu`: the Margherita is listed.
6. `POST /orders` with (use your two ids)
   ```json
   {
     "restaurantId": "RESTAURANT-ID",
     "deliveryAddress": { "street": "Home St", "houseNumber": "2", "postalCode": "6211BB", "city": "Maastricht" },
     "lines": [ { "menuItemId": "MENU-ITEM-ID", "quantity": 2 } ]
   }
   ```
   Copy the `id`: this is the **order id**. Status `PLACED`, total `1900`. The price always comes from the menu, never from the request.

**As a restaurant**

7. `GET /restaurants/{id}/orders`: the new order is listed.
8. `POST /orders/{id}/accept` → status `ACCEPTED`.

**As a courier**

9. `GET /orders/claimable`: the order is listed.
10. `POST /orders/{id}/claim`: the order is yours.

**As a restaurant**

11. `POST /orders/{id}/ready` → status `READY_FOR_PICKUP`.

**As a courier**

12. `POST /orders/{id}/pickup` → `PICKED_UP`, then `POST /orders/{id}/deliver` → `DELIVERED`.

**As a customer**

13. `GET /orders/mine`: your order, with status `DELIVERED`.

Things that are refused on purpose: ordering from a closed restaurant (409), cancelling after the restaurant accepted (409), a second courier claiming the same order (409), another user's restaurant or order (404), a step your roles do not allow (403). Wrong input gives 400 (missing name, quantity 0, broken JSON). These errors all come with the body `{ "error": "..." }`.

---

## Run the tests
```bash
./mvnw clean test
```
No settings, network or S3 needed: the tests use a fake GitLab login and a fake S3. It should end with `BUILD SUCCESS` (38 tests).

## Run it as a container (optional)
With Docker or Podman installed:
```bash
docker build -t food-delivery .
docker run --rm -p 8080:8080 --env-file .env food-delivery
```
Then use it exactly as in steps 6 and later. The image contains no secrets; they come from `--env-file`. (Podman: same commands with `podman`.)

---

## Deployment

The live version runs on our VM on FSE CSlab: **http://145.98.112.167/**. The lab network is closed, so you need eduroam / UMnet or the **CSlab VPN**: install NetBird, run `netbird up --management-url https://vpn.fse-cslab.nl`, and log in with your UM account (the session lasts a day; next time `netbird up` is enough).

Nobody deploys by hand. Every push to GitLab starts the pipeline in `.gitlab-ci.yml` on our own GitLab Runner on that VM:
1. **test**: `./mvnw verify` in a throwaway Java container
2. **build**: `podman build` → image `food-delivery:latest` on the VM
3. **deploy**, only on `main`: `podman compose down` / `up -d` with `compose.yml`, then a check that the app answers

Results are in GitLab → Build → Pipelines (green = every step passed). The settings come from the project's CI/CD variables (Settings → CI/CD → Variables): `GITLAB_CLIENT_ID`, `GITLAB_CLIENT_SECRET`, `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`. They are masked and protected, so only `main` receives them.

### Set up a new VM
1. In https://xoa.fse-cslab.nl: New VM, template `template-debian13-student-vm-202608`, name `<student number>-food`, **Custom config** with the content of `infra/cloudinit.yaml` (fill in the username and the team's public SSH keys), untick **Fast clone**.
2. In GitLab: Settings → CI/CD → Runners → New project runner, tick **Run untagged jobs**, keep the token page open.
3. On the VM: copy `infra/setup-vm.sh` over and run `./setup-vm.sh <runner token>`. Running it again later is safe; it skips what is already done.
4. Add `http://<vm ip>/login/oauth2/code/gitlab` as a redirect URI (group `food-delivery-g13` → Settings → Applications).
5. Run the pipeline on `main`.

To look at the running container on the VM: `ssh <user>@<vm ip>`, then `sudo -iu gitlab-runner`, then `podman ps` or `podman logs <name>`.

---

## How the project is organised
```
src/main/java/lsit/
├── Main.java          // starts the app
├── Config.java        // security: GitLab login, GitLab groups → roles
├── Roles.java         // @Roles.Customer / Restaurant / Courier
├── S3Config.java      // the shared S3 client (only when REPOSITORIES_TYPE=s3)
├── Controllers/       // REST endpoints, one per process step, + central error handling
├── Models/            // business entities and the order lifecycle rules
├── Exceptions/        // NotFoundException (404), ConflictException (409)
└── Repositories/      // storage: interfaces + in-memory and S3 implementations
src/test/java/lsit/    // tests, same folders as above
Dockerfile             // container image: JDK + Maven to build, JRE + jar to run
compose.yml            // what runs on the VM: one container, port 80 → 8080
.gitlab-ci.yml         // pipeline: test → build → deploy (main only)
infra/                 // the VM as code: cloudinit.yaml (starting state), setup-vm.sh (everything installed afterwards)
docs/                  // design, roadmap, evidence screenshots
```

**More detail:**
- Process, roles, entities, API, S3 layout and every design decision with its reason: [docs/DESIGN.md](docs/DESIGN.md)
- How the app is deployed and why: [docs/DESIGN.md §12](docs/DESIGN.md#12-deployment-lab-5)
- Every file, its purpose and status, and what is left: [docs/ROADMAP.md](docs/ROADMAP.md)

