/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import com.bytechef.ee.ai.hub.artifact.Presentation.Slide;
import com.bytechef.ee.ai.hub.artifact.exception.InvalidArtifactException;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.apache.poi.sl.usermodel.Placeholder;
import org.apache.poi.xslf.usermodel.SlideLayout;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFSlideLayout;
import org.apache.poi.xslf.usermodel.XSLFSlideMaster;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class PptxRenderer {

    static final int MAX_BULLETS = 20;
    static final int MAX_SLIDES = 100;

    private static final double AVERAGE_CHARACTER_WIDTH = 0.5;
    private static final double[] FONT_SIZES = {
        28, 24, 20, 18, 16, 14, 12, 10
    };
    private static final double LINE_HEIGHT = 1.4;

    private PptxRenderer() {
    }

    static byte[] render(Presentation presentation) {
        List<Slide> slides = getSlides(presentation);

        try (XMLSlideShow slideShow = new XMLSlideShow(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            String title = XmlTextUtils.toLine(presentation.title());

            if (!title.isEmpty()) {
                XSLFSlide titleSlide = createSlide(slideShow, SlideLayout.TITLE);

                setTitle(titleSlide, Placeholder.CENTERED_TITLE, title);
                removePlaceholder(titleSlide, Placeholder.SUBTITLE);
            }

            for (int index = 0; index < slides.size(); index++) {
                Slide slide = slides.get(index);

                if (!isEmpty(slide)) {
                    addSlide(slideShow, slide, index + 1);
                }
            }

            slideShow.write(output);

            return output.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException("The presentation could not be written", exception);
        }
    }

    private static void addSlide(XMLSlideShow slideShow, Slide slide, int slideNumber) {
        List<String> bullets = getBullets(slide);

        XSLFSlide xslfSlide = createSlide(slideShow, SlideLayout.TITLE_AND_CONTENT);

        setTitle(xslfSlide, Placeholder.TITLE, XmlTextUtils.toLine(slide.title()));

        if (bullets.isEmpty()) {
            removePlaceholder(xslfSlide, Placeholder.CONTENT);

            return;
        }

        XSLFTextShape contentShape = getPlaceholder(xslfSlide, Placeholder.CONTENT);

        double fontSize = getFontSize(bullets, contentShape.getAnchor(), slideNumber);

        contentShape.clearText();

        for (String bullet : bullets) {
            XSLFTextParagraph paragraph = contentShape.addNewTextParagraph();

            XSLFTextRun run = paragraph.addNewTextRun();

            run.setFontSize(fontSize);
            run.setText(bullet);
        }

        List<XSLFTextParagraph> paragraphs = contentShape.getTextParagraphs();

        contentShape.removeTextParagraph(paragraphs.getFirst());
    }

    private static XSLFSlide createSlide(XMLSlideShow slideShow, SlideLayout slideLayout) {
        List<XSLFSlideMaster> slideMasters = slideShow.getSlideMasters();

        XSLFSlideMaster slideMaster = slideMasters.getFirst();

        XSLFSlideLayout xslfSlideLayout = slideMaster.getLayout(slideLayout);

        return slideShow.createSlide(xslfSlideLayout);
    }

    private static List<String> getBullets(Slide slide) {
        return slide.bullets()
            .stream()
            .map(XmlTextUtils::toLine)
            .filter(bullet -> !bullet.isEmpty())
            .toList();
    }

    private static double getFontSize(List<String> bullets, Rectangle2D anchor, int slideNumber) {
        for (double fontSize : FONT_SIZES) {
            double charactersPerLine = anchor.getWidth() * 0.9 / (fontSize * AVERAGE_CHARACTER_WIDTH);

            double lineCount = bullets.stream()
                .mapToDouble(bullet -> Math.ceil(bullet.length() / charactersPerLine))
                .sum();

            if (lineCount * fontSize * LINE_HEIGHT <= anchor.getHeight()) {
                return fontSize;
            }
        }

        throw new InvalidArtifactException(
            "Slide " + slideNumber + " has too much text, split it into several slides");
    }

    private static XSLFTextShape getPlaceholder(XSLFSlide slide, Placeholder placeholder) {
        for (XSLFShape shape : slide.getShapes()) {
            if (shape instanceof XSLFTextShape textShape && textShape.getTextType() == placeholder) {
                return textShape;
            }
        }

        throw new IllegalStateException("The slide layout has no " + placeholder + " placeholder");
    }

    private static List<Slide> getSlides(Presentation presentation) {
        List<Slide> slides = presentation.slides();

        if (slides == null) {
            throw new InvalidArtifactException("slides is required");
        }

        if (slides.size() > MAX_SLIDES) {
            throw new InvalidArtifactException("A presentation can have at most " + MAX_SLIDES + " slides");
        }

        for (int index = 0; index < slides.size(); index++) {
            Slide slide = slides.get(index);

            if (slide == null) {
                continue;
            }

            if (slide.bullets() == null) {
                throw new InvalidArtifactException(
                    "Slide " + (index + 1) + " has no bullets, use an empty list for a title alone");
            }

            List<String> bullets = getBullets(slide);

            if (bullets.size() > MAX_BULLETS) {
                throw new InvalidArtifactException("A slide can have at most " + MAX_BULLETS + " bullets");
            }
        }

        if (slides.stream()
            .allMatch(PptxRenderer::isEmpty)) {

            throw new InvalidArtifactException("slides must contain at least one title or bullet");
        }

        return slides;
    }

    private static boolean isEmpty(@Nullable Slide slide) {
        if (slide == null) {
            return true;
        }

        List<String> bullets = getBullets(slide);
        String title = XmlTextUtils.toLine(slide.title());

        return bullets.isEmpty() && title.isEmpty();
    }

    private static void removePlaceholder(XSLFSlide slide, Placeholder placeholder) {
        slide.removeShape(getPlaceholder(slide, placeholder));
    }

    private static void setTitle(XSLFSlide slide, Placeholder placeholder, String title) {
        if (title.isEmpty()) {
            removePlaceholder(slide, placeholder);

            return;
        }

        XSLFTextShape titleShape = getPlaceholder(slide, placeholder);

        titleShape.setText(title);
    }
}
