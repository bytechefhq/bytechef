/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import com.bytechef.ee.ai.hub.artifact.WordDocument.Section;
import com.bytechef.ee.ai.hub.artifact.exception.InvalidArtifactException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.util.List;
import java.util.Objects;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFStyles;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTDecimalNumber;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPPrGeneral;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTString;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTStyle;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STStyleType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class DocxRenderer {

    static final String HEADING_STYLE_ID = "Heading1";
    static final int MAX_LINES = 10_000;
    static final int MAX_LINES_PER_RUN = 100;
    static final int MAX_PARAGRAPHS = 2000;
    static final int MAX_SECTIONS = 200;
    static final String TITLE_STYLE_ID = "Title";

    private DocxRenderer() {
    }

    static byte[] render(WordDocument wordDocument) {
        List<Section> sections = getSections(wordDocument);

        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            addStyles(document);
            addStyledLine(document, TITLE_STYLE_ID, 24, wordDocument.title());

            for (Section section : sections) {
                addStyledLine(document, HEADING_STYLE_ID, 16, section.heading());

                for (String paragraph : getParagraphs(section)) {
                    addParagraph(document, paragraph);
                }
            }

            document.write(output);

            return output.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException("The Word document could not be written", exception);
        }
    }

    private static void addParagraph(XWPFDocument document, String text) {
        XWPFParagraph paragraph = document.createParagraph();

        paragraph.setSpacingAfter(160);

        List<String> lines = text.lines()
            .toList();

        for (int startIndex = 0; startIndex < lines.size(); startIndex += MAX_LINES_PER_RUN) {
            int endIndex = Math.min(startIndex + MAX_LINES_PER_RUN, lines.size());

            addRun(paragraph, lines.subList(startIndex, endIndex), startIndex > 0);
        }
    }

    private static void addRun(XWPFParagraph paragraph, List<String> lines, boolean breakFirst) {
        XWPFRun run = paragraph.createRun();

        for (int index = 0; index < lines.size(); index++) {
            if (breakFirst || index > 0) {
                run.addBreak();
            }

            run.setText(lines.get(index), index);
        }
    }

    private static void addStyle(XWPFStyles styles, String styleId, String name, Integer outlineLevel) {
        CTStyle ctStyle = CTStyle.Factory.newInstance();

        ctStyle.setStyleId(styleId);
        ctStyle.setType(STStyleType.PARAGRAPH);

        CTString ctName = ctStyle.addNewName();

        ctName.setVal(name);

        ctStyle.addNewQFormat();

        if (outlineLevel != null) {
            CTPPrGeneral ctParagraphProperties = ctStyle.addNewPPr();

            CTDecimalNumber ctOutlineLevel = ctParagraphProperties.addNewOutlineLvl();

            ctOutlineLevel.setVal(BigInteger.valueOf(outlineLevel));
        }

        styles.addStyle(new XWPFStyle(ctStyle));
    }

    private static void addStyledLine(XWPFDocument document, String styleId, int fontSize, String text) {
        String line = XmlTextUtils.toLine(text);

        if (line.isEmpty()) {
            return;
        }

        XWPFParagraph paragraph = document.createParagraph();

        paragraph.setStyle(styleId);
        paragraph.setKeepNext(true);
        paragraph.setSpacingAfter(120);
        paragraph.setSpacingBefore(240);

        XWPFRun run = paragraph.createRun();

        run.setBold(true);
        run.setFontSize(fontSize);
        run.setText(line);
    }

    private static void addStyles(XWPFDocument document) {
        XWPFStyles styles = document.createStyles();

        addStyle(styles, TITLE_STYLE_ID, "Title", null);
        addStyle(styles, HEADING_STYLE_ID, "heading 1", 0);
    }

    private static List<String> getParagraphs(Section section) {
        return section.paragraphs()
            .stream()
            .map(XmlTextUtils::toValidText)
            .filter(paragraph -> !paragraph.isBlank())
            .toList();
    }

    private static List<Section> getSections(WordDocument wordDocument) {
        List<Section> sections = wordDocument.sections();

        if (sections == null) {
            throw new InvalidArtifactException("sections is required");
        }

        if (sections.size() > MAX_SECTIONS) {
            throw new InvalidArtifactException("A document can have at most " + MAX_SECTIONS + " sections");
        }

        for (int index = 0; index < sections.size(); index++) {
            Section section = sections.get(index);

            if (section != null && section.paragraphs() == null) {
                throw new InvalidArtifactException(
                    "Section " + (index + 1) + " has no paragraphs, use an empty list for a heading alone");
            }
        }

        List<Section> filledSections = sections.stream()
            .filter(Objects::nonNull)
            .filter(section -> {
                List<String> paragraphs = getParagraphs(section);

                return !paragraphs.isEmpty() || !XmlTextUtils.toLine(section.heading())
                    .isEmpty();
            })
            .toList();

        if (filledSections.isEmpty()) {
            throw new InvalidArtifactException("sections must contain at least one heading or paragraph");
        }

        int paragraphCount = filledSections.stream()
            .mapToInt(section -> getParagraphs(section).size())
            .sum();

        if (paragraphCount > MAX_PARAGRAPHS) {
            throw new InvalidArtifactException("A document can have at most " + MAX_PARAGRAPHS + " paragraphs");
        }

        long lineCount = filledSections.stream()
            .flatMap(section -> getParagraphs(section).stream())
            .mapToLong(paragraph -> paragraph.lines()
                .count())
            .sum();

        if (lineCount > MAX_LINES) {
            throw new InvalidArtifactException("A document can have at most " + MAX_LINES + " lines");
        }

        return filledSections;
    }
}
