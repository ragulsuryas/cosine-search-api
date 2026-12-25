package dev.arxivsearch.search;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Turns text into the words BM25 counts. Use it for both documents and queries. */
public final class Tokenizer {

    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");

    /** Same list as Lucene's default English stopwords, so the baseline comparison is fair. */
    private static final Set<String> STOPWORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "but", "by", "for", "if", "in", "into",
            "is", "it", "no", "not", "of", "on", "or", "such", "that", "the", "their", "then",
            "there", "these", "they", "this", "to", "was", "will", "with");

    private Tokenizer() {
    }

    /** Words in their original order. Repeats are kept because BM25 counts them. */
    public static List<String> tokenize(String text) {
        return Arrays.stream(SEPARATORS.split(text.toLowerCase(Locale.ROOT)))
                .filter(word -> !word.isEmpty() && !STOPWORDS.contains(word))
                .toList();
    }
}
