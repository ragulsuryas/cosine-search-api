package dev.arxivsearch.api;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class SearchController {

    private static final int MAX_K = 50;

    record SearchResult(String title, double score, String url) {
    }

    private final PaperSearch papers;

    SearchController(PaperSearch papers) {
        this.papers = papers;
    }

    @GetMapping("/search")
    List<SearchResult> search(@RequestParam String q, @RequestParam(defaultValue = "10") int k) {
        if (q.isBlank() || k < 1 || k > MAX_K) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "q must not be blank and k must be between 1 and " + MAX_K);
        }
        return papers.search(q, k).stream()
                .map(hit -> new SearchResult(hit.paper().title(), hit.score(),
                        "https://arxiv.org/abs/" + hit.paper().id()))
                .toList();
    }
}
