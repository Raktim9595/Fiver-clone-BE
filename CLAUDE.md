# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Environment

- Running the app uses the `local` profile, whose `src/main/resources/application-local.properties` is gitignored (datasource, `jwt.*`, `aws.*`).
- Tests use the `test` profile and need a real PostgreSQL at `localhost:5432` with database `fiver_clone_test` (see `src/test/resources/application-test.properties`). There is no H2 or Testcontainers.

## Architecture

**Responses and errors.** `GlobalResponseHandler` wraps every successful JSON body in `ApiResponseDTO`, so controllers return the raw payload. Errors are thrown as `BusinessException(HttpStatus, errorCode, message)` and turned into `ErrorResponseDTO` by `GlobalExceptionHandler`. Fetch-or-404 by id usually goes through `EntityReferenceResolver.getRequired`. All entities extend `BaseEntity` (UUID id, audited timestamps).

**Security.** `AuthTokenFilter` validates the Bearer JWT and loads `UserPrincipal` from the database, with a `ROLE_BUYER` / `ROLE_SELLER` / `ROLE_ADMIN` authority. Public paths are listed in `WebSecurityConfig`; everything else only requires authentication unless the method adds more:

- `@ApplicationOwnerOnly` for any change to a seller application, `@ApplicationOwnerOrAdmin` for reads. Both require the path variable to be named `id` (the application id) and delegate to `SellerApplicationAccess`.
- `@PreAuthorize("hasRole('ADMIN')")` for review actions.
- Take the caller's id from `@AuthenticationPrincipal`, never from the request body.

**Persistence.** Liquibase owns the schema (`changelog-master.xml` includes everything in `db/changelog/all-changelogs/`, in filename order). Add a new `YYYY-MM-DD-NN-description.xml` rather than editing an applied one. Seed data is in `resources/db/data/*.csv`. Hibernate only validates.

## Tests

Service integration tests are `@Transactional`, so they do not catch a service method that is missing `@Transactional`.

## Git

Branches are `feature/BE-<n>-description` or `fix/BE-<n>-description`, merged into `master` by PR. Commit messages start with the branch prefix (`feature/BE-39: ...`).
