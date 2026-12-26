package dev.arxivsearch.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.arxivsearch.search.Bm25Search;
import dev.arxivsearch.search.DiskIndex;
import dev.arxivsearch.search.Index;
import dev.arxivsearch.search.InvertedIndex;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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

    /** Keeps the whole index in memory. */
    public PaperSearch(Path file) throws IOException {
        this(file, null);
    }

    /**
     * Reads the papers, then opens the index saved in `indexDirectory`. It is built and saved first
     * if it is missing or was made from a different file.
     */
    public PaperSearch(Path file, Path indexDirectory) throws IOException {
        String source = Files.size(file) + " bytes, changed " + Files.getLastModifiedTime(file);
        Index index = indexDirectory == null ? null : DiskIndex.open(indexDirectory, source).orElse(null);
        InvertedIndex building = index == null ? new InvertedIndex() : null;

        ObjectMapper json = new ObjectMapper();
        try (var reader = Files.newBufferedReader(file)) {
            String line;
            while ((line = reader.readLine()) != null) {
                Paper paper = json.readValue(line, Paper.class);
                papers.put(paper.id(), paper);
                if (building != null) {
                    building.add(paper.id(), paper.title() + " " + paper.abstractText());
                }
            }
        }
        if (building != null && indexDirectory != null) {
            DiskIndex.write(building, indexDirectory, source);
            index = DiskIndex.open(indexDirectory, source).orElseThrow();
        }
        bm25 = new Bm25Search(index == null ? building : index);
    }

    /** The k best papers for the query, best first. */
    public List<Hit> search(String query, int k) {
        return bm25.search(query, k).stream()
                .map(result -> new Hit(papers.get(result.id()), result.score()))
                .toList();
    }

    public Optional<Paper> find(String id) {
        return Optional.ofNullable(papers.get(id));
    }

    public int size() {
        return papers.size();
    }
}
