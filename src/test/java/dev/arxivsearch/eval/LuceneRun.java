package dev.arxivsearch.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.arxivsearch.search.Tokenizer;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.core.WhitespaceAnalyzer;
import org.apache.lucene.analysis.en.EnglishAnalyzer;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause.Occur;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;

/** Lucene baseline for the same dataset: <dataset dir> <output dir> */
public final class LuceneRun {

    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws IOException {
        Path dataset = Path.of(args[0]);
        Path out = Path.of(args[1]);

        // Same words as our index, so only the scoring differs.
        run(dataset, out.resolve("lucene-our-tokens.run"), new WhitespaceAnalyzer(),
                text -> String.join(" ", Tokenizer.tokenize(text)));
        run(dataset, out.resolve("lucene-standard.run"),
                new StandardAnalyzer(EnglishAnalyzer.ENGLISH_STOP_WORDS_SET), UnaryOperator.identity());
        run(dataset, out.resolve("lucene-english.run"), new EnglishAnalyzer(), UnaryOperator.identity());
    }

    private static void run(Path dataset, Path runFile, Analyzer analyzer, UnaryOperator<String> prepare)
            throws IOException {
        BM25Similarity similarity = new BM25Similarity(1.2f, 0.75f);
        try (Directory directory = new ByteBuffersDirectory()) {
            try (IndexWriter writer = new IndexWriter(directory,
                    new IndexWriterConfig(analyzer).setSimilarity(similarity))) {
                for (String line : Files.readAllLines(dataset.resolve("corpus.jsonl"))) {
                    JsonNode json = JSON.readTree(line);
                    Document doc = new Document();
                    doc.add(new StoredField("id", json.get("_id").asText()));
                    String text = json.get("title").asText() + " " + json.get("text").asText();
                    doc.add(new TextField("text", prepare.apply(text), Field.Store.NO));
                    writer.addDocument(doc);
                }
            }

            Set<String> testQueries = Files.readAllLines(dataset.resolve("qrels/test.tsv")).stream()
                    .skip(1)
                    .map(line -> line.split("\t")[0])
                    .collect(Collectors.toSet());

            try (DirectoryReader reader = DirectoryReader.open(directory);
                    PrintWriter run = new PrintWriter(Files.newBufferedWriter(runFile))) {
                IndexSearcher searcher = new IndexSearcher(reader);
                searcher.setSimilarity(similarity);
                for (String line : Files.readAllLines(dataset.resolve("queries.jsonl"))) {
                    JsonNode query = JSON.readTree(line);
                    String queryId = query.get("_id").asText();
                    if (!testQueries.contains(queryId)) {
                        continue;
                    }
                    var anyWord = new BooleanQuery.Builder();
                    for (String word : words(analyzer, prepare.apply(query.get("text").asText()))) {
                        anyWord.add(new TermQuery(new Term("text", word)), Occur.SHOULD);
                    }
                    int rank = 0;
                    for (var hit : searcher.search(anyWord.build(), 100).scoreDocs) {
                        String id = searcher.storedFields().document(hit.doc).get("id");
                        run.println(queryId + " Q0 " + id + " " + ++rank + " " + hit.score + " lucene");
                    }
                }
            }
        }
    }

    /** The distinct words of a query, as the analyzer splits them. */
    private static Set<String> words(Analyzer analyzer, String text) throws IOException {
        var words = new ArrayList<String>();
        try (var stream = analyzer.tokenStream("text", text)) {
            var term = stream.addAttribute(CharTermAttribute.class);
            stream.reset();
            while (stream.incrementToken()) {
                words.add(term.toString());
            }
            stream.end();
        }
        return new LinkedHashSet<>(words);
    }
}
