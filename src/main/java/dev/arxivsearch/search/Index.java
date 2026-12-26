package dev.arxivsearch.search;

import dev.arxivsearch.search.InvertedIndex.Posting;
import java.util.List;

/** What BM25 needs from an index, whether it is held in memory or read from disk. */
public interface Index {

    /** Empty if no document contains the word. The word must already be tokenized. */
    List<Posting> postings(String word);

    String id(int doc);

    /** Number of words in the document, stopwords excluded. */
    int length(int doc);

    int size();

    double averageLength();
}
