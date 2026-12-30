/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.ai.hub.artifact.WordDocument.Section;
import com.bytechef.ee.ai.hub.artifact.exception.InvalidArtifactException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class DocxRendererTest {

    @Test
    void testRenderWritesTitleHeadingsAndParagraphs() throws IOException {
        List<XWPFParagraph> paragraphs = render(
            new WordDocument(
                "Quarterly report",
                List.of(
                    new Section("Summary", List.of("Revenue rose.", "Costs fell.")),
                    new Section("Outlook", List.of("Steady.")))));

        assertThat(paragraphs).extracting(XWPFParagraph::getText)
            .containsExactly("Quarterly report", "Summary", "Revenue rose.", "Costs fell.", "Outlook", "Steady.");
        assertThat(paragraphs).extracting(XWPFParagraph::getStyle)
            .containsExactly("Title", "Heading1", null, null, "Heading1", null);
    }

    @Test
    void testRenderDefinesTheHeadingStyles() throws IOException {
        byte[] content = DocxRenderer.render(new WordDocument(null, List.of(new Section("Summary", List.of()))));

        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content))) {
            assertThat(document.getStyles()
                .getStyle("Heading1")
                .getName()).isEqualTo("heading 1");
            assertThat(document.getStyles()
                .getStyle("Title")
                .getName()).isEqualTo("Title");
        }
    }

    @Test
    void testRenderSkipsEmptyParts() throws IOException {
        List<XWPFParagraph> paragraphs = render(
            new WordDocument(
                " ", Arrays.asList(
                    null, new Section(null, List.of()), new Section("", Arrays.asList(null, " ", "Text")))));

        assertThat(paragraphs).extracting(XWPFParagraph::getText)
            .containsExactly("Text");
    }

    @Test
    void testRenderKeepsLineBreaksOfAParagraph() throws IOException {
        List<XWPFParagraph> paragraphs = render(
            new WordDocument(null, List.of(new Section("Two\nlines", List.of("First\nSecond\r\nThird")))));

        assertThat(paragraphs).extracting(XWPFParagraph::getText)
            .containsExactly("Two lines", "First\nSecond\nThird");
    }

    @Test
    void testRenderDropsCharactersThatXmlForbids() throws IOException {
        List<XWPFParagraph> paragraphs = render(
            new WordDocument(
                "Ti\u0000tle", List.of(new Section("He\u0008ading", List.of("a\u0001b\uD800c \uD83D\uDE00 <w:p>&")))));

        assertThat(paragraphs).extracting(XWPFParagraph::getText)
            .containsExactly("Title", "Heading", "abc \uD83D\uDE00 <w:p>&");
    }

    @Test
    void testRenderRejectsADocumentWithoutText() {
        assertRejected(new WordDocument("Title", null), "sections is required");
        assertRejected(
            new WordDocument("Title", List.of()), "sections must contain at least one heading or paragraph");
        assertRejected(
            new WordDocument("Title", List.of(new Section(" ", List.of("")))),
            "sections must contain at least one heading or paragraph");
    }

    @Test
    void testRenderRejectsTooManyParts() {
        assertRejected(
            new WordDocument(null, Collections.nCopies(201, new Section("Heading", List.of()))),
            "A document can have at most 200 sections");
        assertRejected(
            new WordDocument(null, List.of(new Section("Heading", Collections.nCopies(2001, "Text")))),
            "A document can have at most 2000 paragraphs");
    }

    @Test
    void testRenderAcceptsTheLimits() throws IOException {
        List<Section> sections = differentTexts(200).stream()
            .map(heading -> new Section(heading, List.of()))
            .toList();

        assertThat(render(new WordDocument(null, sections))).hasSize(200);
        assertThat(render(new WordDocument(null, List.of(new Section(null, differentTexts(2000)))))).hasSize(2000);
    }

    @Test
    void testRenderSplitsALongParagraphIntoRuns() throws IOException {
        String text = String.join("\n", differentTexts(10_000));

        List<XWPFParagraph> paragraphs = render(new WordDocument(null, List.of(new Section(null, List.of(text)))));

        assertThat(paragraphs).extracting(XWPFParagraph::getText)
            .containsExactly(text);
        assertThat(paragraphs.getFirst()
            .getRuns()).hasSize(100)
                .allSatisfy(
                    run -> assertThat(run.getCTR()
                        .sizeOfTArray()).isEqualTo(100));
    }

    @Test
    void testRenderRejectsTooManyLines() {
        String text = String.join("\n", Collections.nCopies(5_001, "Line"));

        assertRejected(
            new WordDocument(null, List.of(new Section(null, List.of(text)), new Section(null, List.of(text)))),
            "A document can have at most 10000 lines");
    }

    private static void assertRejected(WordDocument wordDocument, String message) {
        assertThatThrownBy(() -> DocxRenderer.render(wordDocument))
            .isInstanceOf(InvalidArtifactException.class)
            .hasMessage(message);
    }

    private static List<String> differentTexts(int count) {
        return IntStream.range(0, count)
            .mapToObj(index -> String.valueOf(UUID.nameUUIDFromBytes(new byte[] {
                (byte) index, (byte) (index >> 8)
            })))
            .toList();
    }

    private static List<XWPFParagraph> render(WordDocument wordDocument) throws IOException {
        byte[] content = DocxRenderer.render(wordDocument);

        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content))) {
            return document.getParagraphs();
        }
    }
}
