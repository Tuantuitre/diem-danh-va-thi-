package com.qrattend.ratelimit;

import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * R2.4 — Rate limit in-memory theo IP và mã/token, có cơ chế khoá luỹ tiến 1 -> 3 -> 5 -> 10 phút.
 */
@Service
@RequiredArgsConstructor
public class RateLimitService {

    private final AppProperties appProperties;

    private static final int[] LOCK_MINUTES_STEPS = {1, 3, 5, 10};

    private static class Bucket {
        long windowStartMs = System.currentTimeMillis();
        final AtomicInteger count = new AtomicInteger(0);
        final AtomicInteger failCount = new AtomicInteger(0);
        int strikeLevel = 0;
        volatile long lockedUntilMs = 0;
    }

    private final ConcurrentHashMap<String, Bucket> ipBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Bucket> codeBuckets = new ConcurrentHashMap<>();

    public void checkResolveAllowed(String clientIp, String code) {
        int ipLimit = appProperties.getRateLimit().getResolvePerIpPerMin();
        int codeLimit = appProperties.getRateLimit().getResolvePerCodePerMin();
        checkBucket(ipBuckets, "resolve:ip:" + normalize(clientIp), ipLimit);
        if (code != null && !code.isBlank()) {
            checkBucket(codeBuckets, "resolve:code:" + normalize(code), codeLimit);
        }
    }

    public void checkCheckInAllowed(String clientIp, String key) {
        int ipLimit = appProperties.getRateLimit().getCheckinPerIpPerMin();
        checkBucket(ipBuckets, "checkin:ip:" + normalize(clientIp), ipLimit);
        if (key != null && !key.isBlank()) {
            checkBucket(codeBuckets, "checkin:key:" + normalize(key), ipLimit * 2);
        }
    }

    public void checkResultLookupAllowed(String clientIp) {
        int ipLimit = appProperties.getRateLimit().getCheckinPerIpPerMin();
        checkBucket(ipBuckets, "result:ip:" + normalize(clientIp), ipLimit);
    }

    public void recordFailure(String clientIp, String key) {
        int failThreshold = appProperties.getRateLimit().getFailThresholdBeforeLock();
        recordBucketFailure(ipBuckets, "fail:ip:" + normalize(clientIp), failThreshold);
        if (key != null && !key.isBlank()) {
            recordBucketFailure(codeBuckets, "fail:key:" + normalize(key), failThreshold * 2);
        }
    }

    public void recordSuccess(String clientIp) {
        Bucket b = ipBuckets.get("fail:ip:" + normalize(clientIp));
        if (b != null) {
            b.failCount.set(0);
        }
    }

    public void clearAll() {
        ipBuckets.clear();
        codeBuckets.clear();
    }

    private void checkBucket(ConcurrentHashMap<String, Bucket> map, String key, int maxPerMinute) {
        long now = System.currentTimeMillis();
        // Check failure lock first if checking IP
        if (key.contains(":ip:")) {
            String ipPart = key.substring(key.indexOf(":ip:") + 4);
            Bucket failBucket = ipBuckets.get("fail:ip:" + ipPart);
            if (failBucket != null && failBucket.lockedUntilMs > now) {
                int retryAfter = (int) Math.max(1L, (failBucket.lockedUntilMs - now + 999) / 1000);
                throw new AppException(
                        ErrorCode.RATE_LIMITED,
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Thao tác sai quá nhiều lần. Vui lòng thử lại sau " + retryAfter + " giây.",
                        null,
                        retryAfter
                );
            }
        }

        Bucket bucket = map.computeIfAbsent(key, k -> new Bucket());
        synchronized (bucket) {
            if (bucket.lockedUntilMs > now) {
                int retryAfter = (int) Math.max(1L, (bucket.lockedUntilMs - now + 999) / 1000);
                throw new AppException(
                        ErrorCode.RATE_LIMITED,
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Quá nhiều yêu cầu trong thời gian ngắn. Vui lòng thử lại sau " + retryAfter + " giây.",
                        null,
                        retryAfter
                );
            }
            if (now - bucket.windowStartMs >= 60_000L) {
                bucket.windowStartMs = now;
                bucket.count.set(0);
            }
            int current = bucket.count.incrementAndGet();
            if (current > Math.max(1, maxPerMinute)) {
                int retryAfter = (int) Math.max(1L, (bucket.windowStartMs + 60_000L - now + 999) / 1000);
                throw new AppException(
                        ErrorCode.RATE_LIMITED,
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Quá nhiều yêu cầu trong thời gian ngắn. Vui lòng thử lại sau " + retryAfter + " giây.",
                        null,
                        retryAfter
                );
            }
        }
    }

    private void recordBucketFailure(ConcurrentHashMap<String, Bucket> map, String key, int threshold) {
        long now = System.currentTimeMillis();
        Bucket bucket = map.computeIfAbsent(key, k -> new Bucket());
        synchronized (bucket) {
            if (now - bucket.windowStartMs >= 60_000L) {
                bucket.windowStartMs = now;
                bucket.failCount.set(0);
            }
            int fails = bucket.failCount.incrementAndGet();
            if (fails >= Math.max(1, threshold)) {
                int stepIdx = Math.min(bucket.strikeLevel, LOCK_MINUTES_STEPS.length - 1);
                int lockMinutes = LOCK_MINUTES_STEPS[stepIdx];
                bucket.strikeLevel = Math.min(bucket.strikeLevel + 1, LOCK_MINUTES_STEPS.length - 1);
                bucket.lockedUntilMs = now + lockMinutes * 60_000L;
                bucket.failCount.set(0);
            }
        }
    }

    private String normalize(String s) {
        return s == null ? "unknown" : s.trim().toLowerCase();
    }
}
