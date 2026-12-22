# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Backend-only Fiverr-style marketplace API: Spring Boot 4.0.5, Java 25, PostgreSQL, Liquibase, JWT auth, AWS S3, MapStruct + Lombok.

## Commands

```bash
./mvnw spring-boot:run                                   # run (Swagger UI at /swagger-ui.html)
./mvnw test                                              # all tests
./mvnw test -Dtest=SellerEducationServiceIntegrationTest # one class
./mvnw test -Dtest=AuthServiceTest#methodName            # one method
./mvnw clean package                                     # build jar
```

No linter is configured.

- Running the app uses the `local` profile, whose `src/main/resources/application-local.properties` is gitignored (datasource, `jwt.*`, `aws.*`).
- Tests use the `test` profile and need a real PostgreSQL at `localhost:5432` with database `fiver_clone_test` (see `src/test/resources/application-test.properties`). There is no H2 or Testcontainers.
- CI (`.github/workflows/pr-verification.yml`) runs `./mvnw test` on PRs to `master`.

## Architecture

Code is packaged by feature under `com.raktim.fiverclone` (`auth`, `user`, `role`, `fileUpload`, `sellerApplication`, and lookup data in `country`, `timezone`, `language`, `seeds`), each with controller / service / repo / model / dto. `common` and `config` hold the cross-cutting pieces.

**Responses and errors.** `GlobalResponseHandler` wraps every successful JSON body in `ApiResponseDTO`, so controllers return the raw payload. Errors are thrown as `BusinessException(HttpStatus, errorCode, message)` and turned into `ErrorResponseDTO` by `GlobalExceptionHandler`. Fetch-or-404 by id usually goes through `EntityReferenceResolver.getRequired`. All entities extend `BaseEntity` (UUID id, audited timestamps).

**Security.** `AuthTokenFilter` validates the Bearer JWT and loads `UserPrincipal` from the database, with a `ROLE_BUYER` / `ROLE_SELLER` / `ROLE_ADMIN` authority. Public paths are listed in `WebSecurityConfig`; everything else only requires authentication unless the method adds more:

- `@ApplicationOwnerOnly` for any change to a seller application, `@ApplicationOwnerOrAdmin` for reads. Both require the path variable to be named `id` (the application id) and delegate to `SellerApplicationAccess`.
- `@PreAuthorize("hasRole('ADMIN')")` for review actions.
- Take the caller's id from `@AuthenticationPrincipal`, never from the request body.

**Seller onboarding.** `SellerApplicationEntity` is the aggregate root: personal profile, professional profile, skills, education, certifications, portfolio and status history hang off it. It has a `status` (`DRAFT` → `SUBMITTED` → review outcomes) and a `currentStep` (`PERSONAL_PROFILE` → `PROFESSIONAL_PROFILE` → `REVIEW`). The entity guards edits itself (`ensureEditable`, `ensureEditableForProfessionalProfile`, `ensureEditableDuringReview`), and child entities check `ensureBelongsTo(applicationId)`. Call these from the service before changing anything.

**Persistence.** Liquibase owns the schema (`changelog-master.xml` includes everything in `db/changelog/all-changelogs/`, in filename order). Add a new `YYYY-MM-DD-NN-description.xml` rather than editing an applied one. Seed data is in `resources/db/data/*.csv`. Hibernate only validates.

**File upload** is a three-step presigned S3 flow: `POST /api/files/upload-url` creates an `UPLOADING` row, the client uploads to S3, then calls `/{id}/complete` or `/{id}/failed`.

## Tests

Service integration tests use `@SpringBootTest @ActiveProfiles("test") @Transactional @Import(IntegrationTestConfig.class)`, with seeders in `test/.../seeder` and fixture builders in `test/.../mocks`. Because the test itself is transactional, these tests do not catch a service method that is missing `@Transactional`.

## Git

Branches are `feature/BE-<n>-description` or `fix/BE-<n>-description`, merged into `master` by PR. Commit messages start with the branch prefix (`feature/BE-39: ...`).
