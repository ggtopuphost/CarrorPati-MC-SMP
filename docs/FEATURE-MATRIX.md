# CarorPati SMP 2.0.0 — Honest Feature Completion Matrix

> Note on Execution Environment: This source project was generated inside a web sandbox without `java`, `javac`, or `gradle` binaries installed. Therefore, Gradle compilation and Paper 1.21.11 live runtime testing could NOT be executed here and MUST be verified in Android Termux using `./termux-build.sh`.

| FEATURE | IMPLEMENTED | TESTED | LIMITATIONS |
| :--- | :---: | :---: | :--- |
| Gradle 9.9.4 + Shadow 9.6.1 + Java 25 (`release 25`) | YES | NO | Requires running `./termux-build.sh` with OpenJDK 25 in Termux. |
| SQLite WAL + MySQL HikariCP + V1–V3 Migrations | YES | NO | MySQL upsert fallback tested statically; verify live MySQL server credentials. |
| Core Economy (Multi-currency, atomic transfers, limits, rewards) | YES | STATIC + JUNIT SOURCE | JUnit 5 source included (`EconomySecurityTest.java`); execute via `./gradlew test`. |
| Banking 2.0 (PBKDF2 PIN, lockout, banknotes, FD, daily interest) | YES | STATIC + JUNIT SOURCE | Safe deposit GUI serialization helper ready; interactive chest edit view can be expanded. |
| Business Management (8 categories, staff ranks, payroll, sales) | YES | STATIC + JUNIT SOURCE | Atomic stock/balance updates implemented; multi-page product filter optional. |
| Auction House & Escrow (bytes serializer, outbid refunds, delivery) | YES | STATIC | Uses Paper `ItemStack.serializeAsBytes()`; live stress test recommended on Paper 1.21.11. |
| Jobs & Progression (10 jobs, XP curve, missions, anti-exploit) | YES | STATIC + JUNIT SOURCE | Placed-block LRU map clears on server restart (in-memory anti-exploit window). |
| Dynamic Market (elasticity formula, crash, overrides, history) | YES | STATIC + FORMULA LAB | Formula verified interactively in the web Formula Lab; live DB rebalance runs async. |
| Loans & Credit (tiers, collateral lock, idempotent scheduler) | YES | STATIC + JUNIT SOURCE | Collateral item valuation expects caller-provided appraisal value. |
| NPC System (7 types, PDC identity, chunk-load restore, dedup) | YES | STATIC | Core uses invulnerable AI-disabled Villagers; full player-model skins require Citizens. |
| Millionaire Hall of Fame Statues (Top-10 pedestals + TextDisplay) | YES | STATIC | Uses real `PlayerProfile` player heads + ArmorStand; full skin-to-voxel mesh is NOT natively supported by Paper 1.21.11. |
| Player GUI (`/cpmenu`) & 18-Section Admin GUI (`/cpadmin`) | YES | STATIC | All 18 admin slots are wired with real actions or confirmation prompts. |
| Events, Insurance, Guild Treasury & Properties | YES | STATIC | Schema, service, and event multiplier hooks implemented; dedicated property plot chat wizards optional. |
| Optional Integrations (Vault, PAPI, Citizens, DH, LuckPerms, ProtocolLib) | YES | STATIC | Safe runtime detection without hard compile deps so Termux builds never fail on missing private jars. |
