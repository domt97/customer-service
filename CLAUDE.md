# customer-service — Customer bounded context

Part of the OMS. System-wide map, rules and other services: **`oms-workspace`**
(https://github.com/domt97/oms-workspace — `CLAUDE.md`, `architecture/`). The design of this service is ADR 0010 (customer
accounts); its rules are BR-USR-02, 07, 14, 15 and 18; its flow and races are `architecture/flows/customer-accounts.md`; its
contract is `architecture/integration.md`. How much review a change gets: workspace `CLAUDE.md` → *Review policy*.
Branches, CI and oms-core releases: workspace `architecture/delivery.md`.

## Owns

The shopping profile of a customer: a name and a phone, at most one row per customer, in Postgres DB `customer`, schema
`customer`, table `customers` (V1). The login itself (handle, password) is Keycloak's, behind auth-service; this service
never sees it. `customer_id` is the `sub` of the customer's token (`CustomerId`). Customer-owned data: **no
`merchant_id`**, every statement is by `customer_id`, and the customer is always the token's own user.

Port **8098**; actuator on the management port **9098**. No events, no Kafka, no outbox, no `/internal` endpoint.

**State:** the skeleton. The endpoints `GET`, `PUT` and `DELETE /v1/customer/me` come with the next PR.

## Security
- oms-core's `OmsSecurity` (`infrastructure/security/SecurityConfig`, `oms.security` in `application.yaml`): `/v1` and
  `/internal` ENFORCE, no anonymous path, every other path denied. API docs only with `public-docs` (localdev).
- Actuator health and metrics only on the management port, not authenticated: keep 9098 off the public network.
  `ManagementPortRequestMatcher` compares the request's **socket** port, never a header. Exposing another endpoint needs
  both `application.yaml` and `SecurityConfig`.
- `RequestGuardFilter` runs before security on `/v1/**`: `Cache-Control: no-store` on every answer; a PUT that is not JSON
  → 415; a PUT body over 4 KB → 413, also a chunked one. It matches the decoded path. Spring's `FormContentFilter` is off
  (`spring.mvc.formcontent.filter.enabled`): it would read a form body of any size before the token is checked.

## Personal data never reaches a log (ADR 0010)

The name, the phone and the token appear in no log line, `toString`, exception message or metric, at any root level.
- oms-core's request log stays off (`app.logging.http.enabled: false`): it prints query and form parameters.
  `AccessLogFilter` writes one line per request instead: method, path, status, duration.
- `spring.mvc.log-request-details: false`; a JSON parse error never quotes the body
  (`spring.jackson.parser.include-source-in-location: false`).
- The loggers pinned at INFO in `application.yaml` print bodies, bound values or headers below INFO: **never lower one**
  (`ApplicationConfigTest`).
- **No Bean Validation** (no `spring-boot-starter-validation`): a validation failure can log the rejected value. The domain
  checks the values.
- `logServerErrorDetail=false` on every connection to this database, or Postgres's "Failing row contains (…)" ends up in
  an exception message. Flyway uses the application DataSource for that reason: never give it its own url.

## Layout (`com.dotran.oms.customer`)

```
CustomerServiceApplication    scans com.dotran.oms, minus oms-core's cloud package
infrastructure/security       SecurityConfig, ManagementPortRequestMatcher, MicrometerSecurityDenialListener
infrastructure/web            RequestGuardFilter, AccessLogFilter
```

To come: `domain/model`, `application/usecase`, `application/service`, `infrastructure/{rest,persistence}`.
Persistence is plain JDBC; oms-core's JPA starter is excluded in `build.gradle`.

## Metrics and alerts

`customer.security.denied{reason}` (MISSING_TOKEN, INVALID_TOKEN, FORBIDDEN, KEYS_UNAVAILABLE) and
`security.jwks.fetch.failures` (gauge, failed fetches of the signing keys in a row), besides Spring Boot's own. Never an id
in a tag. Alerts to define with the alert backend (open question 70 in oms-workspace): `security.jwks.fetch.failures` > 0
for 2 min; any KEYS_UNAVAILABLE; a spike of INVALID_TOKEN; 5xx answers rising; `hikaricp.connections.pending` > 0 for 1 min.

## Tests
- `./gradlew test`: no Docker. `ApplicationConfigTest` pins the committed settings (security, docs, logs, ports) and
  `SecuritySliceTest` the chains, because the integration job is not a required check.
- `./gradlew integrationTest` (Docker): `support/PostgresIT` starts the whole application on random ports with one
  Postgres 16 container. `CustomersTableIT` (V1, the CHECKs by name), `ClosedServiceIT` (what each port answers without a
  token, the guard on real requests). Random ports are a stated exception to sa-testing-strategy rule 8: MockMvc cannot show two ports.

## Git workflow

Branch **from `develop`** (`feature/…`, `fix/…`), PR **into `develop`**. Never push to `master` or `develop`.

## Build & run
- Locally `../oms-core` is used as a composite build and `coreVersion` is ignored; CI uses `coreVersion` from GitHub
  Packages (ADR 0005). Never merge an `-rc` pin (`core-pin` check).
- `SPRING_PROFILES_ACTIVE=localdev ./gradlew bootRun`: the local Postgres (database `customer`) and Keycloak of the
  `development` repo; Swagger at `http://localhost:8098/swagger-ui.html`, health at `http://localhost:9098/actuator/health`.
- Elsewhere `OMS_SECURITY_ISSUER_URI` and `OMS_SECURITY_JWK_SET_URI` are required (no default), and `DB_URL` (with
  `currentSchema=customer`), `DB_USER`, `DB_PASSWORD`.

## Pitfalls
- Do not add `spring.profiles.include: core`: oms-core's `application-core.yaml` turns the API docs on and sets AWS client
  values.
- Never edit an applied migration; the next one is `V2__….sql`.
- Health includes the database: with it down the answer (503) takes up to 3 s (the pool's wait). Never restart on it.
