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
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.DOCUMENT_PROPERTY;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.EXTRACTION_MODE;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.INCLUDE_LINK_URLS;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.METADATA_TAGS;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.SELECTOR;
import static com.bytechef.component.ai.vectorstore.reader.util.DocumentReaderConstants.SEPARATOR;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.platform.component.definition.ai.vectorstore.DocumentReaderFunction.DOCUMENT_READER;

import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ai.vectorstore.DocumentReaderFunction;
import java.util.List;
import java.util.Map;
import org.springframework.ai.reader.jsoup.JsoupDocumentReader;
import org.springframework.ai.reader.jsoup.config.JsoupDocumentReaderConfig;

/**
 * @author Ivica Cardic
 */
public class HtmlJsoupDocumentReader extends AbstractDocumentReader {

    private static final String DEFAULT_CHARSET = "UTF-8";
    private static final List<String> DEFAULT_METADATA_TAGS = List.of("description", "keywords");
    private static final String DEFAULT_SELECTOR = "body";
    private static final String DEFAULT_SEPARATOR = "\n";

    public static final ClusterElementDefinition<?> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<DocumentReaderFunction>clusterElement("htmlJsoup")
            .title("HTML (Jsoup) Document Reader")
            .description(
                """
                    A document reader that uses Jsoup to parse and extract text content from HTML documents.
                    Jsoup provides robust HTML parsing with support for CSS selectors and DOM traversal.
                    Suitable for processing HTML files and web content.
                    """)
            .type(DOCUMENT_READER)
            .properties(
                DOCUMENT_PROPERTY,
                string(EXTRACTION_MODE)
                    .label("Extraction Mode")
                    .description("How the text is extracted from the HTML document.")
                    .options(
                        option(
                            "Selected elements, one document", ExtractionMode.SELECTOR.name(),
                            "Joins the text of the elements matching the selector into one document."),
                        option(
                            "Selected elements, one document each", ExtractionMode.GROUP_BY_ELEMENT.name(),
                            "Creates a separate document for each element matching the selector."),
                        option(
                            "Whole body, one document", ExtractionMode.ALL_ELEMENTS.name(),
                            "Takes the text of the entire body into one document and ignores the selector."))
                    .defaultValue(ExtractionMode.SELECTOR.name())
                    .required(false),
                string(SELECTOR)
                    .label("Selector")
                    .description("The CSS selector of the elements to extract the text from, for example 'p' or " +
                        "'div.article'.")
                    .displayCondition("%s != '%s'".formatted(EXTRACTION_MODE, ExtractionMode.ALL_ELEMENTS.name()))
                    .defaultValue(DEFAULT_SELECTOR)
                    .required(false),
                string(SEPARATOR)
                    .label("Separator")
                    .description("The text placed between the texts of the selected elements.")
                    .displayCondition("%s == '%s'".formatted(EXTRACTION_MODE, ExtractionMode.SELECTOR.name()))
                    .defaultValue(DEFAULT_SEPARATOR)
                    .required(false),
                string(CHARSET)
                    .label("Charset")
                    .description("The character encoding of the HTML document.")
                    .defaultValue(DEFAULT_CHARSET)
                    .required(false)
                    .advancedOption(true),
                bool(INCLUDE_LINK_URLS)
                    .label("Include Link URLs")
                    .description("Whether to add the URLs of all links in the document to the metadata as 'linkUrls'.")
                    .defaultValue(false)
                    .required(false)
                    .advancedOption(true),
                array(METADATA_TAGS)
                    .label("Metadata Tags")
                    .description("The names of the <meta> tags whose content is added to the metadata.")
                    .items(string())
                    .defaultValue(DEFAULT_METADATA_TAGS.toArray(String[]::new))
                    .required(false)
                    .advancedOption(true),
                object(ADDITIONAL_METADATA)
                    .label("Additional Metadata")
                    .description("Metadata added to every document read.")
                    .additionalProperties(string())
                    .required(false)
                    .advancedOption(true))
            .object(() -> HtmlJsoupDocumentReader::apply);

    protected static org.springframework.ai.document.DocumentReader apply(
        Parameters inputParameters, Parameters connectionParameters, Context context) {

        FileResult result = getFile(inputParameters, context);

        FileEntry fileEntry = result.fileEntry();

        return withFilename(
            new JsoupDocumentReader(result.fileSystemResource(), createConfig(inputParameters)), fileEntry.getName());
    }

    static JsoupDocumentReaderConfig createConfig(Parameters inputParameters) {
        ExtractionMode extractionMode = ExtractionMode.valueOf(
            inputParameters.getString(EXTRACTION_MODE, ExtractionMode.SELECTOR.name()));
        Map<String, Object> additionalMetadata = inputParameters.getMap(ADDITIONAL_METADATA, Object.class, Map.of());

        return JsoupDocumentReaderConfig.builder()
            .charset(inputParameters.getString(CHARSET, DEFAULT_CHARSET))
            .selector(inputParameters.getString(SELECTOR, DEFAULT_SELECTOR))
            .separator(inputParameters.getString(SEPARATOR, DEFAULT_SEPARATOR))
            .allElements(extractionMode == ExtractionMode.ALL_ELEMENTS)
            .groupByElement(extractionMode == ExtractionMode.GROUP_BY_ELEMENT)
            .includeLinkUrls(inputParameters.getBoolean(INCLUDE_LINK_URLS, false))
            .metadataTags(inputParameters.getList(METADATA_TAGS, String.class, DEFAULT_METADATA_TAGS))
            .additionalMetadata(additionalMetadata)
            .build();
    }

    enum ExtractionMode {

        ALL_ELEMENTS, GROUP_BY_ELEMENT, SELECTOR
    }
}
