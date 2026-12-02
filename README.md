# Food Delivery: LSIT Group Project

Group project for *Large Scale IT and Cloud Computing* (BCS3239), Maastricht University 2026–27.

## Design
- Process, roles, flowchart, entities, API, S3 layout, decision log: [docs/DESIGN.md](docs/DESIGN.md)
- Every file of the project, its purpose and status: [docs/ROADMAP.md](docs/ROADMAP.md)
- What is left to finish (goals G1–G9): [docs/ROADMAP.md §0](docs/ROADMAP.md#0-what-is-left-to-finish-the-project)
- Deployment plan (Lab 5, CSlab VM): [docs/DESIGN.md §12](docs/DESIGN.md#12-deployment-lab-5-to-be-completed)

## Requirements
- Java 25
- Maven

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
mvn spring-boot:run
```
1. Log in: open http://localhost:8080/oauth2/authorization/gitlab (redirects to GitLab and the university login, then back to the app).
2. Use the API in Swagger UI: http://localhost:8080/swagger-ui/index.html (it reuses your login).

Data lives in S3 (`REPOSITORIES_TYPE=s3`, the default), so it survives a restart and several copies of the app can share one bucket. With `REPOSITORIES_TYPE=inmemory` it is lost when the app stops.

## Test
```bash
mvn clean test
```
The tests need no GitLab secret, no S3 bucket and no network: they use a fake GitLab login and a fake S3 (`FakeS3Client`).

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
```

## Rules
- Secrets (client ID/secret, DB passwords) go in environment variables only, never in Git.
- Use `issuer#sub` as the user ID, never the email.
