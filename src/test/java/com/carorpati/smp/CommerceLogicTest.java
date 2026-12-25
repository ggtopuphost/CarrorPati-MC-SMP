package com.carorpati.smp;

import com.carorpati.smp.model.Business;
import com.carorpati.smp.model.BusinessCategory;
import com.carorpati.smp.model.BusinessRank;
import com.carorpati.smp.model.MarketItem;
import com.carorpati.smp.security.AntiExploitTracker;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CommerceLogicTest {

    @Test
    void marketItemSpreadAndOverrideWorkDeterministically() {
        MarketItem item = new MarketItem("DIAMOND", "MINERALS", 250.0, 300.0, 80.0, 900.0, 80, 120, 400, 10, null, 0L);
        assertEquals(300.0, item.effectiveBuyPrice());
        assertEquals(282.0, item.effectiveSellPrice(0.06));

        MarketItem overridden = new MarketItem("DIAMOND", "MINERALS", 250.0, 300.0, 80.0, 900.0, 80, 120, 400, 10, 500.0, 0L);
        assertEquals(500.0, overridden.effectiveBuyPrice());
        assertEquals(470.0, overridden.effectiveSellPrice(0.06));
    }

    @Test
    void businessProfitAndEmployeeRankMatrixMatchPolicy() {
        Business b = new Business(1L, "Royal Mine", BusinessCategory.MINING_COMPANY, UUID.randomUUID(),
            2, 120, 5000, 12000, 3000, 240, 0L, 0L);
        assertEquals(8760.0, b.netProfit());

        assertFalse(BusinessRank.TRAINEE.canRestock());
        assertTrue(BusinessRank.CLERK.canRestock());
        assertFalse(BusinessRank.CLERK.canSetPrice());
        assertTrue(BusinessRank.SUPERVISOR.canSetPrice());
        assertTrue(BusinessRank.MANAGER.canManageStaff());
        assertTrue(BusinessRank.MANAGER.canWithdraw());
    }

    @Test
    void antiExploitBlocksPlacedBreakCycleAndXpBurst() {
        AntiExploitTracker tracker = new AntiExploitTracker(1000);
        UUID p = UUID.randomUUID();
        tracker.recordBlockPlaced("world", 10, 64, 20);
        assertTrue(tracker.wasRecentlyPlaced("world", 10, 64, 20));
        assertFalse(tracker.wasRecentlyPlaced("world", 10, 64, 20));

        assertTrue(tracker.allowXpGrant(p, 300.0, 600.0));
        assertTrue(tracker.allowXpGrant(p, 300.0, 600.0));
        assertFalse(tracker.allowXpGrant(p, 1.0, 600.0));
    }
}
