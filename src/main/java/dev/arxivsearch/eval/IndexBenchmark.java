package dev.arxivsearch.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.arxivsearch.search.Bm25Search;
import dev.arxivsearch.search.DiskIndex;
import dev.arxivsearch.search.Index;
import dev.arxivsearch.search.InvertedIndex;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Compares the index in memory with the one on disk. Arguments: papers.jsonl, index directory. */
public final class IndexBenchmark {

    private static final int QUERIES = 200;
    private static final int ROUNDS = 5;

    public static void main(String[] args) throws IOException {
        Path data = Path.of(args[0]);
        Path directory = Path.of(args[1]);
        ObjectMapper json = new ObjectMapper();
        List<String> titles = new ArrayList<>();

        long empty = usedHeap();
        long start = System.nanoTime();
        InvertedIndex memory = new InvertedIndex();
        try (var reader = Files.newBufferedReader(data)) {
            String line;
            while ((line = reader.readLine()) != null) {
                var paper = json.readTree(line);
                String title = paper.get("title").asText();
                titles.add(title);
                memory.add(paper.get("id").asText(), title + " " + paper.get("abstract").asText());
            }
        }
        double buildSeconds = seconds(start);
        List<String> queries = new ArrayList<>(); // titles spread evenly through the file
        for (int i = 0; i < Math.min(QUERIES, titles.size()); i++) {
            queries.add(titles.get(i * titles.size() / Math.min(QUERIES, titles.size())));
        }
        titles.clear();
        long memoryHeap = usedHeap() - empty;

        start = System.nanoTime();
        DiskIndex.write(memory, directory, "benchmark");
        double writeSeconds = seconds(start);
        var fromMemory = queries.stream().map(q -> new Bm25Search(memory).search(q, 10)).toList();
        double[] memoryTimes = time(memory, queries);

        long before = usedHeap();
        start = System.nanoTime();
        DiskIndex disk = DiskIndex.open(directory, "benchmark").orElseThrow();
        double openSeconds = seconds(start);
        long diskHeap = usedHeap() - before;
        var fromDisk = queries.stream().map(q -> new Bm25Search(disk).search(q, 10)).toList();
        double[] diskTimes = time(disk, queries);

        System.out.printf("papers %d, queries %d (paper titles), top 10%n", disk.size(), queries.size());
        System.out.printf("identical results: %s%n", fromMemory.equals(fromDisk));
        System.out.printf("build in memory %.2f s | save %.2f s | open saved %.2f s%n",
                buildSeconds, writeSeconds, openSeconds);
        System.out.printf("heap used: in memory %d MB | on disk %d MB%n", memoryHeap >> 20, diskHeap >> 20);
        System.out.printf("query ms, median / 95th percentile: in memory %.2f / %.2f | on disk %.2f / %.2f%n",
                memoryTimes[0], memoryTimes[1], diskTimes[0], diskTimes[1]);
        for (String file : List.of("postings.jsonl", "terms.json", "docs.json")) {
            System.out.printf("%s %.1f MB%n", file, Files.size(directory.resolve(file)) / 1e6);
        }
        Files.delete(directory.resolve("docs.json")); // so the service does not treat this as its index
    }

    /** Median and 95th percentile in milliseconds, after one unmeasured warm-up round. */
    private static double[] time(Index index, List<String> queries) {
        Bm25Search search = new Bm25Search(index);
        queries.forEach(q -> search.search(q, 10));
        double[] times = new double[queries.size() * ROUNDS];
        for (int i = 0; i < times.length; i++) {
            long start = System.nanoTime();
            search.search(queries.get(i % queries.size()), 10);
            times[i] = (System.nanoTime() - start) / 1e6;
        }
        Arrays.sort(times);
        return new double[] {times[times.length / 2], times[times.length * 95 / 100]};
    }

    private static double seconds(long start) {
        return (System.nanoTime() - start) / 1e9;
    }

    private static long usedHeap() {
        System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }
}
