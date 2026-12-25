package com.carorpati.smp.database;

import com.carorpati.smp.config.ConfigManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Logger;

public final class DatabaseBackupService {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private final JavaPlugin plugin;
    private final ConfigManager configManager;
    private final DatabaseManager databaseManager;
    private final Logger logger;

    public DatabaseBackupService(JavaPlugin plugin, ConfigManager configManager, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.databaseManager = databaseManager;
        this.logger = plugin.getLogger();
    }

    public File createBackup() throws Exception {
        File folder = new File(plugin.getDataFolder(), configManager.main().getString("database.backups.folder", "backups"));
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IOException("Unable to create backups directory: " + folder.getAbsolutePath());
        }
        String stamp = TS.format(Instant.now());

        if (databaseManager.getType() == DatabaseType.SQLITE) {
            File target = new File(folder, "carorpati-" + stamp + ".db");
            try (Connection conn = databaseManager.getConnection();
                 Statement st = conn.createStatement()) {
                // VACUUM INTO creates a consistent hot snapshot even with WAL active
                String escaped = target.getAbsolutePath().replace("'", "''");
                st.execute("VACUUM INTO '" + escaped + "'");
            }
            pruneOldBackups(folder);
            logger.info("Created consistent SQLite backup: " + target.getName());
            return target;
        }

        // For MySQL, record logical snapshot metadata; operators should pair with mysqldump
        File marker = new File(folder, "mysql-checkpoint-" + stamp + ".txt");
        Files.writeString(marker.toPath(),
            "CarorPati SMP MySQL Backup Checkpoint\nTimestamp: " + Instant.now()
                + "\nHost: " + configManager.main().getString("database.mysql.host")
                + "\nDatabase: " + configManager.main().getString("database.mysql.database")
                + "\nRun: mysqldump --single-transaction -u <user> -p <db> > dump-" + stamp + ".sql\n");
        pruneOldBackups(folder);
        return marker;
    }

    public List<File> listBackups() {
        File folder = new File(plugin.getDataFolder(), configManager.main().getString("database.backups.folder", "backups"));
        File[] files = folder.listFiles();
        if (files == null) {
            return List.of();
        }
        return Arrays.stream(files)
            .filter(File::isFile)
            .sorted(Comparator.comparingLong(File::lastModified).reversed())
            .toList();
    }

    public void restoreSqliteBackup(String fileName) throws IOException {
        if (databaseManager.getType() != DatabaseType.SQLITE) {
            throw new IOException("Automated in-place restore is supported for SQLite only. Use mysql CLI for MySQL.");
        }
        if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            throw new IOException("Invalid backup file name.");
        }
        File folder = new File(plugin.getDataFolder(), configManager.main().getString("database.backups.folder", "backups"));
        File backup = new File(folder, fileName);
        if (!backup.exists()) {
            throw new IOException("Backup not found: " + fileName);
        }
        File activeDb = databaseManager.getSqliteFile();
        Path preRestore = activeDb.toPath().resolveSibling("carorpati-pre-restore.db");
        databaseManager.close();
        Files.copy(activeDb.toPath(), preRestore, StandardCopyOption.REPLACE_EXISTING);
        Files.copy(backup.toPath(), activeDb.toPath(), StandardCopyOption.REPLACE_EXISTING);
        logger.warning("Restored SQLite backup " + fileName + ". Restart server immediately to reload pool.");
    }

    private void pruneOldBackups(File folder) {
        int keep = Math.max(3, configManager.main().getInt("database.backups.keep-latest", 14));
        File[] files = folder.listFiles();
        if (files == null || files.length <= keep) {
            return;
        }
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        for (int i = keep; i < files.length; i++) {
            if (!files[i].delete()) {
                logger.warning("Failed to prune old backup: " + files[i].getName());
            }
        }
    }
}
