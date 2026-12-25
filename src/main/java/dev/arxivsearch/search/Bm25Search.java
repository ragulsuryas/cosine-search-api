package dev.arxivsearch.search;

import dev.arxivsearch.search.InvertedIndex.Posting;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/** Ranks the documents of an index against a query with BM25. */
public final class Bm25Search {

    /** How quickly extra repeats of a word stop counting. */
    private static final double K1 = 1.2;
    /** How strongly long documents are marked down (0 = not at all, 1 = fully). */
    private static final double B = 0.75;

    public record Result(String id, double score) {
    }

    private final InvertedIndex index;

    public Bm25Search(InvertedIndex index) {
        this.index = index;
    }

    /** The k best matches, best first. Equal scores keep the order documents were added. */
    public List<Result> search(String query, int k) {
        return topK(score(query), k);
    }

    /** Adds up each document's points, one query word at a time. */
    private Map<Integer, Double> score(String query) {
        Map<Integer, Double> scores = new HashMap<>();
        // a word repeated in the query counts once
        for (String word : new LinkedHashSet<>(Tokenizer.tokenize(query))) {
            List<Posting> postings = index.postings(word);
            double idf = idf(postings.size());
            for (Posting posting : postings) {
                double lengthFactor = 1 - B + B * index.length(posting.doc()) / index.averageLength();
                double points = idf * posting.count() * (K1 + 1) / (posting.count() + K1 * lengthFactor);
                scores.merge(posting.doc(), points, Double::sum);
            }
        }
        return scores;
    }

    /** Rare words are worth more. This form never goes negative. */
    private double idf(int documentsWithWord) {
        return Math.log(1 + (index.size() - documentsWithWord + 0.5) / (documentsWithWord + 0.5));
    }

    /** Keeps a heap of the k best seen so far, with the worst of them on top. */
    private List<Result> topK(Map<Integer, Double> scores, int k) {
        Comparator<Map.Entry<Integer, Double>> worstFirst = Map.Entry.<Integer, Double>comparingByValue()
                .thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder()));
        PriorityQueue<Map.Entry<Integer, Double>> best = new PriorityQueue<>(worstFirst);
        for (var entry : scores.entrySet()) {
            best.add(entry);
            if (best.size() > k) {
                best.poll();
            }
        }

        List<Result> results = new ArrayList<>();
        while (!best.isEmpty()) {
            var entry = best.poll();
            results.add(new Result(index.id(entry.getKey()), entry.getValue()));
        }
        Collections.reverse(results);
        return results;
    }
}
