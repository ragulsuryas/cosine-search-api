package dev.arxivsearch.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "search.data-file=src/test/resources/papers.jsonl", "search.rate-limit.search-per-minute=2"})
class RateLimitFilterTest {

    @Autowired
    TestRestTemplate http;

    @Test
    void refusesAClientThatSearchesTooFast() {
        http.getForEntity("/search?q=ranking", String.class);
        http.getForEntity("/search?q=ranking", String.class);

        var refused = http.getForEntity("/search?q=ranking", String.class);

        assertThat(refused.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(refused.getHeaders().getFirst("Retry-After")).isNotBlank();
    }
}
