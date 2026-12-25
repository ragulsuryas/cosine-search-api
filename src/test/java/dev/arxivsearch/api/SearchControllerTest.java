package dev.arxivsearch.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "search.data-file=../search-api/src/test/resources/papers.jsonl")
class SearchControllerTest {

    @Autowired
    TestRestTemplate http;

    @Test
    void returnsTitleScoreAndArxivLinkBestFirst() {
        var results = http.getForObject("/search?q=ranking", SearchController.SearchResult[].class);

        assertThat(results).extracting(SearchController.SearchResult::url).containsExactly(
                "https://arxiv.org/abs/2001.00001", "https://arxiv.org/abs/2101.00002");
        assertThat(results[0].title()).isEqualTo("Neural ranking");
        assertThat(results[0].score()).isGreaterThan(results[1].score());
    }

    @Test
    void limitsTheResultsToK() {
        assertThat(http.getForObject("/search?q=ranking&k=1", SearchController.SearchResult[].class)).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/search", "/search?q=", "/search?q=ranking&k=0",
            "/search?q=ranking&k=51", "/search?q=ranking&k=abc"})
    void rejectsBadRequests(String url) {
        assertThat(http.getForEntity(url, String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
