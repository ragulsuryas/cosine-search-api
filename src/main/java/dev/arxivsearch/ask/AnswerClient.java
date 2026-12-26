package dev.arxivsearch.ask;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.arxivsearch.semantic.ServiceAuth;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Asks the Python service to answer a question from the given abstracts. */
@Component
public class AnswerClient {

    public record Source(String title, @JsonProperty("abstract") String abstractText, String url) {
    }

    public record Citation(int number, String title, String url) {
    }

    public record Answer(String answer, List<Citation> citations) {
    }

    public record Turn(String question, String answer) {
    }

    private record Request(String question, List<Turn> history, List<Source> sources) {
    }

    private final RestClient http;

    @Autowired
    AnswerClient(RestClient.Builder builder, @Value("${search.embedding-url}") String url, ServiceAuth auth) {
        this(builder.requestFactory(slowReplies()).requestInterceptor(auth).baseUrl(url));
    }

    AnswerClient(RestClient.Builder builder) {
        this.http = builder.build();
    }

    /** A model takes much longer to reply than a search, so it gets a longer timeout. */
    private static SimpleClientHttpRequestFactory slowReplies() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(90));
        return factory;
    }

    public Answer answer(String question, List<Turn> history, List<Source> sources) {
        return http.post().uri("/answer")
                .body(new Request(question, history, sources))
                .retrieve()
                .body(Answer.class);
    }
}
