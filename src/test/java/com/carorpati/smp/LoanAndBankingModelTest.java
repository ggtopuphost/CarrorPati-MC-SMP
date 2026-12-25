package com.carorpati.smp;

import com.carorpati.smp.model.FixedDeposit;
import com.carorpati.smp.model.LoanRecord;
import com.carorpati.smp.model.LoanStatus;
import com.carorpati.smp.util.TextUtil;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LoanAndBankingModelTest {

    @Test
    void fixedDepositMaturityCalculatesAccurately() {
        FixedDeposit fd = new FixedDeposit(1L, UUID.randomUUID(), 10000.0, 0.09, 14, 0L, 14L * 86_400_000L, false);
        assertEquals(10900.0, fd.maturityAmount());
    }

    @Test
    void loanInstallmentDividesTotalDueEvenly() {
        LoanRecord loan = new LoanRecord(1L, UUID.randomUUID(), "Alex", 10000.0, 0.08,
            10800.0, 10800.0, 6, 0, null, 0.0, false, LoanStatus.ACTIVE, 0L, null, 0L);
        assertEquals(1800.0, loan.installmentAmount());
    }

    @Test
    void wealthTierClassifiesMillionairesProperly() {
        assertEquals("Bronze Citizen", TextUtil.wealthTier(500));
        assertEquals("Diamond Tycoon", TextUtil.wealthTier(1_500_000));
        assertEquals("CarorPati", TextUtil.wealthTier(12_000_000));
        assertEquals("Sovereign Billionaire", TextUtil.wealthTier(2_000_000_000));
    }
}
