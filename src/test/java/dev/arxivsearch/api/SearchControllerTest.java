package dev.arxivsearch.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import dev.arxivsearch.semantic.EmbeddingClient;
import dev.arxivsearch.semantic.VectorStore;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "search.data-file=../search-api/src/test/resources/papers.jsonl")
class SearchControllerTest {

    @Autowired
    TestRestTemplate http;

    @MockitoBean
    EmbeddingClient embeddings;

    @MockitoBean
    VectorStore vectors;

    @Test
    void semanticModeSearchesWithTheQueryVector() {
        float[] vector = {0.6f, 0.8f};
        when(embeddings.embedQuery("lying models")).thenReturn(vector);
        when(vectors.search(vector, 3)).thenReturn(List.of(new VectorStore.Match("Hallucination", "url", 0.7, List.of("cs.CL"), "2024-01-01")));

        var results = http.getForObject("/search?q=lying models&mode=semantic&k=3",
                SearchController.SearchResult[].class);

        assertThat(results).containsExactly(new SearchController.SearchResult("Hallucination", 0.7, "url", List.of("cs.CL"), "2024-01-01", null));
    }

    @Test
    void semanticFailureIsReportedAndKeywordStillWorks() {
        when(embeddings.embedQuery("ranking")).thenThrow(new ResourceAccessException("down"));

        assertThat(http.getForEntity("/search?q=ranking&mode=semantic", String.class).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(http.getForEntity("/search?q=ranking", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void hybridModeMergesBothRankingsAndSaysWhy() {
        float[] vector = {0.6f, 0.8f};
        when(embeddings.embedQuery("neural ranking")).thenReturn(vector);
        when(vectors.search(vector, 100)).thenReturn(List.of(new VectorStore.Match(
                "Image models", "https://arxiv.org/abs/2101.00002", 0.9, List.of("cs.LG"), "2021-01-01")));

        var results = http.getForObject("/search?q=neural ranking&mode=hybrid", SearchController.SearchResult[].class);

        // second by keyword but first by meaning, so it moves to the top
        assertThat(results).extracting(SearchController.SearchResult::title)
                .containsExactly("Image models", "Neural ranking");
        var first = results[0].why();
        assertThat(first.keywordRank()).isEqualTo(2);
        assertThat(first.semanticRank()).isEqualTo(1);
        assertThat(first.semanticScore()).isEqualTo(0.9);
        assertThat(first.keywordScore()).isPositive();
        assertThat(first.words()).containsExactly("ranking");
        assertThat(results[1].why().semanticRank()).isNull();
        assertThat(results[1].why().semanticScore()).isNull();
        assertThat(results[1].why().keywordScore()).isGreaterThan(first.keywordScore());
    }

    @Test
    void hybridReportsThatSemanticSearchIsDown() {
        when(embeddings.embedQuery("ranking")).thenThrow(new ResourceAccessException("down"));

        assertThat(http.getForEntity("/search?q=ranking&mode=hybrid", String.class).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void returnsTitleScoreAndArxivLinkBestFirst() {
        var results = http.getForObject("/search?q=ranking", SearchController.SearchResult[].class);

        assertThat(results).extracting(SearchController.SearchResult::url).containsExactly(
                "https://arxiv.org/abs/2001.00001", "https://arxiv.org/abs/2101.00002");
        assertThat(results[0].title()).isEqualTo("Neural ranking");
        assertThat(results[0].categories()).containsExactly("cs.IR");
        assertThat(results[0].created()).isEqualTo("2020-01-01");
        assertThat(results[0].score()).isGreaterThan(results[1].score());
    }

    @Test
    void limitsTheResultsToK() {
        assertThat(http.getForObject("/search?q=ranking&k=1", SearchController.SearchResult[].class)).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/search", "/search?q=", "/search?q=ranking&k=0",
            "/search?q=ranking&k=51", "/search?q=ranking&k=abc",
            "/search?q=ranking&mode=other"})
    void rejectsBadRequests(String url) {
        assertThat(http.getForEntity(url, String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
