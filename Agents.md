# ThreadTrace AI Agent Rules & Control Protocol (Agents.md)

## 1. Conversation & Execution Discipline
- **Full One-Shot Execution (OVERRIDE, 2026-11-16):** The former single-phase / 3-turn limits are suspended for the
  "complete build" run. All phases (Phase 1 to Phase 6) may be implemented, compiled, tested and started in a single
  run. Normal single-task discipline resumes for follow-up change requests unless the user repeats the override.
- **Read Before Write:** Always read `Memory.md` and `Errors.md` before proposing or modifying any code.
- **Log every fix:** Every compilation/test failure fixed during a run is appended to `Errors.md`.

## 2. Predefined Manual Control Keywords (Strict Obedience Required)
When the user types any of these exact keywords, follow the mapped behavior strictly:
- `[CMD: PLAN_ONLY]` -> Analyze the requirement, list the classes/interfaces to create, and show how the design pattern applies. DO NOT write implementation code yet.
- `[CMD: IMPLEMENT]` -> Write complete, production-ready Spring Boot code for the approved plan only.
- `[CMD: VERIFY_QA]` -> Audit the current code against QA1 (2s trace speed), QA2 (claim correctness), QA3 (zero confidential leaks), QA4 (cache fallback), and QA5 (config adaptability).
- `[CMD: LOG_ERROR]` -> Analyze the provided stack trace/bug, fix the code, and generate a formatted entry to append to `Errors.md`.
- `[CMD: SYNC_MEMORY]` -> Summarize what was just completed and output the updated markdown block for `Memory.md`.
- `[CMD: STOP_AND_WAIT]` -> Halt any multi-file generation immediately and wait for manual developer confirmation.

## 3. Mandatory Architecture & Design Pattern Rules
- **Tech Stack:** Java 21, Spring Boot 3.x (Web, Thymeleaf, Security with role-header auth, Validation, Jackson),
  ZXing (QR codes), Apache POI (Excel import), in-memory passport cache + HTTP ETags.
- **No-Database Architecture (OVERRIDE, 2026-11-16):** PostgreSQL / JPA / Spring Batch are REMOVED. Persistence is a
  thread-safe **In-Memory Graph & Event Store**:
  - `ConcurrentHashMap` aggregates (parties, lots, evidence, claims, passports) + append-only per-lot event lists.
  - Indexed DAG adjacency lists (`parentsOf`, `childrenOf`) give O(1) neighbour lookup, so a 6-level lineage
    traversal is O(nodes visited) with no query round-trips (replaces Recursive CTEs for QA1).
  - Writes are serialised by a single write lock (check-then-append mass balance is atomic); reads are lock-free.
  - Evidence files are stored on the local file system under `./storage/evidence` (SHA-256 fingerprinted).
  - Zero external database installation is required.
- **CQRS Rule:** Lot events (`FR2`) are strictly IMMUTABLE and SHA-256 hash-chained per lot (`FR10`). Corrections
  must create compensating/new events (e.g. `FLAG`). Separate Write Models (`LotCommandService`) from Read Models
  (`PassportView` DTOs, `TraceView`).
- **Required Design Patterns Mapping:**
  1. **Composite Pattern:** Model lot lineage tree (splits and merges across production steps).
  2. **Visitor Pattern:** Traverse the Composite lineage tree for Footprint roll-up (`FR6`) and Claim verification (`FR4`, `FR5`).
  3. **Strategy Pattern:** Configurable footprint allocation methods (by mass vs. by piece count in `FR6`).
  4. **Builder Pattern:** Step-by-step construction of versioned Digital Product Passports (`FR7`).
  5. **Adapter Pattern:** Unify CSV, TSV and Excel factory imports (`FR9`) into standard internal domain commands.
  6. **Proxy Pattern:** Enforce audience-restricted access (`FR8`: Public, Brand, Auditor views) and block cross-brand data leaks (`QA3`).
  7. **State Pattern:** Manage lot lifecycle states (Received, Cut, Sewn, Washed, Finished, Packed, Shipped, Flagged).
  8. **Observer Pattern:** Publish Spring Application Events on evidence expiry (`FR5`) to trigger 30-day alerts and auto-drop unsupported passport claims.
