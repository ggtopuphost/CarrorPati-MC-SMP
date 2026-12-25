package com.carorpati.smp.command;

import com.carorpati.smp.gui.GuiManager;
import com.carorpati.smp.model.JobType;
import com.carorpati.smp.service.ServiceRegistry;
import com.carorpati.smp.util.AsyncExecutor;
import com.carorpati.smp.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;

public final class JobsCommand implements CommandExecutor, TabCompleter {
    private final ServiceRegistry services;
    private final GuiManager guis;
    private final AsyncExecutor async;

    public JobsCommand(ServiceRegistry services, GuiManager guis, AsyncExecutor async) {
        this.services = services;
        this.guis = guis;
        this.async = async;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.mini("<red>Player only.")); return true; }
        if (args.length == 0 || "gui".equalsIgnoreCase(args[0])) { guis.openJobs(player); return true; }

        switch (args[0].toLowerCase()) {
            case "join", "leave" -> {
                if (args.length < 2) { player.sendMessage(TextUtil.mini("<yellow>Usage: /cpjobs " + args[0] + " <job>")); return true; }
                JobType type;
                try { type = JobType.valueOf(args[1].toUpperCase()); } catch (IllegalArgumentException e) {
                    player.sendMessage(TextUtil.mini("<red>Invalid job type.")); return true;
                }
                boolean join = "join".equalsIgnoreCase(args[0]);
                async.supplyThenMain(
                    () -> join ? services.jobs().joinJob(player.getUniqueId(), type) : services.jobs().leaveJob(player.getUniqueId(), type),
                    r -> player.sendMessage(TextUtil.mini((r.success() ? "<green>" : "<red>") + r.message())), null
                );
            }
            case "missions" -> async.supplyThenMain(() -> services.jobs().missions(player.getUniqueId()), list -> {
                player.sendMessage(TextUtil.mini("<blue>Active Job Missions:"));
                if (list.isEmpty()) { player.sendMessage(TextUtil.mini("<gray>Join a job to receive daily & weekly missions.")); return; }
                for (var m : list) {
                    player.sendMessage(TextUtil.mini("<gray>[" + m.period() + "] <white>" + m.description()
                        + " <aqua>(" + m.progressCount() + "/" + m.targetCount() + ")"));
                }
            }, null);
            case "top" -> {
                JobType type = args.length >= 2 ? parseJob(args[1]) : JobType.MINER;
                async.supplyThenMain(() -> services.jobs().leaderboard(type), top -> {
                    player.sendMessage(TextUtil.mini("<gold>Top " + type.displayName() + "s:"));
                    int i = 1;
                    for (var p : top) {
                        player.sendMessage(TextUtil.mini("<gray>#" + (i++) + " <white>" + p.uuid() + " <aqua>Lv." + p.level()));
                    }
                }, null);
            }
            default -> guis.openJobs(player);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return List.of("join", "leave", "missions", "top", "gui");
        if (args.length == 2) return Arrays.stream(JobType.values()).map(Enum::name).toList();
        return List.of();
    }

    private static JobType parseJob(String raw) {
        try { return JobType.valueOf(raw.toUpperCase()); } catch (IllegalArgumentException e) { return JobType.MINER; }
    }
}
