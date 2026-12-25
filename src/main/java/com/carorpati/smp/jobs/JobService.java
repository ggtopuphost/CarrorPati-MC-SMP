package com.carorpati.smp.jobs;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.model.JobMission;
import com.carorpati.smp.model.JobType;
import com.carorpati.smp.model.PlayerJobProfile;
import com.carorpati.smp.repository.AccountRepository;
import com.carorpati.smp.repository.JobRepository;
import com.carorpati.smp.security.AntiExploitTracker;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.service.ServiceResult;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JobService {
    private final DatabaseManager db;
    private final ConfigManager config;
    private final AccountRepository accounts;
    private final JobRepository jobs;
    private final AntiExploitTracker tracker;

    public JobService(DatabaseManager db, ConfigManager config, AccountRepository accounts,
                      JobRepository jobs, AntiExploitTracker tracker) {
        this.db = db;
        this.config = config;
        this.accounts = accounts;
        this.jobs = jobs;
        this.tracker = tracker;
    }

    public double xpRequiredForLevel(int level) {
        double base = config.jobs().getDouble("xp-base", 120.0);
        double exp = config.jobs().getDouble("xp-exponent", 1.38);
        return Math.round(base * Math.pow(Math.max(1, level), exp) * 10.0) / 10.0;
    }

    public ServiceResult<PlayerJobProfile> joinJob(UUID uuid, JobType type) {
        int maxActive = config.jobs().getInt("max-active-jobs", 3);
        long cooldownMs = config.jobs().getLong("switch-cooldown-minutes", 30L) * 60_000L;
        long now = System.currentTimeMillis();
        try {
            return db.inTransaction(conn -> {
                Optional<PlayerJobProfile> opt = jobs.find(conn, uuid, type);
                if (opt.isPresent() && opt.get().active()) {
                    return ServiceResult.fail("You are already employed as " + type.displayName() + ".");
                }
                if (jobs.countActiveJobs(conn, uuid) >= maxActive) {
                    return ServiceResult.fail("Maximum active jobs reached (" + maxActive + ").");
                }
                if (opt.isPresent() && now - opt.get().lastSwitchedAt() < cooldownMs) {
                    return ServiceResult.fail("Job switch cooldown is still active.");
                }
                PlayerJobProfile next = opt
                    .map(p -> new PlayerJobProfile(uuid, type, true, p.level(), p.xp(), p.totalEarned(), p.totalActions(), now))
                    .orElseGet(() -> new PlayerJobProfile(uuid, type, true, 1, 0.0, 0.0, 0L, now));
                jobs.upsertProfile(conn, next);
                ensureMissions(conn, uuid, type, now);
                return ServiceResult.ok("Joined " + type.displayName(), next);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to join job: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> leaveJob(UUID uuid, JobType type) {
        try {
            return db.inTransaction(conn -> {
                Optional<PlayerJobProfile> opt = jobs.find(conn, uuid, type);
                if (opt.isEmpty() || !opt.get().active()) {
                    return ServiceResult.fail("You are not currently in " + type.displayName() + ".");
                }
                PlayerJobProfile p = opt.get();
                jobs.upsertProfile(conn, new PlayerJobProfile(
                    uuid, type, false, p.level(), p.xp(), p.totalEarned(), p.totalActions(), System.currentTimeMillis()
                ));
                return ServiceResult.ok("Left " + type.displayName() + ". Your level & XP are saved.");
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to leave job: " + ex.getMessage());
        }
    }

    public Optional<RewardOutcome> rewardAction(UUID uuid, JobType type, double multiplier) {
        int afkSec = config.jobs().getInt("anti-exploit.afk-idle-seconds", 120);
        long cooldownMs = config.jobs().getLong("anti-exploit.action-cooldown-ms", 250L);
        double maxXpPerMin = config.jobs().getDouble("anti-exploit.max-xp-per-minute", 600.0);

        if (tracker.isAfk(uuid, afkSec) || !tracker.checkCooldown(uuid, cooldownMs)) {
            return Optional.empty();
        }
        String key = "jobs." + type.name();
        double basePay = config.jobs().getDouble(key + ".base-pay", 4.0) * multiplier;
        double baseXp = config.jobs().getDouble(key + ".base-xp", 8.0) * multiplier;
        if (!tracker.allowXpGrant(uuid, baseXp, maxXpPerMin)) {
            return Optional.empty();
        }
        int maxLevel = config.jobs().getInt("max-level", 100);
        try {
            return Optional.ofNullable(db.inTransaction(conn -> {
                Optional<PlayerJobProfile> opt = jobs.find(conn, uuid, type);
                if (opt.isEmpty() || !opt.get().active()) return null;
                PlayerJobProfile p = opt.get();
                double pay = InputValidator.roundMoney(basePay * (1.0 + p.level() * 0.015));
                double xp = p.xp() + baseXp;
                int level = p.level();
                boolean leveledUp = false;
                double levelBonus = 0.0;
                while (level < maxLevel && xp >= xpRequiredForLevel(level)) {
                    xp -= xpRequiredForLevel(level);
                    level++;
                    leveledUp = true;
                    levelBonus += InputValidator.roundMoney(level * 250.0);
                }
                double totalCredit = InputValidator.roundMoney(pay + levelBonus);
                accounts.atomicCredit(conn, uuid, "cash", totalCredit, 1e12);
                jobs.upsertProfile(conn, new PlayerJobProfile(
                    uuid, type, true, level, xp, p.totalEarned() + totalCredit, p.totalActions() + 1, p.lastSwitchedAt()
                ));
                for (JobMission m : jobs.activeMissions(conn, uuid, System.currentTimeMillis())) {
                    if (m.jobType() == type) {
                        jobs.incrementMissionProgress(conn, m.id(), 1);
                    }
                }
                return new RewardOutcome(type, pay, baseXp, level, leveledUp, levelBonus);
            }));
        } catch (SQLException ex) {
            return Optional.empty();
        }
    }

    public ServiceResult<Double> claimMission(UUID uuid, long missionId) {
        try {
            return db.inTransaction(conn -> {
                if (!jobs.markMissionClaimed(conn, missionId)) {
                    return ServiceResult.fail("Mission not complete or already claimed.");
                }
                for (JobMission m : jobs.activeMissions(conn, uuid, 0L)) {
                    if (m.id() == missionId) {
                        accounts.atomicCredit(conn, uuid, "cash", m.rewardMoney(), 1e12);
                        return ServiceResult.ok("Mission reward claimed!", m.rewardMoney());
                    }
                }
                return ServiceResult.ok("Mission marked claimed.", 0.0);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Claim failed: " + ex.getMessage());
        }
    }

    private void ensureMissions(java.sql.Connection conn, UUID uuid, JobType type, long now) throws SQLException {
        boolean hasDaily = jobs.activeMissions(conn, uuid, now).stream()
            .anyMatch(m -> m.jobType() == type && "DAILY".equals(m.period()));
        if (!hasDaily) {
            jobs.createMission(conn, new JobMission(
                0L, uuid, type, "DAILY", "Complete 40 " + type.displayName() + " actions",
                40, 0, 1200.0, 220.0, false, now + 86_400_000L
            ));
        }
        boolean hasWeekly = jobs.activeMissions(conn, uuid, now).stream()
            .anyMatch(m -> m.jobType() == type && "WEEKLY".equals(m.period()));
        if (!hasWeekly) {
            jobs.createMission(conn, new JobMission(
                0L, uuid, type, "WEEKLY", "Complete 250 " + type.displayName() + " actions",
                250, 0, 7500.0, 1400.0, false, now + 7L * 86_400_000L
            ));
        }
    }

    public List<PlayerJobProfile> playerJobs(UUID uuid) throws SQLException {
        try (var conn = db.getConnection()) {
            return jobs.findAllForPlayer(conn, uuid);
        }
    }

    public List<PlayerJobProfile> leaderboard(JobType type) throws SQLException {
        try (var conn = db.getConnection()) {
            return jobs.leaderboard(conn, type, 10);
        }
    }

    public List<JobMission> missions(UUID uuid) throws SQLException {
        try (var conn = db.getConnection()) {
            return jobs.activeMissions(conn, uuid, System.currentTimeMillis());
        }
    }

    public record RewardOutcome(JobType type, double pay, double xp, int level, boolean leveledUp, double levelBonus) {}
}
