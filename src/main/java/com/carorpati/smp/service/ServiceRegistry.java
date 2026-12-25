package com.carorpati.smp.service;

import com.carorpati.smp.auction.AuctionService;
import com.carorpati.smp.banking.BankingService;
import com.carorpati.smp.business.BusinessService;
import com.carorpati.smp.database.DatabaseBackupService;
import com.carorpati.smp.economy.EconomyService;
import com.carorpati.smp.event.EconomyEventService;
import com.carorpati.smp.jobs.JobService;
import com.carorpati.smp.loans.LoanService;
import com.carorpati.smp.market.MarketService;
import com.carorpati.smp.npc.NpcService;
import com.carorpati.smp.repository.AuditRepository;
import com.carorpati.smp.statue.StatueService;

public record ServiceRegistry(
    EconomyService economy,
    BankingService banking,
    BusinessService businesses,
    AuctionService auctions,
    JobService jobs,
    MarketService market,
    LoanService loans,
    NpcService npcs,
    StatueService statues,
    EconomyEventService events,
    DatabaseBackupService backups,
    AuditRepository audit
) {}
