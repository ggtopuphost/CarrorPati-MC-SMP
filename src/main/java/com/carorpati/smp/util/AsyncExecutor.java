package com.carorpati.smp.util;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Keeps all JDBC I/O off the Paper main thread and marshals Bukkit API calls back synchronously.
 */
public final class AsyncExecutor {
    private final JavaPlugin plugin;
    private final ExecutorService executor;
    private final AtomicInteger pendingTasks = new AtomicInteger(0);

    public AsyncExecutor(JavaPlugin plugin, int threads) {
        this.plugin = plugin;
        AtomicInteger counter = new AtomicInteger(1);
        this.executor = Executors.newFixedThreadPool(Math.max(1, threads), r -> {
            Thread t = new Thread(r, "CarorPati-DB-" + counter.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
    }

    public <T> CompletableFuture<T> supplyAsync(Callable<T> task) {
        pendingTasks.incrementAndGet();
        CompletableFuture<T> future = new CompletableFuture<>();
        executor.execute(() -> {
            try {
                future.complete(task.call());
            } catch (Throwable ex) {
                future.completeExceptionally(ex);
            } finally {
                pendingTasks.decrementAndGet();
            }
        });
        return future;
    }

    public CompletableFuture<Void> runAsync(Runnable task) {
        return supplyAsync(() -> {
            task.run();
            return null;
        });
    }

    public void runMain(Runnable task) {
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    public <T> void supplyThenMain(Callable<T> background, Consumer<T> onMain, Consumer<Throwable> onError) {
        supplyAsync(background).whenComplete((result, err) -> runMain(() -> {
            if (err != null) {
                plugin.getLogger().log(Level.WARNING, "Async operation failed", err);
                if (onError != null) {
                    onError.accept(err);
                }
            } else if (onMain != null) {
                onMain.accept(result);
            }
        }));
    }

    public int pendingCount() {
        return pendingTasks.get();
    }

    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(8, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
