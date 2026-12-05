package ma.isga.sth.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.isga.sth.config.AppProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limitation de débit simple (fenêtre fixe d'une minute, par IP) sur les endpoints sensibles.
 * Pour un déploiement multi-instances, remplacer par un compteur Redis partagé.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private final int authLimit;
    private final int eventsLimit;
    private final ConcurrentHashMap<String, AtomicInteger> counters = new ConcurrentHashMap<>();

    public RateLimitFilter(AppProperties props) {
        this.authLimit = props.rateLimit().authPerMinute();
        this.eventsLimit = props.rateLimit().eventsPerMinute();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String uri = req.getRequestURI();
        Integer limit = null;
        String bucket = null;
        if (uri.startsWith("/api/auth/")) { limit = authLimit; bucket = "auth"; }
        else if (uri.startsWith("/api/events")) { limit = eventsLimit; bucket = "events"; }
        if (limit != null) {
            String key = bucket + ":" + clientIp(req);
            int n = counters.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
            if (n > limit) {
                res.setStatus(429);
                res.setContentType("application/json");
                res.getWriter().write("{\"error\":\"too_many_requests\",\"message\":\"Trop de requêtes, réessayez dans une minute\"}");
                return;
            }
        }
        chain.doFilter(req, res);
    }

    @Scheduled(fixedRate = 60_000)
    public void reset() {
        counters.clear();
    }

    private static String clientIp(HttpServletRequest req) {
        String fwd = req.getHeader("X-Forwarded-For");
        return fwd != null && !fwd.isBlank() ? fwd.split(",")[0].trim() : req.getRemoteAddr();
    }
}
