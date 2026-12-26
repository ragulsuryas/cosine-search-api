package dev.arxivsearch.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Answers 429 when one address sends requests too fast. */
@Component
class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter searches;
    private final RateLimiter questions;

    private final boolean trustForwarded;

    RateLimitFilter(@Value("${search.rate-limit.trust-forwarded:false}") boolean trustForwarded,
                    @Value("${search.rate-limit.search-per-minute:60}") int searchesPerMinute,
                    @Value("${search.rate-limit.ask-per-minute:5}") int questionsPerMinute) {
        this.trustForwarded = trustForwarded;
        this.searches = new RateLimiter(searchesPerMinute, System::nanoTime);
        this.questions = new RateLimiter(questionsPerMinute, System::nanoTime);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RateLimiter limiter = switch (request.getServletPath()) {
            case "/search" -> searches;
            case "/ask" -> questions;
            default -> null;
        };
        long wait = limiter == null ? 0 : limiter.tryTake(client(request));
        if (wait > 0) {
            response.setHeader("Retry-After", Long.toString(wait));
            response.sendError(429, "too many requests");
            return;
        }
        chain.doFilter(request, response);
    }

    /**
     * Behind Cloud Run the connection comes from Google, which appends the visitor's address to
     * X-Forwarded-For. Only that last entry is trustworthy: the visitor can send anything before it.
     */
    private String client(HttpServletRequest request) {
        String forwarded = trustForwarded ? request.getHeader("X-Forwarded-For") : null;
        return forwarded == null ? request.getRemoteAddr()
                : forwarded.substring(forwarded.lastIndexOf(',') + 1).strip();
    }
}
