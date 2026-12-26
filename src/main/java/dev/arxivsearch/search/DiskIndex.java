package dev.arxivsearch.search;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.arxivsearch.search.InvertedIndex.Posting;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * An index saved as three JSON files. The word positions and document lengths are loaded into
 * memory; the posting lists stay on disk and only those of the query words are read.
 *
 * <pre>
 * postings.jsonl  one line per word: [doc,count,doc,count,...]
 * terms.json      word -> [where its line starts in postings.jsonl, how many bytes it is]
 * docs.json       document ids and lengths, and a stamp of the data the index was built from
 * </pre>
 */
public final class DiskIndex implements Index {

    private record Docs(String source, List<String> ids, int[] lengths) {
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Map<String, long[]> terms;
    private final Docs docs;
    private final double averageLength;
    private final FileChannel postings;

    private DiskIndex(Path directory, Docs docs) throws IOException {
        this.docs = docs;
        this.terms = JSON.readValue(directory.resolve("terms.json").toFile(), new TypeReference<>() {
        });
        this.postings = FileChannel.open(directory.resolve("postings.jsonl"));
        long total = 0;
        for (int length : docs.lengths()) {
            total += length;
        }
        this.averageLength = docs.lengths().length == 0 ? 0 : (double) total / docs.lengths().length;
    }

    /** Saves an index built in memory. `source` identifies the data, to notice when it changes. */
    public static void write(InvertedIndex index, Path directory, String source) throws IOException {
        Files.createDirectories(directory);
        Files.deleteIfExists(directory.resolve("docs.json")); // until it is back, the index is incomplete

        Map<String, long[]> terms = new HashMap<>();
        long position = 0;
        Path temporary = directory.resolve("postings.tmp");
        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(temporary))) {
            for (String word : index.words()) {
                List<Posting> list = index.postings(word);
                int[] numbers = new int[list.size() * 2];
                for (int i = 0; i < list.size(); i++) {
                    numbers[2 * i] = list.get(i).doc();
                    numbers[2 * i + 1] = list.get(i).count();
                }
                byte[] line = JSON.writeValueAsBytes(numbers);
                out.write(line);
                out.write('\n');
                terms.put(word, new long[] {position, line.length});
                position += line.length + 1;
            }
        }
        Files.move(temporary, directory.resolve("postings.jsonl"), StandardCopyOption.REPLACE_EXISTING);
        JSON.writeValue(directory.resolve("terms.json").toFile(), terms);

        List<String> ids = new ArrayList<>();
        int[] lengths = new int[index.size()];
        for (int doc = 0; doc < index.size(); doc++) {
            ids.add(index.id(doc));
            lengths[doc] = index.length(doc);
        }
        JSON.writeValue(directory.resolve("docs.json").toFile(), new Docs(source, ids, lengths));
    }

    /** Empty if there is no complete index in the directory built from this source. */
    public static Optional<DiskIndex> open(Path directory, String source) throws IOException {
        Path file = directory.resolve("docs.json");
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        Docs docs = JSON.readValue(file.toFile(), Docs.class);
        return docs.source().equals(source) ? Optional.of(new DiskIndex(directory, docs)) : Optional.empty();
    }

    @Override
    public List<Posting> postings(String word) {
        long[] where = terms.get(word);
        if (where == null) {
            return List.of();
        }
        try {
            ByteBuffer line = ByteBuffer.allocate((int) where[1]);
            while (line.hasRemaining()) { // reading at a position is safe from several threads
                if (postings.read(line, where[0] + line.position()) < 0) {
                    throw new IOException("postings file is shorter than expected");
                }
            }
            int[] numbers = JSON.readValue(line.array(), int[].class);
            List<Posting> list = new ArrayList<>(numbers.length / 2);
            for (int i = 0; i < numbers.length; i += 2) {
                list.add(new Posting(numbers[i], numbers[i + 1]));
            }
            return list;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public String id(int doc) {
        return docs.ids().get(doc);
    }

    @Override
    public int length(int doc) {
        return docs.lengths()[doc];
    }

    @Override
    public int size() {
        return docs.lengths().length;
    }

    @Override
    public double averageLength() {
        return averageLength;
    }
}
