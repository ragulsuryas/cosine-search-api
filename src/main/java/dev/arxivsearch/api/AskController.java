package dev.arxivsearch.api;

import dev.arxivsearch.ask.AnswerClient;
import dev.arxivsearch.ask.AnswerClient.Answer;
import dev.arxivsearch.ask.AnswerClient.Source;
import dev.arxivsearch.ask.AnswerClient.Turn;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/** Question answering: find papers with keyword search, then let the model answer from them. */
@RestController
class AskController {

    private static final int SOURCES = 5;

    private static final int HISTORY = 3;

    record Question(String question, List<Turn> history) {
    }

    private final PaperSearch papers;
    private final AnswerClient answers;

    AskController(PaperSearch papers, AnswerClient answers) {
        this.papers = papers;
        this.answers = answers;
    }

    @PostMapping("/ask")
    Answer ask(@RequestBody Question body) {
        String question = body.question() == null ? "" : body.question().strip();
        if (question.length() < 3 || question.length() > 300) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "question must be 3 to 300 characters");
        }
        List<Turn> history = recent(body.history());
        // follow-ups are about the same papers, so they are found by the first question of the chat
        String search = history.isEmpty() ? question : history.get(0).question();
        List<Source> sources = papers.search(search, SOURCES).stream()
                .map(hit -> new Source(shorten(hit.paper().title(), 500),
                        shorten(hit.paper().abstractText(), 4000),
                        "https://arxiv.org/abs/" + hit.paper().id()))
                .toList();
        if (sources.isEmpty()) { // nothing to answer from, so do not spend a model call
            return new Answer("No papers matched your question.", List.of());
        }
        try {
            return answers.answer(question, history, sources);
        } catch (HttpStatusCodeException e) { // keep "limit reached" (429) and "not set up" (503) apart
            throw new ResponseStatusException(e.getStatusCode(), "answering failed", e);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "answering is unavailable", e);
        }
    }

    private static List<Turn> recent(List<Turn> history) {
        if (history == null) {
            return List.of();
        }
        int size = history.size();
        if (size > HISTORY) { // keep the first turn, which chose the papers, and the latest two
            history = Stream.concat(history.stream().limit(1), history.stream().skip(size - 2)).toList();
        }
        return history.stream()
                .map(turn -> new Turn(shorten(String.valueOf(turn.question()), 300),
                        shorten(String.valueOf(turn.answer()), 2000)))
                .toList();
    }

    private static String shorten(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
