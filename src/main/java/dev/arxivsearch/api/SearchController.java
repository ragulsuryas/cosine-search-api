package dev.arxivsearch.api;

import dev.arxivsearch.search.RankFusion;
import dev.arxivsearch.search.Tokenizer;
import dev.arxivsearch.semantic.EmbeddingClient;
import dev.arxivsearch.semantic.VectorStore;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@RestController
class SearchController {

    private static final int MAX_K = 50;

    /** How many results of each search hybrid mode merges. */
    private static final int DEPTH = 100;

    /** Why a hybrid result is where it is: its position in each search, and the query words it contains. */
    record Why(Integer keywordRank, Double keywordScore, Integer semanticRank, Double semanticScore,
               List<String> words) {
    }

    /** `why` is filled in only by hybrid mode. */
    record SearchResult(String title, double score, String url, List<String> categories, String created, Why why) {
    }

    private final Executor background = Executors.newVirtualThreadPerTaskExecutor();

    private final PaperSearch papers;
    private final EmbeddingClient embeddings;
    private final VectorStore vectors;

    SearchController(PaperSearch papers, EmbeddingClient embeddings, VectorStore vectors) {
        this.papers = papers;
        this.embeddings = embeddings;
        this.vectors = vectors;
    }

    @GetMapping("/search")
    List<SearchResult> search(@RequestParam String q,
                              @RequestParam(defaultValue = "10") int k,
                              @RequestParam(defaultValue = "keyword") String mode) {
        if (q.isBlank() || k < 1 || k > MAX_K) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "q must not be blank and k must be between 1 and " + MAX_K);
        }
        return switch (mode) {
            case "keyword" -> keyword(q, k);
            case "semantic" -> semantic(q, k);
            case "hybrid" -> hybrid(q, k);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "mode must be keyword, semantic or hybrid");
        };
    }

    private List<SearchResult> keyword(String q, int k) {
        return papers.search(q, k).stream()
                .map(hit -> new SearchResult(hit.paper().title(), hit.score(),
                        "https://arxiv.org/abs/" + hit.paper().id(),
                        hit.paper().categories(), hit.paper().created(), null))
                .toList();
    }

    private List<SearchResult> semantic(String q, int k) {
        try {
            return vectors.search(embeddings.embedQuery(q), k).stream()
                    .map(match -> new SearchResult(match.title(), match.score(), match.url(),
                            match.categories(), match.created(), null))
                    .toList();
        } catch (RestClientException e) { // embedding service or Qdrant unreachable or failing
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "semantic search is unavailable", e);
        }
    }

    /** Runs both searches at the same time and merges their rankings. */
    private List<SearchResult> hybrid(String q, int k) {
        CompletableFuture<List<SearchResult>> meaning =
                CompletableFuture.supplyAsync(() -> semantic(q, DEPTH), background);
        List<SearchResult> words = keyword(q, DEPTH);
        List<SearchResult> similar;
        try {
            similar = meaning.join();
        } catch (CompletionException e) { // unwrap, so the client still gets the 503
            if (e.getCause() instanceof ResponseStatusException cause) {
                throw cause;
            }
            throw e;
        }

        Map<String, Double> keywordScores = scores(words);
        Map<String, Double> semanticScores = scores(similar);
        Map<String, SearchResult> byUrl = new HashMap<>();
        similar.forEach(result -> byUrl.put(result.url(), result));
        words.forEach(result -> byUrl.put(result.url(), result));
        return RankFusion.fuse(urls(words), urls(similar)).stream()
                .limit(k)
                .map(fused -> {
                    SearchResult found = byUrl.get(fused.id());
                    return new SearchResult(found.title(), fused.score(), found.url(), found.categories(),
                            found.created(), why(q, found.url(), fused, keywordScores.get(found.url()),
                                    semanticScores.get(found.url())));
                })
                .toList();
    }

    private static Map<String, Double> scores(List<SearchResult> results) {
        return results.stream().collect(Collectors.toMap(SearchResult::url, SearchResult::score, (first, second) -> first));
    }

    private static List<String> urls(List<SearchResult> results) {
        return results.stream().map(SearchResult::url).toList();
    }

    private Why why(String q, String url, RankFusion.Fused fused, Double keywordScore, Double semanticScore) {
        var paper = papers.find(url.substring(url.lastIndexOf("/abs/") + 5));
        List<String> words = paper.map(found -> {
            var inPaper = new HashSet<>(Tokenizer.tokenize(found.title() + " " + found.abstractText()));
            return Tokenizer.tokenize(q).stream().distinct().filter(inPaper::contains).toList();
        }).orElse(List.of());
        return new Why(fused.keywordRank(), keywordScore, fused.semanticRank(), semanticScore, words);
    }

}
