package dev.arxivsearch.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "search.data-file=src/test/resources/papers.jsonl", "search.rate-limit.search-per-minute=1",
        "search.rate-limit.trust-forwarded=true"})
class RateLimitForwardedTest {

    @Autowired
    TestRestTemplate http;

    private int search(String forwardedFor) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Forwarded-For", forwardedFor);
        return http.exchange("/search?q=ranking", HttpMethod.GET, new HttpEntity<>(headers), String.class)
                .getStatusCode().value();
    }

    @Test
    void countsByTheLastAddressSoAFakedOneDoesNotHelp() {
        assertThat(search("1.1.1.1, 9.9.9.9")).isEqualTo(200);
        assertThat(search("2.2.2.2, 9.9.9.9")).isEqualTo(429);
        assertThat(search("8.8.8.8")).isEqualTo(200);
    }
}
