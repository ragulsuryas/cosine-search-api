package dev.arxivsearch.search;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Reciprocal rank fusion: merges two ranked lists using only the positions, because BM25 scores and
 * vector similarities are on different scales and cannot be added.
 */
public final class RankFusion {

    /** A larger K makes the difference between the top positions smaller. 60 is the usual choice. */
    public static final int K = 60;

    /** A rank is null when that list does not contain the item. */
    public record Fused(String id, double score, Integer keywordRank, Integer semanticRank) {
    }

    private RankFusion() {
    }

    /** Both lists are best first. The result has every item of either list, best first. */
    public static List<Fused> fuse(List<String> keyword, List<String> semantic) {
        Set<String> ids = new LinkedHashSet<>(keyword);
        ids.addAll(semantic);
        return ids.stream()
                .map(id -> {
                    Integer first = rank(keyword, id);
                    Integer second = rank(semantic, id);
                    return new Fused(id, share(first) + share(second), first, second);
                })
                .sorted(Comparator.comparingDouble(Fused::score).reversed()) // ties keep keyword order
                .toList();
    }

    private static Integer rank(List<String> list, String id) {
        int position = list.indexOf(id);
        return position < 0 ? null : position + 1;
    }

    private static double share(Integer rank) {
        return rank == null ? 0 : 1.0 / (K + rank);
    }
}
