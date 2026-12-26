package dev.arxivsearch.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class RankFusionTest {

    @Test
    void anItemInBothListsBeatsTheTopOfOneList() {
        var fused = RankFusion.fuse(List.of("a", "b"), List.of("c", "b"));

        assertThat(fused).extracting(RankFusion.Fused::id).containsExactly("b", "a", "c");
        assertThat(fused.get(0).score()).isEqualTo(2.0 / 62);
        assertThat(fused.get(1)).isEqualTo(new RankFusion.Fused("a", 1.0 / 61, 1, null));
    }
}
