package dev.arxivsearch.semantic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Checks what is sent to and read from the two other services, without running them. */
class ClientsTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    @Test
    void sendsTheQueryForEmbedding() {
        server.expect(requestTo("http://embed/embed"))
                .andExpect(content().json("{\"texts\":[\"ranking\"],\"type\":\"query\"}"))
                .andRespond(withSuccess("{\"model\":\"m\",\"vectors\":[[0.6,0.8]]}", MediaType.APPLICATION_JSON));

        assertThat(new EmbeddingClient(builder, "http://embed").embedQuery("ranking")).containsExactly(0.6f, 0.8f);
    }

    @Test
    void readsQdrantMatches() {
        server.expect(requestTo("http://qdrant/collections/papers/points/query"))
                .andExpect(header("api-key", "secret"))
                .andExpect(content().json("{\"query\":[0.5],\"limit\":2,\"with_payload\":true}"))
                .andRespond(withSuccess("""
                        {"result":{"points":[{"id":"x","score":0.7,
                          "payload":{"arxiv_id":"1","title":"T","url":"U","categories":["cs.IR"],"created":"2020-01-01"}}]},"status":"ok"}
                        """, MediaType.APPLICATION_JSON));

        var store = new QdrantVectorStore(builder, "http://qdrant", "secret");

        assertThat(store.search(new float[] {0.5f}, 2)).containsExactly(new VectorStore.Match("T", "U", 0.7, java.util.List.of("cs.IR"), "2020-01-01"));
    }
}
