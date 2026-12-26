package dev.arxivsearch.api;

import java.io.IOException;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class SearchConfig {

    /** Built once at startup; the service accepts requests only after it has loaded. */
    @Bean
    PaperSearch paperSearch(@Value("${search.data-file}") String dataFile,
                            @Value("${search.index-dir}") String indexDir) throws IOException {
        // Spring's own String-to-Path conversion rejects relative paths that start with ".."
        return new PaperSearch(Path.of(dataFile), Path.of(indexDir));
    }
}
