package dev.arxivsearch.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import dev.arxivsearch.search.Bm25Search.Result;
import java.util.List;
import org.junit.jupiter.api.Test;

class Bm25SearchTest {

    private final InvertedIndex index = new InvertedIndex();
    private final Bm25Search bm25 = new Bm25Search(index);

    @Test
    void matchesAScoreWorkedOutByHand() {
        index.add("a", "neural ranking");
        index.add("b", "image models");

        // N=2, df=1: idf = ln(1 + 1.5/1.5) = ln 2.
        // count=1 and length equals the average: 1 * 2.2 / (1 + 1.2) = 1.
        List<Result> results = bm25.search("neural", 10);

        assertThat(results).extracting(Result::id).containsExactly("a");
        assertThat(results.get(0).score()).isCloseTo(Math.log(2), within(1e-9));
    }

    @Test
    void ranksMoreMatchingWordsHigher() {
        index.add("one", "neural models");
        index.add("both", "neural ranking");

        assertThat(ids("neural ranking", 10)).containsExactly("both", "one");
    }

    @Test
    void ranksShorterDocumentsHigher() {
        index.add("long", "ranking of images, audio, video and speech");
        index.add("short", "ranking images");

        assertThat(ids("ranking", 10)).containsExactly("short", "long");
    }

    @Test
    void countsARepeatedQueryWordOnce() {
        index.add("a", "neural ranking");

        assertThat(bm25.search("ranking ranking", 1)).isEqualTo(bm25.search("ranking", 1));
    }

    @Test
    void returnsAtMostKAndBreaksTiesByInsertionOrder() {
        index.add("first", "ranking");
        index.add("second", "ranking");
        index.add("third", "ranking");

        assertThat(ids("ranking", 2)).containsExactly("first", "second");
        assertThat(ids("ranking", 0)).isEmpty();
    }

    @Test
    void returnsNothingWhenNothingMatches() {
        assertThat(ids("ranking", 10)).isEmpty(); // empty index
        index.add("a", "neural ranking");
        assertThat(ids("quantum", 10)).isEmpty();
        assertThat(ids("the of", 10)).isEmpty();
    }

    private List<String> ids(String query, int k) {
        return bm25.search(query, k).stream().map(Result::id).toList();
    }
}
