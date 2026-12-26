package dev.arxivsearch.semantic;

import java.util.List;

/** Finds the papers whose vectors are closest to a query vector. */
public interface VectorStore {

    record Match(String title, String url, double score, List<String> categories, String created) {
    }

    /** The k closest papers, closest first. */
    List<Match> search(float[] vector, int k);
}
