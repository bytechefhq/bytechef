/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.ai.hub.artifact.Presentation.Slide;
import com.bytechef.ee.ai.hub.artifact.exception.InvalidArtifactException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class PptxRendererTest {

    @Test
    void testRenderWritesATitleSlideAndTheSlides() throws IOException {
        assertThat(
            render(
                new Presentation(
                    "Pitch",
                    List.of(
                        new Slide("Problem", List.of("Slow", "Costly")), new Slide("Solution", List.of("Fast"))))))
                            .containsExactly(
                                List.of("Pitch"), List.of("Problem", "Slow", "Costly"), List.of("Solution", "Fast"));
    }

    @Test
    void testRenderWithoutATitleHasNoTitleSlide() throws IOException {
        assertThat(render(new Presentation(" ", List.of(new Slide("Problem", List.of("Slow"))))))
            .containsExactly(List.of("Problem", "Slow"));
    }

    @Test
    void testRenderSkipsEmptyParts() throws IOException {
        assertThat(
            render(
                new Presentation(
                    null,
                    Arrays.asList(
                        null, new Slide(null, List.of()), new Slide("Only a title", List.of()),
                        new Slide("", Arrays.asList(null, " ", "Only a bullet"))))))
                            .containsExactly(List.of("Only a title"), List.of("Only a bullet"));
    }

    @Test
    void testRenderDropsCharactersThatXmlForbids() throws IOException {
        assertThat(
            render(
                new Presentation(
                    "Ti\u0000tle", List.of(new Slide("a\u0001b\nc", List.of("d\uD800e \uD83D\uDE00 <a:t>&"))))))
                        .containsExactly(List.of("Title"), List.of("ab c", "de \uD83D\uDE00 <a:t>&"));
    }

    @Test
    void testRenderShrinksTheTextOfAFullSlide() throws IOException {
        double shortFontSize = getBulletFontSize(List.of("Short"));
        double longFontSize = getBulletFontSize(Collections.nCopies(20, "A bullet that is about as long as a line"));

        assertThat(shortFontSize).isEqualTo(28);
        assertThat(longFontSize).isEqualTo(12);
    }

    @Test
    void testRenderRejectsAPresentationWithoutText() {
        assertRejected(new Presentation("Pitch", null), "slides is required");
        assertRejected(new Presentation("Pitch", List.of()), "slides must contain at least one title or bullet");
    }

    @Test
    void testRenderRejectsTooManyParts() {
        assertRejected(
            new Presentation(null, Collections.nCopies(101, new Slide("Slide", List.of()))),
            "A presentation can have at most 100 slides");
        assertRejected(
            new Presentation(null, List.of(new Slide("Slide", Collections.nCopies(21, "Bullet")))),
            "A slide can have at most 20 bullets");
    }

    @Test
    void testRenderAcceptsTheLimits() throws IOException {
        assertThat(render(new Presentation(null, Collections.nCopies(100, new Slide("Slide", List.of())))))
            .hasSize(100);
        assertThat(render(new Presentation(null, List.of(new Slide(null, Collections.nCopies(20, "Bullet"))))))
            .containsExactly(Collections.nCopies(20, "Bullet"));
    }

    @Test
    void testRenderRejectsASlideWhoseTextDoesNotFit() {
        assertRejected(
            new Presentation(
                "Pitch",
                Arrays.asList(null, new Slide("Fits", List.of("Short")),
                    new Slide("Full", List.of("a".repeat(10_000))))),
            "Slide 3 has too much text, split it into several slides");
    }

    private static void assertRejected(Presentation presentation, String message) {
        assertThatThrownBy(() -> PptxRenderer.render(presentation))
            .isInstanceOf(InvalidArtifactException.class)
            .hasMessage(message);
    }

    private static double getBulletFontSize(List<String> bullets) throws IOException {
        byte[] content = PptxRenderer.render(new Presentation(null, List.of(new Slide(null, bullets))));

        try (XMLSlideShow slideShow = new XMLSlideShow(new ByteArrayInputStream(content))) {
            XSLFSlide slide = slideShow.getSlides()
                .getFirst();
            XSLFTextParagraph paragraph = slide.getPlaceholders()[0].getTextParagraphs()
                .getFirst();

            assertThat(paragraph.isBullet()).isTrue();

            return paragraph.getTextRuns()
                .getFirst()
                .getFontSize();
        }
    }

    private static List<List<String>> render(Presentation presentation) throws IOException {
        byte[] content = PptxRenderer.render(presentation);

        try (XMLSlideShow slideShow = new XMLSlideShow(new ByteArrayInputStream(content))) {
            List<List<String>> slideTexts = new ArrayList<>();

            for (XSLFSlide slide : slideShow.getSlides()) {
                List<String> texts = new ArrayList<>();

                for (XSLFTextShape textShape : slide.getPlaceholders()) {
                    for (XSLFTextParagraph paragraph : textShape.getTextParagraphs()) {
                        texts.add(paragraph.getText());
                    }
                }

                slideTexts.add(texts);
            }

            return slideTexts;
        }
    }
}
