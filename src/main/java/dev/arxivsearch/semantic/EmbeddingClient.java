package dev.arxivsearch.semantic;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Asks the Python embedding service for the vector of a query. */
@Component
public class EmbeddingClient {

    private record Request(List<String> texts, String type) {
    }

    private record Response(List<float[]> vectors) {
    }

    private final RestClient http;

    @Autowired
    EmbeddingClient(RestClient.Builder builder, @Value("${search.embedding-url}") String url, ServiceAuth auth) {
        this(builder.requestInterceptor(auth), url);
    }

    EmbeddingClient(RestClient.Builder builder, String url) {
        this.http = builder.baseUrl(url).build();
    }

    public float[] embedQuery(String query) {
        Response response = http.post().uri("/embed")
                .body(new Request(List.of(query), "query"))
                .retrieve()
                .body(Response.class);
        return response.vectors().get(0);
    }
}
