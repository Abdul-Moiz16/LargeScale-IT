# Food Delivery: LSIT Group Project

Group project for *Large Scale IT and Cloud Computing* (BCS3239), Maastricht University 2026–27.

## Design
- Process, roles, flowchart, entities, API, S3 layout, decision log: [docs/DESIGN.md](docs/DESIGN.md)
- Every file of the project, its purpose and status: [docs/ROADMAP.md](docs/ROADMAP.md)

## Requirements
- Java 25
- Maven

## Run
```bash
mvn spring-boot:run
```
- App: http://localhost:8080/
- Swagger UI: http://localhost:8080/swagger-ui/index.html

Data is kept in memory for now, so it is lost when the app stops.

## Test
```bash
mvn clean test
```

## Structure
```
src/main/java/lsit/
├── Main.java          // Spring Boot entry point
├── Controllers/       // REST endpoints, one per process step, + central error handling
├── Models/            // business entities and the order lifecycle rules
├── Exceptions/        // NotFoundException (404), ConflictException (409)
└── Repositories/      // repository interfaces + implementations
src/test/java/lsit/    // tests, mirroring the folders above
```

## Rules
- Secrets (client ID/secret, DB passwords) go in environment variables only, never in Git.
- Use `issuer#sub` as the user ID, never the email.
