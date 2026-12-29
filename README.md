# Budget Planner: server side

Shared budget for a family or a group: wallets, categories with priorities, income and expense records, budgets,
saving goals, invite links and access rights. Frontend: [budget-planner-frontend](https://github.com/Pocten/budget-planner-frontend).

Java 25, Spring Boot 4, PostgreSQL (schema is created by Flyway), JWT sign-in.

## Run

```bash
DB_PASSWORD=pick-one JWT_SECRET=any-long-random-text docker compose up --build
```

The API answers on http://localhost:8081, interactive description on http://localhost:8081/swagger-ui.html.

Without Docker: set `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `JWT_SECRET` and run `./mvnw spring-boot:run`.

## Test

```bash
./mvnw verify
```

Needs no database: tests use H2 in memory.

Newer library versions arrive as Dependabot pull requests once a month and are merged when the build passes.
The former Heroku deployment is gone (the application there no longer exists).
