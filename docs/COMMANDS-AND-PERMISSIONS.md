# Commands & Permissions Reference

## Player Commands (`carorpati.player`, default: `true`)

| Command | Aliases | Usage | Description |
| :--- | :--- | :--- | :--- |
| `/money` | `/bal` | `/money [player]` | View wallet and bank balances. |
| `/balance` | — | `/balance [player]` | Detailed balance breakdown. |
| `/pay` | — | `/pay <player> <amount> [currency\|confirm]` | Atomic player transfer with fee, tax & confirmation. |
| `/baltop` | `/rich` | `/baltop [page]` | Millionaire leaderboard. |
| `/bank` | — | `/bank [deposit\|withdraw\|pin\|fd\|banknote\|redeem]` | Banking 2.0 interface and commands. |
| `/transactions` | `/tx` | `/transactions [page]` | Persistent transaction ledger. |
| `/cpstats` | — | `/cpstats [player]` | Wealth tier, credit score, prestige & profile. |
| `/cpmenu` | `/economy`, `/cp` | `/cpmenu` | Main 54-slot player dashboard GUI. |
| `/cpbusiness` | `/business`, `/biz` | `/cpbusiness [create\|list\|stock\|hire\|fire\|upgrade\|delete]` | Player-owned businesses & payroll. |
| `/cpauction` | `/auction`, `/ah` | `/cpauction [sell\|bid\|buy\|cancel\|history\|claim]` | Escrow Auction House & delivery queue. |
| `/cpjobs` | `/jobs` | `/cpjobs [join\|leave\|missions\|top\|gui]` | 10 SMP jobs & missions. |
| `/cpmarket` | `/market` | `/cpmarket [buy\|sell\|price\|report]` | Dynamic supply-demand market. |
| `/cploan` | `/loan`, `/loans` | `/cploan [apply\|repay\|list\|score]` | Loans & credit bureau. |

## Admin Commands

| Command | Permission | Description |
| :--- | :--- | :--- |
| `/cpadmin` | `carorpati.admin` | Opens the 18-section Admin Console GUI. |
| `/cpreload` | `carorpati.admin` | Reloads all YAML configs and re-probes optional plugins. |
| `/cpbackup` | `carorpati.admin.database` | Creates (`VACUUM INTO`), lists, or restores SQLite backups. |
| `/cpdebug` | `carorpati.admin` | Displays Java runtime, DB health, async queue depth, and hooks. |

## Granular Permission Nodes

- `carorpati.player`
- `carorpati.admin` (grants all children below)
  - `carorpati.admin.economy`
  - `carorpati.admin.business`
  - `carorpati.admin.auction`
  - `carorpati.admin.jobs`
  - `carorpati.admin.market`
  - `carorpati.admin.banking`
  - `carorpati.admin.loans`
  - `carorpati.admin.npc`
  - `carorpati.admin.statue`
  - `carorpati.admin.database`
