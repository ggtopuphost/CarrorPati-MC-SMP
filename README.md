# CarorPati SMP — Ultimate Edition 2.0.0

Production-grade modular Minecraft Paper 1.21.11 economy plugin compiled exclusively for **Java 25** (`options.release.set(25)`), built with **Gradle 9.9.4 Kotlin DSL** and **Shadow 9.6.1** — designed to compile cleanly inside **Android Termux** with no root access, no Docker, and no external server runtime required.

## Core Modules

- **Economy System**: Multi-currency (`cash`, `bank`, `gems`, `tokens`), atomic transfers, fees, taxes, daily limits, large-payment confirmation, daily/weekly rewards, persistent transaction ledger, wealth tiers, and leaderboards.
- **Banking 2.0**: PBKDF2WithHmacSHA256 PIN protection with lockout, branch registry, redeemable PDC banknotes, fixed deposits (7/14/30d), idempotent daily interest, account freeze, and safe deposit box blob storage.
- **Business Management**: 8 categories, unique names, employee hierarchy (`TRAINEE`, `CLERK`, `SUPERVISOR`, `MANAGER`) with permission flags, atomic product sales + stock deduction, taxes, upgrades, scheduled payroll, and deletion confirmation.
- **Auction House & Escrow**: Full Paper 1.21.11 `ItemStack.serializeAsBytes()` preservation, listing fees, min bid increments, Buy Now, automatic idempotent outbid refunds, expiry settlement, and persistent offline item delivery queue.
- **Jobs & Progression (10 Professions)**: Miner, Farmer, Hunter, Fisherman, Lumberjack, Builder, Merchant, Blacksmith, Explorer, Enchanter — XP curves, perks, daily/weekly missions, placed-block anti-exploit tracking, AFK & rate-limit enforcement.
- **Dynamic Supply-Demand Market**: Deterministic elasticity formula `clamp(base * (demand / supply)^elasticity, min, max)`, stock tracking, price history, mean reversion, crash events, and admin overrides.
- **Loans & Credit Bureau**: Credit score tiers, interest rate scaling, collateral locking, auto-approval thresholds, admin approve/reject, restart-safe idempotent repayment scheduler, late fees, and default handling.
- **NPC & Millionaire Hall of Fame**: Persistent DB-backed NPCs restored on startup and chunk load with deduplication; Top-10 Hall of Fame pedestals with real `PlayerProfile` player heads and `TextDisplay` holograms.
- **Player & Admin GUIs**: `/cpmenu` dashboard and 18-section `/cpadmin` console with permission gates and confirmation dialogs.
- **Events & Advanced Economy**: Seasonal events, Money Printer, Market Crash, Tax Events, Insurance policies, Property plots, and Guild treasuries.

## Quick Build (Termux)

```bash
pkg update
pkg install openjdk-25 git wget unzip
java -version
javac -version
chmod +x termux-build.sh gradlew
./termux-build.sh
```

Output JAR: `build/libs/CarorPati-SMP-2.0.0.jar`

## Documentation Index

- `TERMUX-BUILD.md` — Detailed Android Termux build instructions & troubleshooting.
- `docs/COMMANDS-AND-PERMISSIONS.md` — Full command syntax, aliases, and permission nodes.
- `docs/ADMIN-AND-BACKUP-GUIDE.md` — SQLite WAL backups, MySQL configuration, and recovery guide.
- `docs/FEATURE-MATRIX.md` — Honest implementation, test, and limitation matrix.
