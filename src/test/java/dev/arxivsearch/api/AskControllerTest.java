package dev.arxivsearch.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import dev.arxivsearch.ask.AnswerClient;
import dev.arxivsearch.ask.AnswerClient.Answer;
import dev.arxivsearch.ask.AnswerClient.Source;
import dev.arxivsearch.ask.AnswerClient.Turn;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.HttpClientErrorException;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
        "search.data-file=src/test/resources/papers.jsonl", "search.rate-limit.ask-per-minute=100"})
class AskControllerTest {

    @Autowired
    TestRestTemplate http;

    @MockitoBean
    AnswerClient answers;

    @Test
    @SuppressWarnings("unchecked")
    void sendsTheBestPapersWithTheQuestion() {
        Answer answer = new Answer("Yes [1].", List.of());
        when(answers.answer(eq("neural ranking"), eq(List.of()), any())).thenReturn(answer);

        assertThat(http.postForObject("/ask", Map.of("question", " neural ranking "), Answer.class)).isEqualTo(answer);

        ArgumentCaptor<List<Source>> sources = ArgumentCaptor.forClass(List.class);
        verify(answers).answer(eq("neural ranking"), eq(List.of()), sources.capture());
        assertThat(sources.getValue()).extracting(Source::url)
                .containsExactly("https://arxiv.org/abs/2001.00001", "https://arxiv.org/abs/2101.00002");
    }

    @Test
    @SuppressWarnings("unchecked")
    void answersAFollowUpFromThePapersOfTheFirstQuestion() {
        var history = List.of(Map.of("question", "neural ranking", "answer", "Yes [1]."));

        http.postForObject("/ask", Map.of("question", "and why", "history", history), Answer.class);

        ArgumentCaptor<List<Source>> sources = ArgumentCaptor.forClass(List.class);
        verify(answers).answer(eq("and why"), eq(List.of(new Turn("neural ranking", "Yes [1]."))), sources.capture());
        assertThat(sources.getValue()).extracting(Source::url)
                .containsExactly("https://arxiv.org/abs/2001.00001", "https://arxiv.org/abs/2101.00002");
    }

    @Test
    void doesNotCallTheModelWhenNoPaperMatches() {
        var reply = http.postForObject("/ask", Map.of("question", "quantum"), Answer.class);

        assertThat(reply.citations()).isEmpty();
        verifyNoInteractions(answers);
    }

    @Test
    void rejectsAQuestionThatIsTooShortOrLong() {
        for (String question : List.of("ab", "x".repeat(301))) {
            assertThat(http.postForEntity("/ask", Map.of("question", question), String.class).getStatusCode())
                    .isEqualTo(HttpStatus.BAD_REQUEST);
        }
        verifyNoInteractions(answers);
    }

    @Test
    void passesOnTheLimitStatus() {
        when(answers.answer(any(), any(), any()))
                .thenThrow(HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "limit", null, null, null));

        assertThat(http.postForEntity("/ask", Map.of("question", "ranking"), String.class).getStatusCode())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }
}
