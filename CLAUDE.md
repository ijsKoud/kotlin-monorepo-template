# Code conventions

Maintained by the template and synced to derived repositories: change it there. Notes for one service go in `apps/<service>/CLAUDE.md`.

`./gradlew build` builds and tests everything. `apps/hello` in the template shows the layering and Swagger docs.

## Commits

Several logical commits, never one big one. Each builds on its own. Messages follow [Conventional Commits](https://www.conventionalcommits.org).

## Layout of a service

```
api/controller        HTTP and Swagger docs, nothing else; calls a facade
api/controller/docs   shared error response annotations
api/facade            the flow of a request: calls services, builds responses
api/service           the rules
api/models            requests/, responses/, and one folder for the rest
providers/clients     other systems; models/ grouped like api/models
providers/datasource  repositories/ and models/ (entities)
util                  generic helpers that know nothing about the domain
```

Calls go controller -> facade -> service -> providers. Generic helpers (a store, a cache, a parser) go in `util` or `providers`, not among the services.

## Models

- One file per model.
- Requests and responses are kept apart from other models. Name the third folder after what is in it (`inspection`, `nested`), not `other`.
- The name says what it is for: `*Request`, `*Response`, and a provider prefix for another system's answers (`Authentik*`).
- A short doc comment on each.

## Swagger

- Every endpoint shows its types, a success example (`@field:Schema(example = ...)` on the model) and its error answers with examples.
- Once a method or class has any `@ApiResponse`, springdoc drops the default 200. Add `@ApiResponse(responseCode = "200", useReturnTypeSchema = true)`.

## Persistence

Spring Data JPA, not raw SQL. Add the `buildlogic.spring-jpa` plugin next to `buildlogic.spring-service`, plus `spring-boot-starter-data-jpa` and a database driver.

## Shared packages

`packages/spring` and `packages/security` are maintained by the template and configure themselves when a service depends on them; see the README. They sync to derived repositories and `gradle/libs.versions.toml` does not, so they and `build-logic` must not need new catalog entries.
