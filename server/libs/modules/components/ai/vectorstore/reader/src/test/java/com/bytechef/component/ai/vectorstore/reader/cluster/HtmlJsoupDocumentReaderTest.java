/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.ai.vectorstore.reader.cluster;

import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.ADDITIONAL_METADATA;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.CHARSET;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.EXTRACTION_MODE;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.INCLUDE_LINK_URLS;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.METADATA_TAGS;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.SELECTOR;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.SEPARATOR;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.ai.vectorstore.reader.cluster.HtmlJsoupDocumentReader.ExtractionMode;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.jsoup.JsoupDocumentReader;
import org.springframework.ai.reader.jsoup.config.JsoupDocumentReaderConfig;
import org.springframework.core.io.FileSystemResource;

/**
 * @author Ivica Cardic
 */
class HtmlJsoupDocumentReaderTest {

    private static final String HTML = """
        <html>
          <head>
            <title>Guide</title>
            <meta name="description" content="A short guide">
            <meta name="author" content="Jane">
          </head>
          <body>
            <p>First</p>
            <p>Second</p>
            <div>Footer <a href="https://example.com/next">next</a></div>
          </body>
        </html>
        """;

    @TempDir
    private Path tempDirectory;

    @Test
    void testCreateConfigWithDefaults() {
        JsoupDocumentReaderConfig config = HtmlJsoupDocumentReader.createConfig(MockParametersFactory.create(Map.of()));

        assertThat(config.charset).isEqualTo("UTF-8");
        assertThat(config.selector).isEqualTo("body");
        assertThat(config.separator).isEqualTo("\n");
        assertThat(config.allElements).isFalse();
        assertThat(config.groupByElement).isFalse();
        assertThat(config.includeLinkUrls).isFalse();
        assertThat(config.metadataTags).containsExactly("description", "keywords");
        assertThat(config.additionalMetadata).isEmpty();
    }

    @Test
    void testCreateConfigWithAllParameters() {
        JsoupDocumentReaderConfig config = HtmlJsoupDocumentReader.createConfig(
            MockParametersFactory.create(
                Map.of(
                    ADDITIONAL_METADATA, Map.of("source", "docs"),
                    CHARSET, "ISO-8859-1",
                    EXTRACTION_MODE, ExtractionMode.GROUP_BY_ELEMENT.name(),
                    INCLUDE_LINK_URLS, true,
                    METADATA_TAGS, List.of("author"),
                    SELECTOR, "p",
                    SEPARATOR, " | ")));

        assertThat(config.charset).isEqualTo("ISO-8859-1");
        assertThat(config.selector).isEqualTo("p");
        assertThat(config.separator).isEqualTo(" | ");
        assertThat(config.allElements).isFalse();
        assertThat(config.groupByElement).isTrue();
        assertThat(config.includeLinkUrls).isTrue();
        assertThat(config.metadataTags).containsExactly("author");
        assertThat(config.additionalMetadata).containsEntry("source", "docs");
    }

    @Test
    void testReadSelectorJoinsElements() throws IOException {
        List<Document> documents = read(
            Map.of(EXTRACTION_MODE, ExtractionMode.SELECTOR.name(), SELECTOR, "p", SEPARATOR, " | "));

        assertThat(documents).hasSize(1);

        Document document = documents.getFirst();

        assertThat(document.getText()).isEqualTo("First | Second");
        assertThat(document.getMetadata()).containsEntry("title", "Guide")
            .containsEntry("description", "A short guide");
    }

    @Test
    void testReadGroupByElementCreatesDocumentPerElement() throws IOException {
        List<Document> documents = read(
            Map.of(EXTRACTION_MODE, ExtractionMode.GROUP_BY_ELEMENT.name(), SELECTOR, "p"));

        assertThat(documents).extracting(Document::getText)
            .containsExactly("First", "Second");
    }

    @Test
    void testReadAllElementsIgnoresSelector() throws IOException {
        List<Document> documents = read(
            Map.of(EXTRACTION_MODE, ExtractionMode.ALL_ELEMENTS.name(), SELECTOR, "p"));

        assertThat(documents).hasSize(1);

        Document document = documents.getFirst();

        assertThat(document.getText()).isEqualTo("First Second Footer next");
    }

    @Test
    void testReadAddsMetadata() throws IOException {
        List<Document> documents = read(
            Map.of(
                ADDITIONAL_METADATA, Map.of("source", "docs"),
                INCLUDE_LINK_URLS, true,
                METADATA_TAGS, List.of("author")));

        Document document = documents.getFirst();

        assertThat(document.getMetadata()).containsEntry("author", "Jane")
            .containsEntry("linkUrls", List.of("https://example.com/next"))
            .containsEntry("source", "docs")
            .doesNotContainKey("description");
    }

    private List<Document> read(Map<String, Object> parameters) throws IOException {
        Path htmlFile = tempDirectory.resolve("guide.html");

        Files.writeString(htmlFile, HTML, StandardCharsets.UTF_8);

        JsoupDocumentReader reader = new JsoupDocumentReader(
            new FileSystemResource(htmlFile),
            HtmlJsoupDocumentReader.createConfig(MockParametersFactory.create(parameters)));

        return reader.read();
    }
}
