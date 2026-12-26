package dev.arxivsearch.semantic;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Vector search in Qdrant, over its REST API. */
@Component
class QdrantVectorStore implements VectorStore {

    private record Query(float[] query, int limit, boolean with_payload) {
    }

    private record Payload(String title, String url, List<String> categories, String created) {
    }

    private record Point(double score, Payload payload) {
    }

    private record Result(List<Point> points) {
    }

    private record Response(Result result) {
    }

    private final RestClient http;

    QdrantVectorStore(RestClient.Builder builder,
                      @Value("${search.qdrant.url}") String url,
                      @Value("${search.qdrant.api-key}") String apiKey) {
        builder.baseUrl(url);
        if (!apiKey.isBlank()) { // local Qdrant has no key, the cloud one does
            builder.defaultHeader("api-key", apiKey);
        }
        this.http = builder.build();
    }

    @Override
    public List<Match> search(float[] vector, int k) {
        Response response = http.post().uri("/collections/papers/points/query")
                .body(new Query(vector, k, true))
                .retrieve()
                .body(Response.class);
        return response.result().points().stream()
                .map(point -> new Match(point.payload().title(), point.payload().url(), point.score(),
                        point.payload().categories(), point.payload().created()))
                .toList();
    }
}
