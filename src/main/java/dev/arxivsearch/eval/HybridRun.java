package dev.arxivsearch.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.arxivsearch.search.Bm25Search;
import dev.arxivsearch.search.InvertedIndex;
import dev.arxivsearch.search.RankFusion;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Writes semantic and hybrid run files for a BEIR dataset: <dataset dir> <output dir> <embedding url>.
 * The vectors are compared one by one here, so the dataset never goes into Qdrant.
 */
public final class HybridRun {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private static final int DEPTH = 100;
    private static final int BATCH = 64;

    public static void main(String[] args) throws Exception {
        Path dataset = Path.of(args[0]);
        Path output = Path.of(args[1]);
        String embedUrl = args[2];

        List<String> ids = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        InvertedIndex index = new InvertedIndex();
        for (JsonNode doc : readJsonLines(dataset.resolve("corpus.jsonl"))) {
            String text = doc.get("title").asText() + " " + doc.get("text").asText();
            ids.add(doc.get("_id").asText());
            texts.add(text);
            index.add(doc.get("_id").asText(), text);
        }

        List<float[]> vectors = new ArrayList<>();
        for (int from = 0; from < texts.size(); from += BATCH) {
            vectors.addAll(embed(embedUrl, texts.subList(from, Math.min(from + BATCH, texts.size())), "passage"));
            System.out.println("embedded " + vectors.size() + "/" + texts.size());
        }

        Set<String> testQueries = Files.readAllLines(dataset.resolve("qrels/test.tsv")).stream()
                .skip(1) // header
                .map(line -> line.split("\t")[0])
                .collect(Collectors.toSet());

        Bm25Search bm25 = new Bm25Search(index);
        try (PrintWriter semanticRun = new PrintWriter(Files.newBufferedWriter(output.resolve("semantic.run")));
             PrintWriter hybridRun = new PrintWriter(Files.newBufferedWriter(output.resolve("hybrid.run")))) {
            for (JsonNode query : readJsonLines(dataset.resolve("queries.jsonl"))) {
                String queryId = query.get("_id").asText();
                if (!testQueries.contains(queryId)) {
                    continue;
                }
                String text = query.get("text").asText();
                List<String> keyword = bm25.search(text, DEPTH).stream().map(Bm25Search.Result::id).toList();
                List<String> semantic = closest(embed(embedUrl, List.of(text), "query").get(0), vectors, ids);
                write(semanticRun, queryId, semantic, "semantic");
                write(hybridRun, queryId,
                        RankFusion.fuse(keyword, semantic).stream().limit(DEPTH).map(RankFusion.Fused::id).toList(),
                        "hybrid");
            }
        }
        System.out.println("done: " + testQueries.size() + " queries");
    }

    /** The scorer orders by score, so the score written is made from the rank, which keeps our order. */
    private static void write(PrintWriter run, String queryId, List<String> ranked, String name) {
        for (int i = 0; i < ranked.size(); i++) {
            run.println(queryId + " Q0 " + ranked.get(i) + " " + (i + 1) + " " + (DEPTH - i) + " " + name);
        }
    }

    private static List<String> closest(float[] query, List<float[]> vectors, List<String> ids) {
        double[] scores = vectors.stream().mapToDouble(vector -> {
            double sum = 0;
            for (int i = 0; i < vector.length; i++) {
                sum += vector[i] * query[i]; // unit vectors, so this is the cosine similarity
            }
            return sum;
        }).toArray();
        return IntStream.range(0, scores.length).boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> scores[i]).reversed())
                .limit(DEPTH)
                .map(ids::get)
                .toList();
    }

    private static List<float[]> embed(String url, List<String> texts, String type) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url + "/embed"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(
                        JSON.writeValueAsBytes(Map.of("texts", texts, "type", type))))
                .build();
        HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IOException("embedding service answered " + response.statusCode());
        }
        return List.of(JSON.treeToValue(JSON.readTree(response.body()).get("vectors"), float[][].class));
    }

    private static List<JsonNode> readJsonLines(Path file) throws IOException {
        List<JsonNode> lines = new ArrayList<>();
        for (String line : Files.readAllLines(file)) {
            lines.add(JSON.readTree(line));
        }
        return lines;
    }
}
