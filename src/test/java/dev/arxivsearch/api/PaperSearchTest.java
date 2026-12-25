package dev.arxivsearch.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.arxivsearch.api.PaperSearch.Hit;
import dev.arxivsearch.api.PaperSearch.Paper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PaperSearchTest {

    private static final String PAPERS = """
            {"id":"1","title":"Neural ranking","abstract":"We rank documents.","authors":"A. One","categories":["cs.IR"],"created":"2020-01-01"}
            {"id":"2","title":"Image models","abstract":"We study ranking of images and video.","authors":"B. Two","categories":["cs.LG"],"created":"2021-01-01"}
            {"id":"3","title":"Speech","abstract":"Audio only.","authors":"C. Three","categories":["cs.CL"],"created":"2022-01-01"}
            """;

    @TempDir
    Path dir;

    private PaperSearch search;

    @BeforeEach
    void load() throws IOException {
        search = new PaperSearch(Files.writeString(dir.resolve("papers.jsonl"), PAPERS));
    }

    @Test
    void returnsTheMatchingPaperWithItsDetails() {
        assertThat(search.size()).isEqualTo(3);
        assertThat(search.search("speech", 10)).extracting(Hit::paper).containsExactly(
                new Paper("3", "Speech", "Audio only.", "C. Three", List.of("cs.CL"), "2022-01-01"));
    }

    @Test
    void searchesBothTitleAndAbstract() {
        assertThat(ids("neural", 10)).containsExactly("1"); // title only
        assertThat(ids("audio", 10)).containsExactly("3");  // abstract only
    }

    @Test
    void returnsAtMostKBestFirst() {
        assertThat(ids("ranking", 10)).containsExactly("1", "2");
        assertThat(ids("ranking", 1)).containsExactly("1");
    }

    @Test
    void returnsNothingWhenNothingMatches() {
        assertThat(ids("quantum", 10)).isEmpty();
    }

    @Test
    void failsWhenTheFileIsMissing() {
        assertThatThrownBy(() -> new PaperSearch(dir.resolve("missing.jsonl")))
                .isInstanceOf(NoSuchFileException.class);
    }

    private List<String> ids(String query, int k) {
        return search.search(query, k).stream().map(hit -> hit.paper().id()).toList();
    }
}
