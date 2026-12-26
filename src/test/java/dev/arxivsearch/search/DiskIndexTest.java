package dev.arxivsearch.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiskIndexTest {

    @TempDir
    Path directory;

    private static InvertedIndex sample() {
        InvertedIndex index = new InvertedIndex();
        index.add("a", "neural ranking of documents");
        index.add("b", "ranking ranking café images");
        index.add("c", "speech models");
        return index;
    }

    @Test
    void ranksExactlyLikeTheIndexInMemory() throws IOException {
        InvertedIndex memory = sample();
        DiskIndex.write(memory, directory, "v1");
        DiskIndex disk = DiskIndex.open(directory, "v1").orElseThrow();

        for (String query : List.of("neural ranking", "café", "models images", "missing")) {
            assertThat(new Bm25Search(disk).search(query, 10))
                    .isEqualTo(new Bm25Search(memory).search(query, 10));
        }
        assertThat(disk.averageLength()).isEqualTo(memory.averageLength());
    }

    @Test
    void isNotUsedWhenMissingOrBuiltFromOtherData() throws IOException {
        assertThat(DiskIndex.open(directory, "v1")).isEmpty();

        DiskIndex.write(sample(), directory, "v1");

        assertThat(DiskIndex.open(directory, "v2")).isEmpty();
    }
}
