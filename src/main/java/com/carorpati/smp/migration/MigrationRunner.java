package com.carorpati.smp.migration;

import com.carorpati.smp.database.DatabaseType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.logging.Logger;

public final class MigrationRunner {
    private final DatabaseType type;
    private final Logger logger;

    public MigrationRunner(DatabaseType type, Logger logger) {
        this.type = type;
        this.logger = logger;
    }

    public void runMigrations(Connection conn) throws SQLException {
        ensureHistoryTable(conn);
        for (Migration migration : migrations()) {
            if (isApplied(conn, migration.version())) {
                continue;
            }
            logger.info("Applying DB migration V" + migration.version() + ": " + migration.description());
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                migration.apply(conn, type);
                try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO cp_schema_migrations (version, description, applied_at) VALUES (?, ?, ?)")) {
                    ps.setInt(1, migration.version());
                    ps.setString(2, migration.description());
                    ps.setLong(3, System.currentTimeMillis());
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw new SQLException("Migration V" + migration.version() + " failed: " + ex.getMessage(), ex);
            } finally {
                conn.setAutoCommit(prevAuto);
            }
        }
    }

    private void ensureHistoryTable(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS cp_schema_migrations (
                    version INT PRIMARY KEY,
                    description VARCHAR(255) NOT NULL,
                    applied_at BIGINT NOT NULL
                )
                """);
        }
    }

    private boolean isApplied(Connection conn, int version) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "SELECT 1 FROM cp_schema_migrations WHERE version = ?")) {
            ps.setInt(1, version);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private List<Migration> migrations() {
        return List.of(
            new V1CoreSchema(),
            new V2CommerceSchema(),
            new V3WorldAndEventsSchema()
        );
    }

    private static String autoInc(DatabaseType type) {
        return type == DatabaseType.SQLITE
            ? "INTEGER PRIMARY KEY AUTOINCREMENT"
            : "BIGINT PRIMARY KEY AUTO_INCREMENT";
    }

    private static String blobType(DatabaseType type) {
        return type == DatabaseType.SQLITE ? "BLOB" : "LONGBLOB";
    }

    private static final class V1CoreSchema implements Migration {
        @Override public int version() { return 1; }
        @Override public String description() { return "Core economy, bank, transactions, audit, and jobs schema"; }

        @Override
        public void apply(Connection conn, DatabaseType type) throws SQLException {
            String pk = autoInc(type);
            try (Statement st = conn.createStatement()) {
                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_accounts (
                        uuid CHAR(36) PRIMARY KEY,
                        username VARCHAR(32) NOT NULL,
                        cash DOUBLE NOT NULL DEFAULT 0,
                        bank DOUBLE NOT NULL DEFAULT 0,
                        gems DOUBLE NOT NULL DEFAULT 0,
                        tokens DOUBLE NOT NULL DEFAULT 0,
                        credit_score INT NOT NULL DEFAULT 650,
                        prestige_level INT NOT NULL DEFAULT 0,
                        daily_transferred DOUBLE NOT NULL DEFAULT 0,
                        transfer_reset_day BIGINT NOT NULL DEFAULT 0,
                        last_daily_claim BIGINT NOT NULL DEFAULT 0,
                        last_weekly_claim BIGINT NOT NULL DEFAULT 0,
                        updated_at BIGINT NOT NULL,
                        CHECK (cash >= 0),
                        CHECK (bank >= 0),
                        CHECK (gems >= 0),
                        CHECK (tokens >= 0)
                    )
                    """);
                st.execute("CREATE INDEX IF NOT EXISTS idx_accounts_wealth ON cp_accounts (cash, bank)");

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_bank_security (
                        uuid CHAR(36) PRIMARY KEY,
                        branch_id VARCHAR(64) NOT NULL DEFAULT 'central',
                        pin_hash VARCHAR(255),
                        pin_salt VARCHAR(64),
                        failed_attempts INT NOT NULL DEFAULT 0,
                        locked_until BIGINT NOT NULL DEFAULT 0,
                        frozen BOOLEAN NOT NULL DEFAULT FALSE,
                        last_interest_day BIGINT NOT NULL DEFAULT 0,
                        safe_box_data %s,
                        FOREIGN KEY (uuid) REFERENCES cp_accounts(uuid)
                    )
                    """.formatted(blobType(type)));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_fixed_deposits (
                        id %s,
                        owner_uuid CHAR(36) NOT NULL,
                        principal DOUBLE NOT NULL,
                        rate DOUBLE NOT NULL,
                        term_days INT NOT NULL,
                        created_at BIGINT NOT NULL,
                        matures_at BIGINT NOT NULL,
                        claimed BOOLEAN NOT NULL DEFAULT FALSE,
                        FOREIGN KEY (owner_uuid) REFERENCES cp_accounts(uuid)
                    )
                    """.formatted(pk));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_transactions (
                        tx_id VARCHAR(64) PRIMARY KEY,
                        idempotency_key VARCHAR(96) UNIQUE,
                        sender_uuid CHAR(36),
                        receiver_uuid CHAR(36),
                        currency VARCHAR(32) NOT NULL,
                        amount DOUBLE NOT NULL,
                        fee DOUBLE NOT NULL DEFAULT 0,
                        tax DOUBLE NOT NULL DEFAULT 0,
                        tx_type VARCHAR(48) NOT NULL,
                        reference_id VARCHAR(96),
                        note VARCHAR(255),
                        created_at BIGINT NOT NULL
                    )
                    """);
                st.execute("CREATE INDEX IF NOT EXISTS idx_tx_sender ON cp_transactions (sender_uuid, created_at)");
                st.execute("CREATE INDEX IF NOT EXISTS idx_tx_receiver ON cp_transactions (receiver_uuid, created_at)");

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_audit_logs (
                        id %s,
                        actor_uuid CHAR(36),
                        actor_name VARCHAR(64) NOT NULL,
                        action VARCHAR(64) NOT NULL,
                        target VARCHAR(96),
                        details TEXT NOT NULL,
                        created_at BIGINT NOT NULL
                    )
                    """.formatted(pk));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_player_jobs (
                        uuid CHAR(36) NOT NULL,
                        job_type VARCHAR(32) NOT NULL,
                        active BOOLEAN NOT NULL DEFAULT TRUE,
                        level INT NOT NULL DEFAULT 1,
                        xp DOUBLE NOT NULL DEFAULT 0,
                        total_earned DOUBLE NOT NULL DEFAULT 0,
                        total_actions BIGINT NOT NULL DEFAULT 0,
                        last_switched_at BIGINT NOT NULL DEFAULT 0,
                        PRIMARY KEY (uuid, job_type),
                        FOREIGN KEY (uuid) REFERENCES cp_accounts(uuid)
                    )
                    """);

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_job_missions (
                        id %s,
                        uuid CHAR(36) NOT NULL,
                        job_type VARCHAR(32) NOT NULL,
                        period VARCHAR(16) NOT NULL,
                        description VARCHAR(180) NOT NULL,
                        target_count INT NOT NULL,
                        progress_count INT NOT NULL DEFAULT 0,
                        reward_money DOUBLE NOT NULL,
                        reward_xp DOUBLE NOT NULL,
                        claimed BOOLEAN NOT NULL DEFAULT FALSE,
                        expires_at BIGINT NOT NULL,
                        FOREIGN KEY (uuid) REFERENCES cp_accounts(uuid)
                    )
                    """.formatted(pk));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_achievements (
                        uuid CHAR(36) NOT NULL,
                        achievement_id VARCHAR(64) NOT NULL,
                        unlocked_at BIGINT NOT NULL,
                        PRIMARY KEY (uuid, achievement_id),
                        FOREIGN KEY (uuid) REFERENCES cp_accounts(uuid)
                    )
                    """);
            }
        }
    }

    private static final class V2CommerceSchema implements Migration {
        @Override public int version() { return 2; }
        @Override public String description() { return "Businesses, auctions, escrow, dynamic market, and loans schema"; }

        @Override
        public void apply(Connection conn, DatabaseType type) throws SQLException {
            String pk = autoInc(type);
            String blob = blobType(type);
            try (Statement st = conn.createStatement()) {
                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_businesses (
                        id %s,
                        name VARCHAR(64) UNIQUE NOT NULL,
                        category VARCHAR(32) NOT NULL,
                        owner_uuid CHAR(36) NOT NULL,
                        level INT NOT NULL DEFAULT 1,
                        reputation INT NOT NULL DEFAULT 100,
                        balance DOUBLE NOT NULL DEFAULT 0,
                        total_revenue DOUBLE NOT NULL DEFAULT 0,
                        total_expenses DOUBLE NOT NULL DEFAULT 0,
                        tax_paid DOUBLE NOT NULL DEFAULT 0,
                        last_payroll_at BIGINT NOT NULL DEFAULT 0,
                        created_at BIGINT NOT NULL,
                        CHECK (balance >= 0)
                    )
                    """.formatted(pk));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_business_employees (
                        business_id BIGINT NOT NULL,
                        employee_uuid CHAR(36) NOT NULL,
                        employee_name VARCHAR(32) NOT NULL,
                        rank_name VARCHAR(24) NOT NULL,
                        salary DOUBLE NOT NULL DEFAULT 0,
                        last_paid_at BIGINT NOT NULL DEFAULT 0,
                        hired_at BIGINT NOT NULL,
                        PRIMARY KEY (business_id, employee_uuid),
                        FOREIGN KEY (business_id) REFERENCES cp_businesses(id) ON DELETE CASCADE
                    )
                    """);

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_business_products (
                        id %s,
                        business_id BIGINT NOT NULL,
                        item_data %s NOT NULL,
                        item_label VARCHAR(128) NOT NULL,
                        unit_price DOUBLE NOT NULL,
                        stock_qty INT NOT NULL DEFAULT 0,
                        sold_qty INT NOT NULL DEFAULT 0,
                        CHECK (stock_qty >= 0),
                        CHECK (unit_price > 0),
                        FOREIGN KEY (business_id) REFERENCES cp_businesses(id) ON DELETE CASCADE
                    )
                    """.formatted(pk, blob));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_business_sales (
                        id %s,
                        business_id BIGINT NOT NULL,
                        buyer_uuid CHAR(36) NOT NULL,
                        product_id BIGINT NOT NULL,
                        quantity INT NOT NULL,
                        gross_amount DOUBLE NOT NULL,
                        tax_amount DOUBLE NOT NULL,
                        created_at BIGINT NOT NULL
                    )
                    """.formatted(pk));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_auctions (
                        id %s,
                        seller_uuid CHAR(36) NOT NULL,
                        seller_name VARCHAR(32) NOT NULL,
                        category VARCHAR(32) NOT NULL,
                        item_label VARCHAR(128) NOT NULL,
                        item_data %s NOT NULL,
                        starting_bid DOUBLE NOT NULL,
                        current_bid DOUBLE NOT NULL DEFAULT 0,
                        buy_now_price DOUBLE NOT NULL DEFAULT 0,
                        highest_bidder_uuid CHAR(36),
                        highest_bidder_name VARCHAR(32),
                        status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
                        created_at BIGINT NOT NULL,
                        expires_at BIGINT NOT NULL,
                        settled_at BIGINT
                    )
                    """.formatted(pk, blob));
                st.execute("CREATE INDEX IF NOT EXISTS idx_auctions_status_expiry ON cp_auctions (status, expires_at)");

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_auction_bids (
                        id %s,
                        auction_id BIGINT NOT NULL,
                        bidder_uuid CHAR(36) NOT NULL,
                        bidder_name VARCHAR(32) NOT NULL,
                        amount DOUBLE NOT NULL,
                        refunded BOOLEAN NOT NULL DEFAULT FALSE,
                        created_at BIGINT NOT NULL,
                        FOREIGN KEY (auction_id) REFERENCES cp_auctions(id) ON DELETE CASCADE
                    )
                    """.formatted(pk));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_delivery_queue (
                        id %s,
                        player_uuid CHAR(36) NOT NULL,
                        source VARCHAR(48) NOT NULL,
                        item_label VARCHAR(128) NOT NULL,
                        item_data %s NOT NULL,
                        claimed BOOLEAN NOT NULL DEFAULT FALSE,
                        created_at BIGINT NOT NULL
                    )
                    """.formatted(pk, blob));
                st.execute("CREATE INDEX IF NOT EXISTS idx_delivery_player ON cp_delivery_queue (player_uuid, claimed)");

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_pending_refunds (
                        id %s,
                        idempotency_key VARCHAR(96) UNIQUE NOT NULL,
                        player_uuid CHAR(36) NOT NULL,
                        amount DOUBLE NOT NULL,
                        reason VARCHAR(160) NOT NULL,
                        processed BOOLEAN NOT NULL DEFAULT FALSE,
                        created_at BIGINT NOT NULL
                    )
                    """.formatted(pk));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_market_items (
                        material VARCHAR(64) PRIMARY KEY,
                        category VARCHAR(32) NOT NULL,
                        base_price DOUBLE NOT NULL,
                        current_price DOUBLE NOT NULL,
                        min_price DOUBLE NOT NULL,
                        max_price DOUBLE NOT NULL,
                        supply DOUBLE NOT NULL DEFAULT 100,
                        demand DOUBLE NOT NULL DEFAULT 100,
                        stock BIGINT NOT NULL DEFAULT 500,
                        volume_24h BIGINT NOT NULL DEFAULT 0,
                        admin_override DOUBLE,
                        updated_at BIGINT NOT NULL
                    )
                    """);

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_market_history (
                        id %s,
                        material VARCHAR(64) NOT NULL,
                        price DOUBLE NOT NULL,
                        supply DOUBLE NOT NULL,
                        demand DOUBLE NOT NULL,
                        recorded_at BIGINT NOT NULL,
                        FOREIGN KEY (material) REFERENCES cp_market_items(material) ON DELETE CASCADE
                    )
                    """.formatted(pk));
                st.execute("CREATE INDEX IF NOT EXISTS idx_market_hist ON cp_market_history (material, recorded_at)");

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_loans (
                        id %s,
                        borrower_uuid CHAR(36) NOT NULL,
                        borrower_name VARCHAR(32) NOT NULL,
                        principal DOUBLE NOT NULL,
                        interest_rate DOUBLE NOT NULL,
                        total_due DOUBLE NOT NULL,
                        remaining_balance DOUBLE NOT NULL,
                        installments_total INT NOT NULL,
                        installments_paid INT NOT NULL DEFAULT 0,
                        collateral_data %s,
                        collateral_value DOUBLE NOT NULL DEFAULT 0,
                        collateral_locked BOOLEAN NOT NULL DEFAULT FALSE,
                        status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
                        next_due_at BIGINT NOT NULL,
                        last_processed_key VARCHAR(96),
                        created_at BIGINT NOT NULL,
                        CHECK (remaining_balance >= 0)
                    )
                    """.formatted(pk, blob));
            }
        }
    }

    private static final class V3WorldAndEventsSchema implements Migration {
        @Override public int version() { return 3; }
        @Override public String description() { return "NPCs, statues, economy events, properties, guild treasury, and insurance schema"; }

        @Override
        public void apply(Connection conn, DatabaseType type) throws SQLException {
            String pk = autoInc(type);
            try (Statement st = conn.createStatement()) {
                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_npcs (
                        npc_id VARCHAR(64) PRIMARY KEY,
                        npc_type VARCHAR(32) NOT NULL,
                        display_name VARCHAR(128) NOT NULL,
                        world_name VARCHAR(64) NOT NULL,
                        x DOUBLE NOT NULL,
                        y DOUBLE NOT NULL,
                        z DOUBLE NOT NULL,
                        yaw REAL NOT NULL DEFAULT 0,
                        pitch REAL NOT NULL DEFAULT 0,
                        skin_name VARCHAR(64),
                        action_command VARCHAR(160) NOT NULL,
                        entity_uuid CHAR(36),
                        created_at BIGINT NOT NULL
                    )
                    """);

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_statues (
                        statue_id VARCHAR(64) PRIMARY KEY,
                        rank_position INT NOT NULL,
                        world_name VARCHAR(64) NOT NULL,
                        x DOUBLE NOT NULL,
                        y DOUBLE NOT NULL,
                        z DOUBLE NOT NULL,
                        yaw REAL NOT NULL DEFAULT 0,
                        current_player_uuid CHAR(36),
                        current_player_name VARCHAR(32),
                        current_wealth DOUBLE NOT NULL DEFAULT 0,
                        hologram_uuid CHAR(36),
                        updated_at BIGINT NOT NULL
                    )
                    """);

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_economy_events (
                        id %s,
                        event_type VARCHAR(40) NOT NULL,
                        title VARCHAR(128) NOT NULL,
                        multiplier DOUBLE NOT NULL DEFAULT 1.0,
                        active BOOLEAN NOT NULL DEFAULT TRUE,
                        started_at BIGINT NOT NULL,
                        ends_at BIGINT NOT NULL,
                        metadata_json TEXT
                    )
                    """.formatted(pk));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_properties (
                        id %s,
                        plot_name VARCHAR(64) UNIQUE NOT NULL,
                        world_name VARCHAR(64) NOT NULL,
                        x INT NOT NULL,
                        y INT NOT NULL,
                        z INT NOT NULL,
                        owner_uuid CHAR(36),
                        tenant_uuid CHAR(36),
                        purchase_price DOUBLE NOT NULL,
                        weekly_rent DOUBLE NOT NULL DEFAULT 0,
                        rent_due_at BIGINT NOT NULL DEFAULT 0
                    )
                    """.formatted(pk));

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_guild_treasuries (
                        guild_id VARCHAR(64) PRIMARY KEY,
                        guild_name VARCHAR(64) UNIQUE NOT NULL,
                        leader_uuid CHAR(36) NOT NULL,
                        balance DOUBLE NOT NULL DEFAULT 0,
                        tax_rate_percent DOUBLE NOT NULL DEFAULT 5.0,
                        created_at BIGINT NOT NULL,
                        CHECK (balance >= 0)
                    )
                    """);

                st.execute("""
                    CREATE TABLE IF NOT EXISTS cp_insurance_policies (
                        id %s,
                        player_uuid CHAR(36) NOT NULL,
                        policy_type VARCHAR(32) NOT NULL,
                        coverage_amount DOUBLE NOT NULL,
                        premium_paid DOUBLE NOT NULL,
                        active BOOLEAN NOT NULL DEFAULT TRUE,
                        expires_at BIGINT NOT NULL
                    )
                    """.formatted(pk));
            }
        }
    }
}
