package dev.arxivsearch.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.arxivsearch.search.Bm25Search;
import dev.arxivsearch.search.InvertedIndex;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Runs BM25 over a BEIR dataset and writes a TREC run file: <dataset dir> <run file> */
public final class Bm25Run {

    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws IOException {
        Path dataset = Path.of(args[0]);

        InvertedIndex index = new InvertedIndex();
        for (JsonNode doc : readJsonLines(dataset.resolve("corpus.jsonl"))) {
            index.add(doc.get("_id").asText(), doc.get("title").asText() + " " + doc.get("text").asText());
        }

        Set<String> testQueries = Files.readAllLines(dataset.resolve("qrels/test.tsv")).stream()
                .skip(1) // header
                .map(line -> line.split("\t")[0])
                .collect(Collectors.toSet());

        Bm25Search bm25 = new Bm25Search(index);
        int searched = 0;
        try (PrintWriter run = new PrintWriter(Files.newBufferedWriter(Path.of(args[1])))) {
            for (JsonNode query : readJsonLines(dataset.resolve("queries.jsonl"))) {
                String queryId = query.get("_id").asText();
                if (!testQueries.contains(queryId)) {
                    continue;
                }
                int rank = 0;
                for (var result : bm25.search(query.get("text").asText(), 100)) {
                    run.println(queryId + " Q0 " + result.id() + " " + ++rank + " " + result.score() + " bm25");
                }
                searched++;
            }
        }
        System.out.println("indexed " + index.size() + " documents, ran " + searched + " queries");
    }

    private static List<JsonNode> readJsonLines(Path file) throws IOException {
        try (var lines = Files.lines(file)) {
            return lines.map(Bm25Run::parse).toList();
        }
    }

    private static JsonNode parse(String line) {
        try {
            return JSON.readTree(line);
        } catch (IOException e) {
            throw new IllegalArgumentException("Bad JSON line: " + line, e);
        }
    }
}
