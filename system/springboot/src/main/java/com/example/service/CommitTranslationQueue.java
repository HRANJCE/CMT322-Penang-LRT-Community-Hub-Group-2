package com.example.service;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.LinkedHashSet;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Wake a bounded, single-threaded worker only AFTER the original transaction commits.
 * The periodic database scan recovers work after restarts, queue overflow or failed callbacks. */
final class CommitTranslationQueue<T> implements AutoCloseable {
    private final ScheduledExecutorService executor;
    private final LinkedHashSet<T> urgent = new LinkedHashSet<>();
    private final AtomicBoolean scheduled = new AtomicBoolean();
    private final Consumer<T> work;
    private final Runnable scan;
    CommitTranslationQueue(String name, Consumer<T> work, Runnable scan) {
        this.work=work; this.scan=scan;
        executor=Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t=new Thread(r,name); t.setDaemon(true); return t;
        });
        executor.scheduleWithFixedDelay(() -> {
            if (!drainOne()) scan.run();
            schedule();
        },2,8,TimeUnit.SECONDS);
    }
    void afterCommit(T id) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { enqueue(id); }
            });
        } else enqueue(id);
    }
    private void enqueue(T id) {
        synchronized (urgent) {
            if (urgent.size()<256) urgent.add(id);
        }
        schedule();
    }
    private void schedule() {
        synchronized (urgent) {
            if (urgent.isEmpty() || executor.isShutdown() || !scheduled.compareAndSet(false,true)) return;
        }
        try { executor.execute(() -> {
            try { drainOne(); }
            finally { scheduled.set(false); schedule(); }
        }); } catch (RejectedExecutionException ignored) { scheduled.set(false); }
    }
    private boolean drainOne() {
        T id;
        synchronized (urgent) {
            if (urgent.isEmpty()) return false;
            var iterator=urgent.iterator(); id=iterator.next(); iterator.remove();
        }
        work.accept(id);
        return true;
    }
    @Override public void close() { executor.shutdownNow(); }
}
