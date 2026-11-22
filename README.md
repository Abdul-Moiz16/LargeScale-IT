# Food Delivery: LSIT Group Project

Group project for *Large Scale IT and Cloud Computing* (BCS3239), Maastricht University 2026–27.

## Design
Process, roles, flowchart, entities and API plan: [docs/DESIGN.md](docs/DESIGN.md)

## Requirements
- Java 25
- Maven

## Run
```bash
mvn spring-boot:run
```
- App: http://localhost:8080/
- Swagger UI: http://localhost:8080/swagger-ui/index.html

## Structure
```
src/main/java/lsit/
├── Main.java          // Spring Boot entry point
├── Controllers/       // REST endpoints, one per process step
├── Models/            // business entities
└── Repositories/      // repository interfaces + implementations
```

## Rules
- Secrets (client ID/secret, DB passwords) go in environment variables only, never in Git.
- Use `issuer#sub` as the user ID, never the email.
