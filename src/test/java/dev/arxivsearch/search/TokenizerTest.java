package dev.arxivsearch.search;

import static dev.arxivsearch.search.Tokenizer.tokenize;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TokenizerTest {

    @Test
    void lowercasesSplitsAndDropsStopwords() {
        assertThat(tokenize("BERT-based Models for Ranking, 2019!"))
                .containsExactly("bert", "based", "models", "ranking", "2019");
    }

    @Test
    void keepsRepeatedWords() {
        assertThat(tokenize("Ranking models for ranking"))
                .containsExactly("ranking", "models", "ranking");
    }

    @Test
    void keepsNonEnglishLetters() {
        assertThat(tokenize("Schrödinger naïve")).containsExactly("schrödinger", "naïve");
    }

    @Test
    void returnsNothingWhenThereAreNoWords() {
        assertThat(tokenize("")).isEmpty();
        assertThat(tokenize("  -- of the ... ")).isEmpty();
    }
}
