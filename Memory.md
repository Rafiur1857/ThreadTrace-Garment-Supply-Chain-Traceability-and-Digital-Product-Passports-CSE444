# ThreadTrace Project Memory & State Tracker (Memory.md)

## Project Metadata
- **Course:** CSE 444 Software Architecture and Design Patterns
- **Project:** Project 4 — ThreadTrace (Garment Supply-Chain Traceability & Digital Product Passports)
- **Current Codebase (UPDATED 2026-11-23):** 100-file Phase 4 source bundle + **Desktop-First Enterprise SaaS UI** (`com.threadtrace.ui.api`) + dual runtime profiles:
  - **`local` profile (Zero-Docker / Zero-External-DB):** H2 in-memory DB (`MODE=PostgreSQL`), Flyway (`db/migration-h2`), Caffeine cache (Redis excluded), H2 Console (`/h2-console`), and `LocalDemoDataSeeder` (pre-seeds v1/v2 `DPP-ST-100-LOT-CTN-104`, `ALPINE-BRAND`, and all 4 QA2 scenarios).
  - **`docker` / default profile:** PostgreSQL 16 + Flyway (`db/migration`) + Redis 7 + Caffeine fallback (`docker compose up --build`).

## Enterprise SaaS UI & Verification Status
- [x] **Strict ArchUnit Compliance (`C6`):** All UI controllers (`DashboardWebController`, `UiActionController`) live in `com.threadtrace.ui.api`; `ArchitectureBoundaryTest` 4/4 GREEN.
- [x] **Role-Based Auth & Public Buyer Passport (`FR8`, `QA3`):** Form Login (`/login` with 1-click demo buttons for `admin`, `eu-auditor`, `nordic-brand`, `alpine-brand`) coexisting with HTTP Basic & API endpoints; upgraded responsive `passport-public.html` with `v1`/`v2` Version Selector and zero confidential fields.
- [x] **Interactive Workbench Tabs (`FR1`–`FR10`, `QA1`–`QA5`):**
  - `/` Overview Dashboard (`ui/dashboard.html`)
  - `/ui/trace` Traceability & Footprint (`BY_MASS` vs `BY_PIECE_COUNT` side-by-side) (`ui/trace.html`)
  - `/ui/operations` Factory Operations (`FR1` parties/lines with brand read-only guard, `FR2`/`FR4` receive/step/split + 1-click Fill Sample buttons + mass-balance flags) (`ui/operations.html`)
  - `/ui/compliance` Evidence, 30-Day Observer Expiry Scan (`/api/ui/evidence/scan-expiry`), Linked Lot Certificates table, QA2 4 Planted Defects & Verified SHA-256 Hash-Chain (`ui/compliance.html`)
  - `/ui/import` Bulk CSV/XLSX Upload & Sample CSV Import with Rejected Rows Table (`ui/import.html`)
  - `/ui/passports` Versioned Passport Publisher (live card refresh + clickable toast link), Dynamic LAN/Tunnel QR Codes (`ServletUriComponentsBuilder`), Brand-Scoped Audience Proxy Previewer, Cross-Brand 403 Tester & `application.yml` QA5 Thresholds (`ui/passports.html`)
- [x] **Full Test Suite (`.\mvnw.cmd -B clean test`):** 23/23 tests passing (`0 failures, 0 errors`), including expiry-scan reload regression test, all 6 valid seeded lots `chainIntact=true`, ZXing dynamic QR decode test, and live `local` profile smoke-check (stopped cleanly, port `8080` free).

## Active Context (For Next Conversation)
- **Start Locally (No Docker):** `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"`
- **Start Full Docker Stack:** `docker compose up --build`
