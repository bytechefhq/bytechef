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
        byte[] content = DocxRenderer.render(new WordDocument(null, List.of(new Section("Summary", null))));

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
                    null, new Section(null, null), new Section("", Arrays.asList(null, " ", "Text")))));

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

    private static void assertRejected(WordDocument wordDocument, String message) {
        assertThatThrownBy(() -> DocxRenderer.render(wordDocument))
            .isInstanceOf(InvalidArtifactException.class)
            .hasMessage(message);
    }

    private static List<XWPFParagraph> render(WordDocument wordDocument) throws IOException {
        byte[] content = DocxRenderer.render(wordDocument);

        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content))) {
            return document.getParagraphs();
        }
    }
}
