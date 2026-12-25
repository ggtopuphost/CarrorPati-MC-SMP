package com.carorpati.smp.market;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.model.MarketItem;
import com.carorpati.smp.model.MarketPricePoint;
import com.carorpati.smp.model.TransactionRecord;
import com.carorpati.smp.repository.AccountRepository;
import com.carorpati.smp.repository.MarketRepository;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.service.ServiceResult;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.configuration.ConfigurationSection;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Deterministic supply-demand pricing engine (no RNG pricing).
 * P_next = clamp(P_base * (demand / supply)^elasticity, P_min, P_max)
 */
public final class MarketService {
    private final DatabaseManager db;
    private final ConfigManager config;
    private final AccountRepository accounts;
    private final MarketRepository market;

    public MarketService(DatabaseManager db, ConfigManager config, AccountRepository accounts, MarketRepository market) {
        this.db = db;
        this.config = config;
        this.accounts = accounts;
        this.market = market;
    }

    public void seedConfiguredItems() throws SQLException {
        ConfigurationSection section = config.market().getConfigurationSection("items");
        if (section == null) return;
        long now = System.currentTimeMillis();
        db.inTransaction(conn -> {
            for (String mat : section.getKeys(false)) {
                ConfigurationSection s = section.getConfigurationSection(mat);
                if (s == null) continue;
                double base = s.getDouble("base-price", 10.0);
                double min = s.getDouble("min-price", base * 0.35);
                double max = s.getDouble("max-price", base * 3.5);
                long stock = s.getLong("initial-stock", 500L);
                String cat = s.getString("category", "GENERAL");
                market.seedItemIfAbsent(conn, new MarketItem(
                    mat.toUpperCase(), cat, base, base, min, max, 100.0, 100.0, stock, 0L, null, now
                ));
            }
            return null;
        });
    }

    public double calculatePrice(double basePrice, double minPrice, double maxPrice, double supply, double demand, double elasticity) {
        double safeSupply = Math.max(1.0, supply);
        double safeDemand = Math.max(1.0, demand);
        double ratio = safeDemand / safeSupply;
        double raw = basePrice * Math.pow(ratio, elasticity);
        return InputValidator.roundMoney(Math.max(minPrice, Math.min(maxPrice, raw)));
    }

    public ServiceResult<TradeQuote> buy(UUID buyer, String material, int qty) {
        if (qty <= 0 || qty > 2304) return ServiceResult.fail("Quantity must be between 1 and 2304.");
        double elasticity = config.market().getDouble("algorithm.elasticity", 0.45);
        try {
            return db.inTransaction(conn -> {
                Optional<MarketItem> opt = market.find(conn, material);
                if (opt.isEmpty()) return ServiceResult.fail("Item is not traded on the dynamic market.");
                MarketItem item = opt.get();
                if (item.stock() < qty) return ServiceResult.fail("Insufficient market stock (" + item.stock() + " available).");
                double unit = item.effectiveBuyPrice();
                double total = InputValidator.roundMoney(unit * qty);
                if (!accounts.atomicDebit(conn, buyer, "cash", total)) {
                    return ServiceResult.fail("Insufficient funds. Required: " + TextUtil.formatMoney(total));
                }
                double newDemand = item.demand() + qty * 0.65;
                double newSupply = Math.max(10.0, item.supply() - qty * 0.35);
                double nextPrice = calculatePrice(item.basePrice(), item.minPrice(), item.maxPrice(), newSupply, newDemand, elasticity);
                market.updateItemState(conn, item.material(), nextPrice, newSupply, newDemand, item.stock() - qty, qty);
                market.appendHistory(conn, item.material(), nextPrice, newSupply, newDemand);
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), null, buyer, null, "cash", total, 0, 0,
                    "MARKET_BUY", item.material(), qty + "x @ " + unit, System.currentTimeMillis()
                ));
                return ServiceResult.ok("Bought " + qty + "x " + item.material(), new TradeQuote(item.material(), qty, unit, total, nextPrice));
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Market buy failed: " + ex.getMessage());
        }
    }

    public ServiceResult<TradeQuote> sell(UUID seller, String material, int qty) {
        if (qty <= 0 || qty > 2304) return ServiceResult.fail("Quantity must be between 1 and 2304.");
        double elasticity = config.market().getDouble("algorithm.elasticity", 0.45);
        double spread = config.market().getDouble("algorithm.spread-percent", 0.06);
        try {
            return db.inTransaction(conn -> {
                Optional<MarketItem> opt = market.find(conn, material);
                if (opt.isEmpty()) return ServiceResult.fail("Item is not traded on the dynamic market.");
                MarketItem item = opt.get();
                double unit = item.effectiveSellPrice(spread);
                double total = InputValidator.roundMoney(unit * qty);
                accounts.atomicCredit(conn, seller, "cash", total, 1e12);
                double newSupply = item.supply() + qty * 0.70;
                double newDemand = Math.max(10.0, item.demand() - qty * 0.25);
                double nextPrice = calculatePrice(item.basePrice(), item.minPrice(), item.maxPrice(), newSupply, newDemand, elasticity);
                market.updateItemState(conn, item.material(), nextPrice, newSupply, newDemand, item.stock() + qty, qty);
                market.appendHistory(conn, item.material(), nextPrice, newSupply, newDemand);
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), null, null, seller, "cash", total, 0, 0,
                    "MARKET_SELL", item.material(), qty + "x @ " + unit, System.currentTimeMillis()
                ));
                return ServiceResult.ok("Sold " + qty + "x " + item.material(), new TradeQuote(item.material(), qty, unit, total, nextPrice));
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Market sell failed: " + ex.getMessage());
        }
    }

    public void runRebalanceCycle() throws SQLException {
        double reversion = config.market().getDouble("algorithm.mean-reversion-rate", 0.04);
        double elasticity = config.market().getDouble("algorithm.elasticity", 0.45);
        db.inTransaction(conn -> {
            for (MarketItem item : market.findAll(conn)) {
                double s = item.supply() + (100.0 - item.supply()) * reversion;
                double d = item.demand() + (100.0 - item.demand()) * reversion;
                double p = calculatePrice(item.basePrice(), item.minPrice(), item.maxPrice(), s, d, elasticity);
                market.updateItemState(conn, item.material(), p, s, d, item.stock(), 0);
                market.appendHistory(conn, item.material(), p, s, d);
            }
            return null;
        });
    }

    public void triggerCrash(double severity) throws SQLException {
        double clamped = Math.max(0.1, Math.min(0.75, severity));
        double elasticity = config.market().getDouble("algorithm.elasticity", 0.45);
        db.inTransaction(conn -> {
            for (MarketItem item : market.findAll(conn)) {
                double s = item.supply() * (1.0 + clamped * 2.0);
                double d = Math.max(10.0, item.demand() * (1.0 - clamped));
                double p = calculatePrice(item.basePrice(), item.minPrice(), item.maxPrice(), s, d, elasticity);
                market.updateItemState(conn, item.material(), p, s, d, item.stock(), 0);
                market.appendHistory(conn, item.material(), p, s, d);
            }
            return null;
        });
    }

    public void setAdminOverride(String material, Double price) throws SQLException {
        db.inTransaction(conn -> {
            market.setAdminOverride(conn, material, price);
            return null;
        });
    }

    public List<MarketItem> allItems() throws SQLException {
        try (var conn = db.getConnection()) {
            return market.findAll(conn);
        }
    }

    public Optional<MarketItem> getItem(String material) throws SQLException {
        try (var conn = db.getConnection()) {
            return market.find(conn, material);
        }
    }

    public List<MarketPricePoint> history(String material, int limit) throws SQLException {
        try (var conn = db.getConnection()) {
            return market.recentHistory(conn, material, limit);
        }
    }

    public long totalVolume() throws SQLException {
        try (var conn = db.getConnection()) {
            return market.totalVolume(conn);
        }
    }

    public record TradeQuote(String material, int quantity, double unitPrice, double total, double updatedMarketPrice) {}
}
