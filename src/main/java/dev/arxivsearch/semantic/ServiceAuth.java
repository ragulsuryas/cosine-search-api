package dev.arxivsearch.semantic;

import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Lets this service call the private Python service on Cloud Run: it adds an identity token that
 * Google issues to this service. Does nothing unless search.service-auth is true. Add it only to
 * clients of our own service, never to one that talks to somebody else.
 */
@Component
public class ServiceAuth implements ClientHttpRequestInterceptor {

    private static final String METADATA =
            "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/identity?audience=";

    private final boolean enabled;
    private final String audience;
    private final RestClient metadata = RestClient.create();

    ServiceAuth(@Value("${search.service-auth}") boolean enabled, @Value("${search.embedding-url}") String audience) {
        this.enabled = enabled;
        this.audience = audience;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        if (enabled) { // the metadata server is local to the instance and caches tokens itself
            String token = metadata.get().uri(METADATA + audience)
                    .header("Metadata-Flavor", "Google")
                    .retrieve()
                    .body(String.class);
            request.getHeaders().setBearerAuth(token);
        }
        return execution.execute(request, body);
    }
}
