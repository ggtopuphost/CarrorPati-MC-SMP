# Admin, Database & Backup Guide

## SQLite Default (WAL Mode)

CarorPati SMP stores data in `plugins/CarorPatiSMP/data/carorpati.db` using `WAL` journal mode, `foreign_keys = ON`, and a single-writer HikariCP pool (`maximumPoolSize = 1`) to guarantee serialized atomic writes.

### Hot Backup (Zero Downtime)
Run `/cpbackup create` or wait for the scheduled interval (`database.backups.interval-minutes: 360`). Backups execute `VACUUM INTO '<file>'` for a transactionally consistent snapshot.

### Restore Procedure (SQLite)
1. Stop accepting player trades (or schedule maintenance).
2. Run `/cpbackup list` to confirm the target snapshot filename.
3. Run `/cpbackup restore carorpati-YYYYMMDD-HHMMSS.db`.
4. The previous database is copied to `carorpati-pre-restore.db` automatically.
5. Restart the Paper server immediately to reopen the connection pool.

## Optional MySQL Configuration

In `config.yml`:

```yaml
database:
  type: MYSQL
  mysql:
    host: 127.0.0.1
    port: 3306
    database: carorpati_smp
    username: carorpati
    password: YOUR_STRONG_PASSWORD
    use-ssl: false
    pool-size: 8
```

Back up MySQL externally via `mysqldump --single-transaction -u carorpati -p carorpati_smp > backup.sql`.
