# customer-service

The shopping profile (name and phone) of a signed-in customer of the OMS marketplace (ADR 0010).

```bash
./gradlew test                                      # unit and config tests
./gradlew integrationTest                           # real servers and Postgres (Docker)
SPRING_PROFILES_ACTIVE=localdev ./gradlew bootRun   # against the local Postgres and Keycloak (development repo)
(cd ../development/docker && ./apps.sh up customer-service)   # as a container (development repo, docs/local-apps.md)
```

Port 8098, actuator on 9098. Details for contributors: `CLAUDE.md`; system map: `domt97/oms-workspace`.
