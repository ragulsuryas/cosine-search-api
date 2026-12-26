package dev.arxivsearch.ask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AnswerClientTest {

    @Test
    void sendsSourcesAndReadsTheAnswer() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://answers");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://answers/answer"))
                .andExpect(content().json("""
                        {"question":"why","history":[{"question":"q","answer":"a"}],"sources":[{"title":"T","abstract":"A","url":"U"}]}"""))
                .andRespond(withSuccess("""
                        {"answer":"Because [1].","citations":[{"number":1,"title":"T","url":"U"}]}""",
                        MediaType.APPLICATION_JSON));

        var reply = new AnswerClient(builder).answer("why", List.of(new AnswerClient.Turn("q", "a")),
                List.of(new AnswerClient.Source("T", "A", "U")));

        assertThat(reply.answer()).isEqualTo("Because [1].");
        assertThat(reply.citations()).containsExactly(new AnswerClient.Citation(1, "T", "U"));
    }
}
