package dev.arxivsearch.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.arxivsearch.search.Bm25Search;
import dev.arxivsearch.search.InvertedIndex;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Keyword search over a file of papers, one JSON object per line. */
public final class PaperSearch {

    // "abstract" is a reserved word in Java, hence the annotation
    public record Paper(String id, String title, @JsonProperty("abstract") String abstractText,
                        String authors, List<String> categories, String created) {
    }

    public record Hit(Paper paper, double score) {
    }

    private final Map<String, Paper> papers = new HashMap<>();
    private final Bm25Search bm25;

    /** Reads and indexes the whole file, so it is ready to search when this returns. */
    public PaperSearch(Path file) throws IOException {
        ObjectMapper json = new ObjectMapper();
        InvertedIndex index = new InvertedIndex();
        try (var reader = Files.newBufferedReader(file)) {
            String line;
            while ((line = reader.readLine()) != null) {
                Paper paper = json.readValue(line, Paper.class);
                papers.put(paper.id(), paper);
                index.add(paper.id(), paper.title() + " " + paper.abstractText());
            }
        }
        bm25 = new Bm25Search(index);
    }

    /** The k best papers for the query, best first. */
    public List<Hit> search(String query, int k) {
        return bm25.search(query, k).stream()
                .map(result -> new Hit(papers.get(result.id()), result.score()))
                .toList();
    }

    public int size() {
        return papers.size();
    }
}
