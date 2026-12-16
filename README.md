# kotlin-monorepo-template

Kotlin/Gradle monorepo template for Spring Boot microservices that are released on every merge and deployed to the homelab k3s cluster through [homelab-gitops](https://github.com/ijskoud/homelab-gitops) after a manual approval.

```
apps/<service>      deployable Spring Boot services (one image each)
packages/<name>     shared libraries, used as plain Gradle project dependencies
packages/spring     error responses, Swagger UI, header forwarding (maintained by the template)
packages/security   Authentik token validation and outgoing tokens (maintained by the template)
build-logic         convention plugins (buildlogic.kotlin-library, .spring-library, .spring-service, .spring-jpa)
tools/release       the release tool: bump detection, affected projects, PR checks (Kotlin, tested)
```

A new `apps/*` or `packages/*` directory with a `build.gradle.kts` is picked up automatically. Use `./gradlew build` locally.

## Code conventions

Services are layered `api/controller` -> `api/facade` -> `api/service`, with `providers/` for other systems and the database. The full conventions (layout, models, Swagger, JPA, commits) are in [CLAUDE.md](CLAUDE.md); `apps/hello` shows the layering.

## How releases work

1. **Pull request**: the title must be a [Conventional Commit](https://www.conventionalcommits.org) because PRs are squash-merged and the title becomes the commit on `main`. CI builds and tests only the affected projects and comments which versions the PR would release and the test coverage of each project it built. To fail a PR below a coverage minimum, set `min_line` and `min_branch` in `.github/pr-checks.yaml` (0, the default, only reports).
2. **Merge to main**: every affected service gets a new version, an image `ghcr.io/<owner>/<repo>-<service>:<version>`, a git tag `<service>/v<version>` and a GitHub Release. Nothing is deployed yet.
3. **Deploy**: a `Deploy` run is started per release and waits for approval on the `production` environment. After approval it sets the image in `homelab-gitops/apps/<repo>/<service>/`, syncs ArgoCD and waits until the application is healthy. It is skipped if gitops already holds a newer version.
4. **Rollback**: run the `Deploy` workflow by hand with an existing `service`, `version` and `rollback` ticked.

Which bump a service gets (paths decide *which* services, the commit decides *how much*):

| Change | Own commit type | Service bump |
|---|---|---|
| In `apps/<service>` | `feat` | minor |
| | `fix`, `chore`, `docs`, anything else | patch |
| | `type!:` or `BREAKING CHANGE:` footer | major |
| In a package the service depends on (transitively) | any | patch |
| | breaking | minor |
| In `build-logic/`, `gradle/`, `Dockerfile`, root build files | any | patch for every service |
| Only `README`, `.github`, `tools`, `docs` | | nothing is released |

A service's first release is `0.1.0`. Versions come from git tags only; Gradle receives `-PreleaseVersion`, local builds are `0.0.0-SNAPSHOT`.

## Adding a service

1. Create `apps/<name>/build.gradle.kts` with `plugins { id("buildlogic.spring-service") }` (add `id("buildlogic.spring-jpa")` for a database).
2. In `homelab-gitops`, create `apps/<repo>/<name>/` with the manifests. The image line must start with `ghcr.io/<owner>/<repo>-<name>` (any tag); the pipeline rewrites it. Use the `/actuator/health/liveness` and `/readiness` probes on port 8080, which the deploy's health wait relies on. Add `apps/<repo>/project-values.yaml` once per repo.
3. The release workflow fails the deploy with a clear message while those manifests are missing.

## Shared Spring packages

Both are opt-in: add the dependency to a service and it is configured automatically.

```kotlin
dependencies { implementation(project(":packages:security")) } // includes packages:spring
```

### `packages/spring`

- Errors are returned as [`ProblemDetail`](https://www.rfc-editor.org/rfc/rfc9457). Messages of unexpected exceptions are logged, not sent to the client. Override an exception with your own `@ControllerAdvice`.
- Swagger UI on `/swagger-ui.html` (`/` redirects there), configured with `klrnbk.swagger.title` and `klrnbk.swagger.description`. It is public; set `springdoc.api-docs.enabled: false` to turn it off.
- To copy the incoming `x-` headers to an outgoing call: `builder.requestInterceptor(xHeaderForwardingInterceptor)`.

### `packages/security`

Every request needs an `Authorization: Bearer <token>` header, except health, Swagger and the routes you list. The service does not start without an issuer and at least one audience.

```yaml
spring.security.oauth2.resourceserver.jwt:
  issuer-uri: https://auth.example.com/application/o/<slug>/
  audiences: <client id> # who the token must be meant for
klrnbk.security.unauthenticated-routes: ["/public/**"]
```

| Guard | Annotation |
|---|---|
| Scope | `@PreAuthorize("hasAuthority('SCOPE_calendar:read')")` |
| Authentik group | `@PreAuthorize("hasAuthority('GROUP_admins')")` |
| Service account | `@ServiceAccountOnly` |

Outgoing calls carry no token unless the client asks for one. Only do that for your own services.

```kotlin
builder.requestInterceptor(userTokenInterceptor)               // the caller's token
builder.requestInterceptor(serviceTokens.interceptor("self"))  // this service's own token
```

`serviceTokens` exists once a client registration is configured:

```yaml
spring.security.oauth2.client:
  registration.self:
    authorization-grant-type: client_credentials
    client-id: <client id>
    client-secret: ${CLIENT_SECRET}
    scope: openid, profile
  provider.self.token-uri: https://auth.example.com/application/o/token/
```

**Calls between services:** Authentik gives every provider its own issuer by default, so a service rejects a token from another service's provider. Set the providers to the issuer mode "Same identifier is used for all providers" with the same signing key, set `issuer-uri` to `https://auth.example.com/`, set `jwk-set-uri` to `https://auth.example.com/application/o/<slug>/jwks/`, and list the callers' client IDs in `audiences`. This has not been tried against a real Authentik yet.

## One-time setup for a repository created from this template

- [ ] Create the GitHub repository from this template (so template sync can link the history) and name it as you want the gitops project and namespace to be named.
- [ ] Settings → Actions → General: allow GitHub Actions to create pull requests; default workflow permissions: read and write.
- [ ] Optional: set the repository variable `PROJECT_NAME` (Settings → Secrets and variables → Actions → Variables) to pin the gitops project and image prefix. Without it the repository name is used, so a repository renamed after its first deploy keeps deploying to its original project and image when you set it to the old name.
- [ ] Settings → Environments: create `production` with yourself as required reviewer.
- [ ] Secrets available to the repo (sync them with Phase): `APP_CLIENT_ID`, `APP_PRIVATE_KEY` (GitHub App with contents write on `homelab-gitops`, plus `workflows` and pull requests write on this repo for template sync), `ARGOCD_SERVER_URL`, `ARGOCD_TOKEN`, `TAILSCALE_CLIENT_ID`, `TAILSCALE_CLIENT_SECRET`.
- [ ] Branch protection on `main`: require the `Pull request / check` job, squash merging only, "Pull request title" as the squash commit message.
- [ ] After the first release of each service: make its GHCR package public (Package settings → Danger zone → visibility).

## Template sync

`template-sync.yaml` runs weekly in derived repos and opens a PR with changes to the shared pipeline (workflows, scripts, `build-logic`, `tools`, Dockerfile). It also syncs `packages/spring` and `packages/security`, which is why they declare their versions in their own build files. Files in `.templatesyncignore` (apps, your own packages, README, the version catalog) are never touched. `.templatesyncignore` does not sync itself: a repository created before these packages existed needs the two `:!packages/...` lines added by hand, and one created before `.github/pr-checks.yaml` existed needs that path added too, or the sync overwrites its coverage minimums. Edit the pipeline in the template, not in the derived repos.
