package com.carorpati.smp.database;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.migration.MigrationRunner;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.logging.Logger;

public final class DatabaseManager {
    private final JavaPlugin plugin;
    private final ConfigManager configManager;
    private final Logger logger;
    private final DatabaseType type;
    private HikariDataSource dataSource;
    private File sqliteFile;

    public DatabaseManager(JavaPlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.logger = plugin.getLogger();
        this.type = configManager.databaseType();
    }

    public void initialize() throws SQLException {
        HikariConfig hikari = new HikariConfig();
        if (type == DatabaseType.MYSQL) {
            String host = configManager.main().getString("database.mysql.host", "127.0.0.1");
            int port = configManager.main().getInt("database.mysql.port", 3306);
            String database = configManager.main().getString("database.mysql.database", "carorpati_smp");
            String username = configManager.main().getString("database.mysql.username", "carorpati");
            String password = configManager.main().getString("database.mysql.password", "");
            boolean ssl = configManager.main().getBoolean("database.mysql.use-ssl", false);
            int poolSize = configManager.main().getInt("database.mysql.pool-size", 8);

            hikari.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useSSL=" + ssl + "&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=utf8");
            hikari.setUsername(username);
            hikari.setPassword(password);
            hikari.setMaximumPoolSize(Math.max(2, poolSize));
            hikari.setMinimumIdle(2);
            hikari.setDriverClassName("com.mysql.cj.jdbc.Driver");
            hikari.addDataSourceProperty("cachePrepStmts", "true");
            hikari.addDataSourceProperty("prepStmtCacheSize", "250");
            hikari.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        } else {
            String rel = configManager.main().getString("database.sqlite.file", "data/carorpati.db");
            sqliteFile = new File(plugin.getDataFolder(), rel);
            File parent = sqliteFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new SQLException("Failed to create SQLite directory: " + parent.getAbsolutePath());
            }
            hikari.setJdbcUrl("jdbc:sqlite:" + sqliteFile.getAbsolutePath());
            hikari.setDriverClassName("org.sqlite.JDBC");
            hikari.setMaximumPoolSize(1); // SQLite enforces single writer safely via WAL + pool=1
            hikari.setConnectionInitSql("PRAGMA foreign_keys = ON; PRAGMA journal_mode = WAL; PRAGMA busy_timeout = 5000;");
        }

        hikari.setPoolName("CarorPatiSMP-Pool");
        hikari.setConnectionTimeout(configManager.main().getLong("database.mysql.connection-timeout-ms", 10000L));
        this.dataSource = new HikariDataSource(hikari);

        try (Connection conn = getConnection()) {
            if (type == DatabaseType.SQLITE) {
                try (Statement st = conn.createStatement()) {
                    st.execute("PRAGMA foreign_keys = ON;");
                    st.execute("PRAGMA journal_mode = WAL;");
                    st.execute("PRAGMA synchronous = NORMAL;");
                }
            }
            new MigrationRunner(type, logger).runMigrations(conn);
        }
        logger.info("Connected to " + type + " database and verified schema migrations.");
    }

    public Connection getConnection() throws SQLException {
        if (dataSource == null || dataSource.isClosed()) {
            throw new SQLException("Database pool is not initialized or already closed.");
        }
        return dataSource.getConnection();
    }

    public <R> R inTransaction(SqlConsumer<R> action) throws SQLException {
        try (Connection conn = getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                R result = action.apply(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                try {
                    conn.rollback();
                } catch (SQLException suppressed) {
                    ex.addSuppressed(suppressed);
                }
                throw ex;
            } finally {
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                    // Pool cleans up on close
                }
            }
        }
    }

    public DatabaseType getType() {
        return type;
    }

    public File getSqliteFile() {
        return sqliteFile;
    }

    public boolean isHealthy() {
        if (dataSource == null || dataSource.isClosed()) {
            return false;
        }
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("SELECT 1");
            return true;
        } catch (SQLException ex) {
            return false;
        }
    }

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}
