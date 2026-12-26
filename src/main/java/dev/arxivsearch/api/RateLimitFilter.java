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

    RateLimitFilter(@Value("${search.rate-limit.search-per-minute:60}") int searchesPerMinute,
                    @Value("${search.rate-limit.ask-per-minute:5}") int questionsPerMinute) {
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
        // the address of the connection; headers such as X-Forwarded-For can be faked by anyone
        long wait = limiter == null ? 0 : limiter.tryTake(request.getRemoteAddr());
        if (wait > 0) {
            response.setHeader("Retry-After", Long.toString(wait));
            response.sendError(429, "too many requests");
            return;
        }
        chain.doFilter(request, response);
    }
}
