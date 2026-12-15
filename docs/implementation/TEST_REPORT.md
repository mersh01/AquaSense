# Test Report

**Last updated:** 2026-12-15  
**Build context:** Phase 1 foundation (local developer workstation)

## Executed

| Component | Command | Environment | Result |
|---|---|---|---|
| Web | `npm run build` | Node 20.20.2, `apps/web` | **PASS** |
| Web | `npm run typecheck` | `apps/web` | **PASS** |
| Web | `npm run lint` | `apps/web` | **PASS** |

## Not executed (environment)

| Component | Command | Blocker |
|---|---|---|
| Backend | `./mvnw test` | JDK 21 not available on PATH (JDK 17 only); Docker volume mount denied |

## Planned next run

After JDK 21 installation and `docker compose up -d postgres`:

```bash
cd apps/backend
./mvnw test
./mvnw spring-boot:run
```

Expected tests: `AquaSenseApplicationTests`, `PlatformControllerTest`, `ModulithArchitectureTests`.