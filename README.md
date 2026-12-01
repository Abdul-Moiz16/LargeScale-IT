# Food Delivery: LSIT Group Project

Group project for *Large Scale IT and Cloud Computing* (BCS3239), Maastricht University 2026–27.

## Design
- Process, roles, flowchart, entities, API, S3 layout, decision log: [docs/DESIGN.md](docs/DESIGN.md)
- Every file of the project, its purpose and status: [docs/ROADMAP.md](docs/ROADMAP.md)

## Requirements
- Java 25
- Maven

## Setup (once)
Login goes through GitLab, so the app needs the GitLab Application's id and secret:
```bash
cp .env.example .env
```
Fill in `GITLAB_CLIENT_ID` and `GITLAB_CLIENT_SECRET` (GitLab group `food-delivery-g13` → Settings → Applications, or ask a teammate privately). `.env` is gitignored: never commit it.

Roles come from GitLab: you get a role by being an **Owner** of the subgroup `food-delivery-g13/customer`, `/restaurant` or `/courier`.

## Run
```bash
mvn spring-boot:run
```
1. Log in: open http://localhost:8080/oauth2/authorization/gitlab (redirects to GitLab and the university login, then back to the app).
2. Use the API in Swagger UI: http://localhost:8080/swagger-ui/index.html (it reuses your login).

Data is kept in memory for now, so it is lost when the app stops.

## Test
```bash
mvn clean test
```

## Structure
```
src/main/java/lsit/
├── Main.java          // Spring Boot entry point
├── Config.java        // security: GitLab login, GitLab groups → roles
├── Roles.java         // @Roles.Customer / Restaurant / Courier
├── Controllers/       // REST endpoints, one per process step, + central error handling and CurrentUser
├── Models/            // business entities and the order lifecycle rules
├── Exceptions/        // NotFoundException (404), ConflictException (409)
└── Repositories/      // repository interfaces + implementations
src/test/java/lsit/    // tests, mirroring the folders above
```

## Rules
- Secrets (client ID/secret, DB passwords) go in environment variables only, never in Git.
- Use `issuer#sub` as the user ID, never the email.
