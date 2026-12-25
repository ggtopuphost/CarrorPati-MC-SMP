package com.carorpati.smp.auction;

import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.model.AuctionBid;
import com.carorpati.smp.model.AuctionListing;
import com.carorpati.smp.model.AuctionStatus;
import com.carorpati.smp.model.DeliveryItem;
import com.carorpati.smp.model.TransactionRecord;
import com.carorpati.smp.repository.AccountRepository;
import com.carorpati.smp.repository.AuctionRepository;
import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.service.ServiceResult;
import com.carorpati.smp.util.TextUtil;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class AuctionService {
    private final DatabaseManager db;
    private final ConfigManager config;
    private final AccountRepository accounts;
    private final AuctionRepository auctions;

    public AuctionService(DatabaseManager db, ConfigManager config, AccountRepository accounts, AuctionRepository auctions) {
        this.db = db;
        this.config = config;
        this.accounts = accounts;
        this.auctions = auctions;
    }

    public ServiceResult<AuctionListing> createListing(UUID sellerUuid, String sellerName, String category,
                                                       String itemLabel, byte[] itemData, double startBid,
                                                       double buyNow, int durationHours) {
        double start = InputValidator.roundMoney(startBid);
        double bn = buyNow > 0 ? InputValidator.roundMoney(buyNow) : 0.0;
        if (start <= 0) return ServiceResult.fail("Starting bid must be positive.");
        if (bn > 0 && bn < start) return ServiceResult.fail("Buy-Now price cannot be below starting bid.");

        int minH = config.main().getInt("auction.min-duration-hours", 1);
        int maxH = config.main().getInt("auction.max-duration-hours", 168);
        int hours = Math.max(minH, Math.min(maxH, durationHours));
        int maxListings = config.main().getInt("auction.max-active-listings-per-player", 15);
        double feePct = config.main().getDouble("auction.listing-fee-percent", 2.0);
        double listingFee = InputValidator.roundMoney(start * (feePct / 100.0));

        long now = System.currentTimeMillis();
        long expires = now + hours * 3_600_000L;
        try {
            return db.inTransaction(conn -> {
                if (auctions.countActiveBySeller(conn, sellerUuid) >= maxListings) {
                    return ServiceResult.fail("Maximum active listings reached (" + maxListings + ").");
                }
                if (listingFee > 0 && !accounts.atomicDebit(conn, sellerUuid, "cash", listingFee)) {
                    return ServiceResult.fail("Listing fee required: " + TextUtil.formatMoney(listingFee));
                }
                AuctionListing draft = new AuctionListing(
                    0L, sellerUuid, sellerName, category, InputValidator.sanitizeLabel(itemLabel, 120),
                    itemData, start, 0.0, bn, null, null, AuctionStatus.ACTIVE, now, expires, null
                );
                long id = auctions.createListing(conn, draft);
                AuctionListing saved = new AuctionListing(
                    id, sellerUuid, sellerName, category, draft.itemLabel(), itemData,
                    start, 0.0, bn, null, null, AuctionStatus.ACTIVE, now, expires, null
                );
                return ServiceResult.ok("Listing #" + id + " created (Fee: " + TextUtil.formatMoney(listingFee) + ")", saved);
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Failed to create listing: " + ex.getMessage());
        }
    }

    public ServiceResult<AuctionListing> placeBid(UUID bidderUuid, String bidderName, long auctionId, double rawAmount) {
        double amount = InputValidator.roundMoney(rawAmount);
        double incPct = config.main().getDouble("auction.min-bid-increment-percent", 5.0);
        double maxBal = config.main().getDouble("economy.max-balance", 1e12);
        try {
            return db.inTransaction(conn -> {
                Optional<AuctionListing> opt = auctions.findById(conn, auctionId);
                if (opt.isEmpty()) return ServiceResult.fail("Auction not found.");
                AuctionListing a = opt.get();
                if (a.status() != AuctionStatus.ACTIVE || a.expiresAt() <= System.currentTimeMillis()) {
                    return ServiceResult.fail("This auction is no longer active.");
                }
                if (a.sellerUuid().equals(bidderUuid)) {
                    return ServiceResult.fail("You cannot bid on your own auction.");
                }
                double minRequired = a.currentBid() <= 0
                    ? a.startingBid()
                    : InputValidator.roundMoney(a.currentBid() * (1.0 + incPct / 100.0));
                if (amount < minRequired) {
                    return ServiceResult.fail("Minimum valid bid is " + TextUtil.formatMoney(minRequired));
                }
                if (!accounts.atomicDebit(conn, bidderUuid, "cash", amount)) {
                    return ServiceResult.fail("Insufficient funds to reserve escrow bid.");
                }
                if (!auctions.atomicUpdateBid(conn, auctionId, amount, bidderUuid, bidderName)) {
                    throw new IllegalStateException("Another bid was placed concurrently; try again.");
                }
                auctions.insertBid(conn, auctionId, bidderUuid, bidderName, amount);

                // Refund previous highest bidder idempotently via escrow refund ledger
                if (a.highestBidderUuid() != null && a.currentBid() > 0) {
                    String refundKey = "ah-outbid-" + auctionId + "-" + a.highestBidderUuid() + "-" + a.currentBid();
                    if (auctions.insertPendingRefundIdempotent(conn, refundKey, a.highestBidderUuid(), a.currentBid(), "Outbid on AH #" + auctionId)) {
                        accounts.atomicCredit(conn, a.highestBidderUuid(), "cash", a.currentBid(), maxBal);
                        accounts.insertTransaction(conn, new TransactionRecord(
                            UUID.randomUUID().toString(), refundKey, null, a.highestBidderUuid(), "cash",
                            a.currentBid(), 0, 0, "AUCTION_REFUND", String.valueOf(auctionId), "Outbid refund", System.currentTimeMillis()
                        ));
                    }
                }
                return ServiceResult.ok("Bid placed at " + TextUtil.formatMoney(amount), auctions.findById(conn, auctionId).orElse(a));
            });
        } catch (Exception ex) {
            return ServiceResult.fail("Bid rejected: " + ex.getMessage());
        }
    }

    public ServiceResult<AuctionListing> buyNow(UUID buyerUuid, long auctionId) {
        double taxPct = config.main().getDouble("auction.sale-tax-percent", 3.5);
        double maxBal = config.main().getDouble("economy.max-balance", 1e12);
        try {
            return db.inTransaction(conn -> {
                AuctionListing a = auctions.findById(conn, auctionId).orElse(null);
                if (a == null || a.status() != AuctionStatus.ACTIVE) return ServiceResult.fail("Auction unavailable.");
                if (a.buyNowPrice() <= 0) return ServiceResult.fail("This auction does not support Buy Now.");
                if (a.sellerUuid().equals(buyerUuid)) return ServiceResult.fail("You cannot buy your own auction.");
                if (!auctions.atomicTransitionStatus(conn, auctionId, AuctionStatus.ACTIVE, AuctionStatus.SOLD)) {
                    return ServiceResult.fail("Auction already settled.");
                }
                if (!accounts.atomicDebit(conn, buyerUuid, "cash", a.buyNowPrice())) {
                    throw new IllegalStateException("Insufficient funds for Buy Now (" + TextUtil.formatMoney(a.buyNowPrice()) + ").");
                }
                if (a.highestBidderUuid() != null && a.currentBid() > 0) {
                    String refKey = "ah-bn-refund-" + auctionId + "-" + a.highestBidderUuid();
                    if (auctions.insertPendingRefundIdempotent(conn, refKey, a.highestBidderUuid(), a.currentBid(), "Auction sold via Buy Now")) {
                        accounts.atomicCredit(conn, a.highestBidderUuid(), "cash", a.currentBid(), maxBal);
                    }
                }
                double tax = InputValidator.roundMoney(a.buyNowPrice() * (taxPct / 100.0));
                double sellerPayout = InputValidator.roundMoney(a.buyNowPrice() - tax);
                accounts.atomicCredit(conn, a.sellerUuid(), "cash", sellerPayout, maxBal);
                auctions.enqueueDelivery(conn, buyerUuid, "AUCTION_BUY_NOW", a.itemLabel(), a.itemData());
                accounts.insertTransaction(conn, new TransactionRecord(
                    UUID.randomUUID().toString(), "ah-settle-bn-" + auctionId,
                    buyerUuid, a.sellerUuid(), "cash", sellerPayout, 0, tax,
                    "AUCTION_SALE", String.valueOf(auctionId), a.itemLabel(), System.currentTimeMillis()
                ));
                return ServiceResult.ok("Purchased! Claim your item with /ah claim", a);
            });
        } catch (Exception ex) {
            return ServiceResult.fail("Buy Now failed: " + ex.getMessage());
        }
    }

    public ServiceResult<Void> cancelListing(UUID actor, boolean isAdmin, long auctionId) {
        double maxBal = config.main().getDouble("economy.max-balance", 1e12);
        try {
            return db.inTransaction(conn -> {
                AuctionListing a = auctions.findById(conn, auctionId).orElse(null);
                if (a == null || a.status() != AuctionStatus.ACTIVE) return ServiceResult.fail("Auction is not active.");
                if (!isAdmin && !a.sellerUuid().equals(actor)) return ServiceResult.fail("Not authorized to cancel.");
                if (!isAdmin && a.highestBidderUuid() != null) return ServiceResult.fail("Cannot cancel after bids have been placed.");
                if (!auctions.atomicTransitionStatus(conn, auctionId, AuctionStatus.ACTIVE, AuctionStatus.CANCELLED)) {
                    return ServiceResult.fail("Auction already settled.");
                }
                if (a.highestBidderUuid() != null && a.currentBid() > 0) {
                    String key = "ah-cancel-refund-" + auctionId;
                    if (auctions.insertPendingRefundIdempotent(conn, key, a.highestBidderUuid(), a.currentBid(), "Admin cancelled auction")) {
                        accounts.atomicCredit(conn, a.highestBidderUuid(), "cash", a.currentBid(), maxBal);
                    }
                }
                auctions.enqueueDelivery(conn, a.sellerUuid(), "AUCTION_CANCEL", a.itemLabel(), a.itemData());
                return ServiceResult.ok("Auction cancelled. Item queued for seller delivery.");
            });
        } catch (SQLException ex) {
            return ServiceResult.fail("Cancel failed: " + ex.getMessage());
        }
    }

    public int settleExpiredAuctions() throws SQLException {
        long now = System.currentTimeMillis();
        double taxPct = config.main().getDouble("auction.sale-tax-percent", 3.5);
        double maxBal = config.main().getDouble("economy.max-balance", 1e12);
        List<AuctionListing> expired;
        try (var conn = db.getConnection()) {
            expired = auctions.findExpiredActive(conn, now);
        }
        int settled = 0;
        for (AuctionListing a : expired) {
            Boolean done = db.inTransaction(conn -> {
                AuctionStatus target = a.highestBidderUuid() != null ? AuctionStatus.SOLD : AuctionStatus.EXPIRED;
                if (!auctions.atomicTransitionStatus(conn, a.id(), AuctionStatus.ACTIVE, target)) {
                    return false;
                }
                if (target == AuctionStatus.SOLD) {
                    double tax = InputValidator.roundMoney(a.currentBid() * (taxPct / 100.0));
                    double payout = InputValidator.roundMoney(a.currentBid() - tax);
                    accounts.atomicCredit(conn, a.sellerUuid(), "cash", payout, maxBal);
                    auctions.enqueueDelivery(conn, a.highestBidderUuid(), "AUCTION_WIN", a.itemLabel(), a.itemData());
                    accounts.insertTransaction(conn, new TransactionRecord(
                        UUID.randomUUID().toString(), "ah-expire-settle-" + a.id(),
                        a.highestBidderUuid(), a.sellerUuid(), "cash", payout, 0, tax,
                        "AUCTION_SETTLED", String.valueOf(a.id()), a.itemLabel(), now
                    ));
                } else {
                    auctions.enqueueDelivery(conn, a.sellerUuid(), "AUCTION_EXPIRED", a.itemLabel(), a.itemData());
                }
                return true;
            });
            if (Boolean.TRUE.equals(done)) settled++;
        }
        return settled;
    }

    public List<AuctionListing> browse(String search, int page, int size) throws SQLException {
        int offset = Math.max(0, (page - 1) * size);
        try (var conn = db.getConnection()) {
            return auctions.activeListings(conn, search, size, offset);
        }
    }

    public List<AuctionBid> history(UUID playerUuid) throws SQLException {
        try (var conn = db.getConnection()) {
            return auctions.historyForPlayer(conn, playerUuid, 25);
        }
    }

    public List<DeliveryItem> unclaimedDeliveries(UUID playerUuid) throws SQLException {
        try (var conn = db.getConnection()) {
            return auctions.unclaimedDeliveries(conn, playerUuid);
        }
    }

    public boolean claimDeliveryRecord(long deliveryId) throws SQLException {
        return db.inTransaction(conn -> auctions.markDeliveryClaimed(conn, deliveryId));
    }

    public int countActive() throws SQLException {
        try (var conn = db.getConnection()) {
            return auctions.countActive(conn);
        }
    }
}
