package dev.arxivsearch.search;

import static org.assertj.core.api.Assertions.assertThat;

import dev.arxivsearch.search.InvertedIndex.Posting;
import org.junit.jupiter.api.Test;

class InvertedIndexTest {

    private final InvertedIndex index = new InvertedIndex();

    @Test
    void recordsWhichDocumentsContainAWordAndHowOften() {
        index.add("a", "Ranking models for ranking");
        index.add("b", "neural ranking");

        assertThat(index.postings("ranking")).containsExactly(new Posting(0, 2), new Posting(1, 1));
        assertThat(index.postings("neural")).containsExactly(new Posting(1, 1));
        assertThat(index.postings("missing")).isEmpty();
    }

    @Test
    void tracksIdsAndLengths() {
        index.add("a", "Ranking models for ranking");
        index.add("b", "neural ranking");

        assertThat(index.size()).isEqualTo(2);
        assertThat(index.id(1)).isEqualTo("b");
        assertThat(index.length(0)).isEqualTo(3); // "for" is a stopword
        assertThat(index.averageLength()).isEqualTo(2.5);
    }

    @Test
    void emptyIndexHasZeroAverageLength() {
        assertThat(index.averageLength()).isZero();
    }
}
