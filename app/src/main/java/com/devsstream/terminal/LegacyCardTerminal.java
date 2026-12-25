package com.devsstream.terminal;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class LegacyCardTerminal {
    public interface Callback {
        void onApproved(String authCode);
        void onDeclined(String reason);
    }

    private final Map<String, String> status = new ConcurrentHashMap<>();
    private final Map<String, Integer> attempts = new ConcurrentHashMap<>();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();

    public void charge(long amountPoisha, String ref, Callback cb) {
        attempts.merge(ref, 1, Integer::sum);
        long tail = (amountPoisha / 100) % 100;
        if (tail == 13) {
            status.put(ref, "DECLINED");
            worker.schedule(() -> cb.onDeclined("INSUFFICIENT_FUNDS"), 1, TimeUnit.SECONDS);
            return;
        }
        String authCode = "AUTH-" + Math.abs(ref.hashCode() % 100000);
        status.put(ref, "APPROVED");
        if (tail == 77) return;
        worker.schedule(() -> cb.onApproved(authCode), 2, TimeUnit.SECONDS);
        if (tail == 55) worker.schedule(() -> cb.onApproved(authCode), 3, TimeUnit.SECONDS);
    }

    public String queryStatus(String ref) {
        return status.getOrDefault(ref, "NOT_FOUND");
    }

    public int attempts(String ref) {
        return attempts.getOrDefault(ref, 0);
    }
}
