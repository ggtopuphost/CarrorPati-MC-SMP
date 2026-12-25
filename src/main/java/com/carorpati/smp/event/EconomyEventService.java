package com.carorpati.smp.event;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.market.MarketService;
import com.carorpati.smp.model.EconomyEvent;
import com.carorpati.smp.model.EventType;
import com.carorpati.smp.model.GuildTreasury;
import com.carorpati.smp.model.InsurancePolicy;
import com.carorpati.smp.model.PropertyPlot;
import com.carorpati.smp.repository.AccountRepository;
import com.carorpati.smp.repository.EventRepository;
import com.carorpati.smp.service.ServiceResult;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

public final class EconomyEventService {
    private final DatabaseManager db;
    private final ConfigManager config;
    private final EventRepository events;
    private final AccountRepository accounts;
    private final MarketService market;

    public EconomyEventService(DatabaseManager db, ConfigManager config, EventRepository events,
                               AccountRepository accounts, MarketService market) {
        this.db = db;
        this.config = config;
        this.events = events;
        this.accounts = accounts;
        this.market = market;
    }

    public ServiceResult<EconomyEvent> startEvent(EventType type, String title, double multiplier, int durationHours) {
        long now = System.currentTimeMillis();
        long endsAt = now + Math.max(1, durationHours) * 3_600_000L;
        try {
            EconomyEvent draft = new EconomyEvent(0L, type, title, multiplier, true, now, endsAt, "{}");
            long id = db.inTransaction(conn -> events.createEvent(conn, draft));
            if (type == EventType.MARKET_CRASH) {
                market.triggerCrash(config.main().getDouble("events.market-crash-severity", 0.35));
            }
            return ServiceResult.ok("Started event: " + title,
                new EconomyEvent(id, type, title, multiplier, true, now, endsAt, "{}"));
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to start event: " + ex.getMessage());
        }
    }

    public double activeJobMultiplier() {
        try (var conn = db.getConnection()) {
            double mult = 1.0;
            for (EconomyEvent e : events.activeEvents(conn, System.currentTimeMillis())) {
                if (e.eventType() == EventType.MONEY_PRINTER || e.eventType() == EventType.JOB_COMPETITION) {
                    mult *= Math.max(1.0, e.multiplier());
                }
            }
            return Math.min(4.0, mult);
        } catch (SQLException ex) {
            return 1.0;
        }
    }

    public void cleanupExpired() throws SQLException {
        db.inTransaction(conn -> {
            events.deactivateExpired(conn, System.currentTimeMillis());
            return null;
        });
    }

    public List<EconomyEvent> activeEvents() throws SQLException {
        try (var conn = db.getConnection()) {
            return events.activeEvents(conn, System.currentTimeMillis());
        }
    }

    public ServiceResult<Void> buyInsurance(UUID playerUuid, String policyType, double coverage, int days) {
        double premium = Math.round(coverage * 0.04 * 100.0) / 100.0;
        long expiresAt = System.currentTimeMillis() + Math.max(1, days) * 86_400_000L;
        try {
            return db.inTransaction(conn -> {
                if (!accounts.atomicDebit(conn, playerUuid, "cash", premium)) {
                    return ServiceResult.fail("Insufficient funds for insurance premium.");
                }
                events.createInsurance(conn, new InsurancePolicy(0L, playerUuid, policyType, coverage, premium, true, expiresAt));
                return ServiceResult.ok("Insurance policy activated for " + days + " days.");
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Insurance error: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> createGuild(String guildId, String name, UUID leader, double taxRate) {
        try {
            db.inTransaction(conn -> {
                events.createGuildTreasury(conn, new GuildTreasury(guildId, name, leader, 0.0, taxRate, System.currentTimeMillis()));
                return null;
            });
            return ServiceResult.ok("Guild treasury created for " + name);
        } catch (SQLException ex) {
            return ServiceResult.fail("Guild creation failed: " + ex.getMessage());
        }
    }

    public List<PropertyPlot> listProperties() throws SQLException {
        try (var conn = db.getConnection()) {
            return events.listProperties(conn);
        }
    }
}
