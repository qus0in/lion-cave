package net.likelion.spring4aws.app.support;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Ties external side effects (broker publish, object storage cleanup) to the outcome of the current
 * transaction, so they never run for work that is rolled back afterwards.
 * Callbacks are best-effort: a failure is logged and never reaches the caller, because the transaction
 * has already completed by then and can no longer be undone.
 */
@Slf4j
public final class TransactionCallbacks {

    private TransactionCallbacks() {
    }

    /**
     * Runs {@code action} once the current transaction commits, or immediately when none is active.
     */
    public static void afterCommit(String description, Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            runQuietly(description, action);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                runQuietly(description, action);
            }
        });
    }

    /**
     * Runs {@code action} only if the current transaction rolls back. Does nothing when none is active.
     */
    public static void afterRollback(String description, Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    runQuietly(description, action);
                }
            }
        });
    }

    private static void runQuietly(String description, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            log.warn("Post-transaction action failed action={}", description, ex);
        }
    }
}
