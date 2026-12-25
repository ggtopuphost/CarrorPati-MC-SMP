package com.carorpati.smp;

import com.carorpati.smp.auction.AuctionService;
import com.carorpati.smp.banking.BankingService;
import com.carorpati.smp.business.BusinessService;
import com.carorpati.smp.command.*;
import com.carorpati.smp.config.ConfigManager;
import com.carorpati.smp.config.MessageManager;
import com.carorpati.smp.database.DatabaseBackupService;
import com.carorpati.smp.database.DatabaseManager;
import com.carorpati.smp.economy.EconomyService;
import com.carorpati.smp.event.EconomyEventService;
import com.carorpati.smp.gui.GuiManager;
import com.carorpati.smp.integration.IntegrationManager;
import com.carorpati.smp.jobs.JobService;
import com.carorpati.smp.listener.*;
import com.carorpati.smp.loans.LoanService;
import com.carorpati.smp.market.MarketService;
import com.carorpati.smp.npc.NpcService;
import com.carorpati.smp.repository.*;
import com.carorpati.smp.scheduler.SchedulerManager;
import com.carorpati.smp.security.AntiExploitTracker;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.statue.StatueService;
import com.carorpati.smp.util.AsyncExecutor;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

public final class CarorPatiSMP extends JavaPlugin {
    private ConfigManager configManager;
    private MessageManager messageManager;
    private DatabaseManager databaseManager;
    private AsyncExecutor asyncExecutor;
    private AntiExploitTracker antiExploitTracker;
    private ServiceRegistry services;
    private GuiManager guiManager;
    private IntegrationManager integrationManager;
    private SchedulerManager schedulerManager;

    @Override
    public void onEnable() {
        long start = System.currentTimeMillis();
        try {
            this.configManager = new ConfigManager(this);
            this.configManager.loadAll();
            this.messageManager = new MessageManager(configManager);

            int workers = configManager.main().getInt("performance.async-worker-threads", 4);
            this.asyncExecutor = new AsyncExecutor(this, workers);
            this.antiExploitTracker = new AntiExploitTracker(
                configManager.jobs().getInt("anti-exploit.placed-block-tracking-limit", 15000)
            );

            this.databaseManager = new DatabaseManager(this, configManager);
            this.databaseManager.initialize();

            AccountRepository accountRepo = new AccountRepository();
            BankRepository bankRepo = new BankRepository();
            BusinessRepository businessRepo = new BusinessRepository();
            AuctionRepository auctionRepo = new AuctionRepository();
            JobRepository jobRepo = new JobRepository();
            MarketRepository marketRepo = new MarketRepository();
            LoanRepository loanRepo = new LoanRepository();
            NpcRepository npcRepo = new NpcRepository();
            StatueRepository statueRepo = new StatueRepository();
            EventRepository eventRepo = new EventRepository();
            AuditRepository auditRepo = new AuditRepository();

            EconomyService economyService = new EconomyService(databaseManager, configManager, accountRepo, auditRepo);
            BankingService bankingService = new BankingService(this, databaseManager, configManager, accountRepo, bankRepo, auditRepo);
            BusinessService businessService = new BusinessService(databaseManager, configManager, accountRepo, businessRepo, auctionRepo, auditRepo);
            AuctionService auctionService = new AuctionService(databaseManager, configManager, accountRepo, auctionRepo);
            JobService jobService = new JobService(databaseManager, configManager, accountRepo, jobRepo, antiExploitTracker);
            MarketService marketService = new MarketService(databaseManager, configManager, accountRepo, marketRepo);
            LoanService loanService = new LoanService(databaseManager, configManager, accountRepo, loanRepo, auctionRepo, auditRepo);
            NpcService npcService = new NpcService(this, databaseManager, npcRepo);
            StatueService statueService = new StatueService(this, databaseManager, configManager, accountRepo, statueRepo);
            EconomyEventService eventService = new EconomyEventService(databaseManager, configManager, eventRepo, accountRepo, marketService);
            DatabaseBackupService backupService = new DatabaseBackupService(this, configManager, databaseManager);

            this.services = new ServiceRegistry(
                economyService, bankingService, businessService, auctionService,
                jobService, marketService, loanService, npcService, statueService,
                eventService, backupService, auditRepo
            );

            marketService.seedConfiguredItems();
            npcService.loadCacheFromDb();

            this.guiManager = new GuiManager(configManager, services, asyncExecutor);
            this.integrationManager = new IntegrationManager(this, configManager);
            this.integrationManager.detectAll();

            registerCommands();
            registerListeners();

            this.schedulerManager = new SchedulerManager(this, configManager, services, asyncExecutor);
            this.schedulerManager.startAll();

            // Defer NPC restoration until worlds are loaded
            getServer().getScheduler().runTask(this, () -> npcService.restoreInLoadedChunks());

            getLogger().info("CarorPati SMP v" + getPluginMeta().getVersion() + " enabled in "
                + (System.currentTimeMillis() - start) + "ms on Java " + Runtime.version().feature());
        } catch (Exception ex) {
            getLogger().log(Level.SEVERE, "Fatal error initializing CarorPati SMP! Disabling plugin.", ex);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (schedulerManager != null) {
            schedulerManager.stopAll();
        }
        if (asyncExecutor != null) {
            asyncExecutor.shutdown();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        getLogger().info("CarorPati SMP disabled cleanly.");
    }

    private void registerCommands() {
        bind("money", new EconomyCommand(services, asyncExecutor, messageManager));
        bind("balance", new EconomyCommand(services, asyncExecutor, messageManager));
        bind("pay", new PayCommand(services, configManager, asyncExecutor));
        bind("baltop", new BaltopCommand(services, asyncExecutor));
        bind("bank", new BankCommand(services, guiManager, asyncExecutor));
        bind("transactions", new TransactionsCommand(services, asyncExecutor));
        bind("cpstats", new StatsCommand(services, asyncExecutor));
        bind("cpmenu", new MenuCommand(guiManager));
        bind("cpbusiness", new BusinessCommand(services, guiManager, asyncExecutor));
        bind("cpauction", new AuctionCommand(services, guiManager, asyncExecutor));
        bind("cpjobs", new JobsCommand(services, guiManager, asyncExecutor));
        bind("cpmarket", new MarketCommand(services, guiManager, asyncExecutor));
        bind("cploan", new LoanCommand(services, guiManager, asyncExecutor));
        bind("cpadmin", new AdminCommand(guiManager));
        bind("cpreload", new ReloadCommand(configManager, integrationManager));
        bind("cpbackup", new BackupCommand(services, asyncExecutor));
        bind("cpdebug", new DebugCommand(databaseManager, asyncExecutor, integrationManager, services));
    }

    private void bind(String name, CommandExecutor executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) {
            getLogger().warning("Command /" + name + " missing from plugin.yml!");
            return;
        }
        cmd.setExecutor(executor);
        if (executor instanceof TabCompleter completer) {
            cmd.setTabCompleter(completer);
        }
    }

    private void registerListeners() {
        var pm = getServer().getPluginManager();
        pm.registerEvents(new PlayerLifecycleListener(services, asyncExecutor, antiExploitTracker), this);
        pm.registerEvents(new GuiClickListener(), this);
        pm.registerEvents(new JobActivityListener(services, asyncExecutor, antiExploitTracker), this);
        pm.registerEvents(new NpcInteractListener(services, guiManager), this);
        pm.registerEvents(new ChunkRestoreListener(services), this);
    }

    public ConfigManager configManager() { return configManager; }
    public DatabaseManager database() { return databaseManager; }
    public ServiceRegistry services() { return services; }
    public AsyncExecutor async() { return asyncExecutor; }
    public GuiManager guis() { return guiManager; }
    public IntegrationManager integrations() { return integrationManager; }
}
