# Food Delivery: LSIT Group Project

Group project for *Large Scale IT and Cloud Computing* (BCS3239), Maastricht University 2026–27.

## Design
- Process, roles, flowchart, entities, API, S3 layout, decision log: [docs/DESIGN.md](docs/DESIGN.md)
- Every file of the project, its purpose and status: [docs/ROADMAP.md](docs/ROADMAP.md)
- What is left to finish (goals G1–G9): [docs/ROADMAP.md §0](docs/ROADMAP.md#0-what-is-left-to-finish-the-project)
- How the app is deployed and why: [docs/DESIGN.md §12](docs/DESIGN.md#12-deployment-lab-5)

## Requirements
- Java 25 (Maven comes with the project: `./mvnw` downloads the pinned Maven 3.10.0)
- Docker or Podman, only to build the container image locally

## Setup (once)
Login goes through GitLab, so the app needs the GitLab Application's id and secret:
```bash
cp .env.example .env
```
Fill in `GITLAB_CLIENT_ID` and `GITLAB_CLIENT_SECRET` (GitLab group `food-delivery-g13` → Settings → Applications, or ask a teammate privately). `.env` is gitignored: never commit it.

Data is stored in S3 object storage, so `.env` also needs the S3 settings: `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY` and `S3_SECRET_KEY` (ask a teammate privately). `S3_REGION` and `S3_PREFIX` have defaults. The bucket is created on the first start if it does not exist. For a quick try without a bucket, set `REPOSITORIES_TYPE=inmemory`.

Roles come from GitLab: you get a role by being an **Owner** of the subgroup `food-delivery-g13/customer`, `/restaurant` or `/courier`.

## Run
```bash
./mvnw spring-boot:run
```
1. Log in: open http://localhost:8080/oauth2/authorization/gitlab (redirects to GitLab and the university login, then back to the app).
2. Use the API in Swagger UI: http://localhost:8080/swagger-ui/index.html (it reuses your login).

Data lives in S3 (`REPOSITORIES_TYPE=s3`, the default), so it survives a restart and several copies of the app can share one bucket. With `REPOSITORIES_TYPE=inmemory` it is lost when the app stops.

## Test
```bash
./mvnw clean test
```
The tests need no GitLab secret, no S3 bucket and no network: they use a fake GitLab login and a fake S3 (`FakeS3Client`).

## Run as a container
```bash
docker build -t food-delivery .
docker run --rm -p 8080:8080 --env-file .env food-delivery
```
(Podman: the same commands with `podman`.) The image holds no secrets; the settings come from `--env-file`.

## Deployment
The app runs on our FSE CSlab VM: **http://145.98.112.167/** (Swagger: `/swagger-ui/index.html`). It is only reachable from eduroam / UMnet or through the CSlab VPN (`netbird up`).

Every push to GitLab starts the pipeline in `.gitlab-ci.yml` on our own runner on that VM:
1. **test**: `./mvnw verify` in a throwaway JDK container
2. **build**: `podman build` → image `food-delivery:latest` on the VM
3. **deploy** (only on `main`): `podman compose down` / `up -d` with `compose.yml`, then a check that the app answers

The settings come from the project's CI/CD variables (Settings → CI/CD → Variables): `GITLAB_CLIENT_ID`, `GITLAB_CLIENT_SECRET`, `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`. They are protected, so only `main` gets them.

### Set up a new VM
1. In https://xoa.fse-cslab.nl: New VM, template `template-debian13-student-vm-202608`, name `<student number>-food`, Custom config with the content of `infra/cloudinit.yaml` (fill in the username and the team's public SSH keys), untick Fast clone.
2. In GitLab: Settings → CI/CD → Runners → New project runner, tick *Run untagged jobs*, keep the token page open.
3. On the VM: copy `infra/setup-vm.sh` over and run `./setup-vm.sh <runner token>`. Running it again later is safe; it skips what is done.
4. Add `http://<vm ip>/login/oauth2/code/gitlab` as a redirect URI (group `food-delivery-g13` → Settings → Applications).
5. Run the pipeline on `main`.

To look at the running container on the VM: `sudo -iu gitlab-runner`, then `podman ps` or `podman logs <name>`.

## Structure
```
src/main/java/lsit/
├── Main.java          // Spring Boot entry point
├── Config.java        // security: GitLab login, GitLab groups → roles
├── S3Config.java      // the shared S3 client (only when REPOSITORIES_TYPE=s3)
├── Roles.java         // @Roles.Customer / Restaurant / Courier
├── Controllers/       // REST endpoints, one per process step, + central error handling and CurrentUser
├── Models/            // business entities and the order lifecycle rules
├── Exceptions/        // NotFoundException (404), ConflictException (409)
└── Repositories/      // repository interfaces + in-memory and S3 implementations
src/test/java/lsit/    // tests, mirroring the folders above
Dockerfile             // multi-stage image: JDK + Maven to build, JRE + jar to run
compose.yml            // what runs on the VM: one container, port 80 → 8080
.gitlab-ci.yml         // pipeline: test → build → deploy (main only)
infra/                 // the VM as code: cloudinit.yaml (starting state), setup-vm.sh (everything installed afterwards)
```

## Rules
- Secrets (client ID/secret, DB passwords) go in environment variables only, never in Git.
- Use `issuer#sub` as the user ID, never the email.
