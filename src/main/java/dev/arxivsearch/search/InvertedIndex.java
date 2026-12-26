package dev.arxivsearch.search;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * For each word, the documents that contain it. Documents are numbered 0, 1, 2...
 * in the order they are added, so every posting list is sorted by that number.
 * Not thread-safe while adding; build it fully before searching.
 */
public final class InvertedIndex implements Index {

    /** One document containing a word, and how many times it does. */
    public record Posting(int doc, int count) {
    }

    private final Map<String, List<Posting>> postings = new HashMap<>();
    private final List<String> ids = new ArrayList<>();
    private final List<Integer> lengths = new ArrayList<>();
    private long totalLength;

    public void add(String id, String text) {
        int doc = ids.size();
        List<String> words = Tokenizer.tokenize(text);

        Map<String, Integer> counts = new HashMap<>();
        for (String word : words) {
            counts.merge(word, 1, Integer::sum);
        }
        for (var entry : counts.entrySet()) {
            Posting posting = new Posting(doc, entry.getValue());
            postings.computeIfAbsent(entry.getKey(), w -> new ArrayList<>()).add(posting);
        }

        ids.add(id);
        lengths.add(words.size());
        totalLength += words.size();
    }

    /** Every word in the index, needed to save it. */
    Set<String> words() {
        return postings.keySet();
    }

    @Override
    public List<Posting> postings(String word) {
        return postings.getOrDefault(word, List.of());
    }

    @Override
    public String id(int doc) {
        return ids.get(doc);
    }

    @Override
    public int length(int doc) {
        return lengths.get(doc);
    }

    @Override
    public int size() {
        return ids.size();
    }

    @Override
    public double averageLength() {
        return ids.isEmpty() ? 0 : (double) totalLength / ids.size();
    }
}
