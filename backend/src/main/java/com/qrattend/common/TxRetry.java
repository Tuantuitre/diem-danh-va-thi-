package com.qrattend.common;

import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * R4.6 — Tự động thử lại tối đa 3 lần với jitter 10-50ms khi gặp deadlock hoặc lock wait timeout ngắn.
 */
public final class TxRetry {

    private static final int MAX_ATTEMPTS = 3;

    private TxRetry() {
    }

    public static <T> T execute(Supplier<T> action) {
        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return action.get();
            } catch (DeadlockLoserDataAccessException | CannotAcquireLockException e) {
                lastError = e;
                if (attempt == MAX_ATTEMPTS) {
                    throw e;
                }
                sleepBackoff();
            } catch (PessimisticLockingFailureException e) {
                lastError = e;
                if (attempt == MAX_ATTEMPTS) {
                    throw e;
                }
                sleepBackoff();
            }
        }
        throw lastError;
    }

    public static void run(Runnable action) {
        execute(() -> {
            action.run();
            return null;
        });
    }

    private static void sleepBackoff() {
        try {
            long delayMs = ThreadLocalRandom.current().nextLong(10, 51);
            Thread.sleep(delayMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
