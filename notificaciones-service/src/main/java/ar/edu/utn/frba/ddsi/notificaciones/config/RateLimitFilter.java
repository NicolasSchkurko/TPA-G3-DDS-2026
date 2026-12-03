package ar.edu.utn.frba.ddsi.notificaciones.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Limita las solicitudes HTTP por dirección de origen con un bucket de tokens en memoria. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_CLIENTS = 10_000;
    private static final long IDLE_MILLIS = 10 * 60 * 1000L;
    private static final String HEALTH_PREFIX = "/actuator/health";

    private final boolean enabled;
    private final int limit;
    private final long windowMillis;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final AtomicLong requestsSeen = new AtomicLong();
    private final Counter rejectedByLimit;
    private final Counter rejectedByCapacity;

    public RateLimitFilter(@Value("${RATE_LIMIT_ENABLED:true}") boolean enabled,
                           @Value("${RATE_LIMIT_REQUESTS:120}") int limit,
                           @Value("${RATE_LIMIT_WINDOW_SECONDS:60}") long windowSeconds,
                           MeterRegistry meterRegistry,
                           @Value("${spring.application.name:unknown}") String serviceName) {
        this.enabled = enabled;
        this.limit = Math.max(1, limit);
        this.windowMillis = Math.max(1, windowSeconds) * 1000L;
        this.rejectedByLimit = meterRegistry.counter("tpa.http.rate_limit.rejected",
                "service", serviceName, "reason", "limit");
        this.rejectedByCapacity = meterRegistry.counter("tpa.http.rate_limit.rejected",
                "service", serviceName, "reason", "client_capacity");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || request.getRequestURI().startsWith(HEALTH_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long now = System.currentTimeMillis();
        if (requestsSeen.incrementAndGet() % 1024 == 0) {
            buckets.entrySet().removeIf(entry -> now - entry.getValue().lastSeen() > IDLE_MILLIS);
        }

        String client = request.getRemoteAddr();
        Bucket bucket = buckets.get(client);
        if (bucket == null && buckets.size() >= MAX_CLIENTS) {
            response.setHeader("Retry-After", "60");
            reject(response, rejectedByCapacity);
            return;
        }
        if (bucket == null) {
            bucket = buckets.computeIfAbsent(client, ignored -> new Bucket(limit, now));
        }

        long retryAfter = bucket.acquire(now, limit, windowMillis);
        if (retryAfter > 0) {
            response.setHeader("Retry-After", Long.toString(Math.max(1, (retryAfter + 999) / 1000)));
            reject(response, rejectedByLimit);
            return;
        }
        response.setHeader("RateLimit-Limit", Integer.toString(limit));
        response.setHeader("RateLimit-Remaining", Integer.toString(bucket.remaining()));
        filterChain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, Counter counter) throws IOException {
        counter.increment();
        response.setStatus(429);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"Se superó el límite de solicitudes. Reintentá más tarde.\"}");
    }

    private static final class Bucket {
        private double tokens;
        private long updatedAt;
        private volatile long lastSeen;

        private Bucket(int capacity, long now) {
            this.tokens = capacity;
            this.updatedAt = now;
            this.lastSeen = now;
        }

        private synchronized long acquire(long now, int capacity, long windowMillis) {
            double refillPerMs = (double) capacity / windowMillis;
            tokens = Math.min(capacity, tokens + Math.max(0, now - updatedAt) * refillPerMs);
            updatedAt = now;
            lastSeen = now;
            if (tokens < 1) {
                return (long) Math.ceil((1 - tokens) / refillPerMs);
            }
            tokens -= 1;
            return 0;
        }

        private synchronized int remaining() {
            return (int) Math.floor(tokens);
        }

        private long lastSeen() {
            return lastSeen;
        }
    }
}