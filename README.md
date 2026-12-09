# Food Delivery: LSIT Group Project

A food delivery REST API: **customers** order from **restaurants**, **couriers** deliver. You log in with the university GitLab, and your GitLab groups decide your role. Group project for *Large Scale IT and Cloud Computing* (BCS3239), Maastricht University 2026–27.

Live version: **http://145.98.112.167/swagger-ui/index.html** (on eduroam / UMnet, or with the CSlab VPN).

## The process

Who does what, one lane per role:

![Process: who does what, one lane per role](docs/diagrams/process.png)

The states of an order (any other move is refused):

![Order states](docs/diagrams/lifecycle.png)

## Run it on your computer

1. **Java 25:** `java -version` must say 25 (get it from https://adoptium.net). Maven is not needed; `./mvnw` brings it.
2. **Get the code:**
   ```bash
   git clone https://gitlab.maastrichtuniversity.nl/largescaleit-2026/projects/group-13-cs.git
   cd group-13-cs
   ```
3. **Get a role:** ask a team member to make you **Owner** of `food-delivery-g13/customer`, `/restaurant` and/or `/courier`. For the whole process you need all three.
4. **Settings:**
   ```bash
   cp .env.example .env
   ```
   Fill in the values in `.env` (ask a team member). No S3 access? Set `REPOSITORIES_TYPE=inmemory`; data is then lost when the app stops.
5. **Start:**
   ```bash
   ./mvnw spring-boot:run
   ```
   Ready when the log says `Started Main`.
6. **Log in:** open http://localhost:8080/oauth2/authorization/gitlab (shows `Hello World` when done).
7. **Use the API:** open http://localhost:8080/swagger-ui/index.html, pick an endpoint, **Try it out**, **Execute**.

## Try the process in Swagger

Copy each `id` from an answer into the next steps. Prices are in cents.

1. `POST /restaurants` with `{ "name": "Pizza Roma" }` → restaurant id
2. `POST /restaurants/{id}/open`
3. `POST /restaurants/{id}/menu` with `{ "name": "Margherita", "priceCents": 950 }` → menu item id
4. `POST /orders` with
   ```json
   { "restaurantId": "RESTAURANT-ID",
     "deliveryAddress": { "street": "Home St", "houseNumber": "2", "postalCode": "6211BB", "city": "Maastricht" },
     "lines": [ { "menuItemId": "MENU-ITEM-ID", "quantity": 2 } ] }
   ```
   → order id
5. `POST /orders/{id}/accept`
6. `POST /orders/{id}/claim`
7. `POST /orders/{id}/ready`
8. `POST /orders/{id}/pickup`
9. `POST /orders/{id}/deliver`
10. `GET /orders/mine`: status `DELIVERED`

## Tests
```bash
./mvnw clean test
```
No settings or network needed.

## Container
```bash
docker build -t food-delivery .
docker run --rm -p 8080:8080 --env-file .env food-delivery
```

## Deployment
Every push to GitLab runs the pipeline (`.gitlab-ci.yml`) on our runner on the CSlab VM:
1. **test:** runs all tests
2. **build:** builds the container image
3. **deploy** (only on `main`): starts the new version with `compose.yml`

Secrets are GitLab CI/CD variables, never in the repo. To set up a new VM, use `infra/cloudinit.yaml` and `infra/setup-vm.sh`; details in [docs/DESIGN.md §12](docs/DESIGN.md#12-deployment-lab-5).

## Project structure
```
src/main/java/lsit/
├── Controllers/    // REST endpoints, one per process step
├── Models/         // business entities and the order rules
├── Repositories/   // storage: in memory or S3
├── Exceptions/     // 404 and 409 errors
├── Config.java     // GitLab login and roles
└── Roles.java      // @Roles.Customer / Restaurant / Courier
src/test/java/lsit/ // tests
Dockerfile          // container image
compose.yml         // what runs on the VM
.gitlab-ci.yml      // pipeline
infra/              // VM setup as code
docs/               // design, roadmap, evidence
```

More detail: [docs/DESIGN.md](docs/DESIGN.md) (design and decisions), [docs/ROADMAP.md](docs/ROADMAP.md) (every file and status).
