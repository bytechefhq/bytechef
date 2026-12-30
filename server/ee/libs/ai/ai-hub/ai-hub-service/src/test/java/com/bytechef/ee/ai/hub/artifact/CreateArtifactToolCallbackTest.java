/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileQuotaExceededException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CreateArtifactToolCallbackTest {

    private static final String CHART_INPUT =
        """
            {"filename": "sales", "type": "bar", "xKey": "month", "yKeys": ["revenue"], \
            "data": [{"month": "Jan", "revenue": 10}], "workspaceId": 99, "environmentId": 2, "userId": 98}""";
    private static final String PRESENTATION_INPUT =
        """
            {"filename": "pitch.pptx", "title": "Pitch", "slides": [{"title": "Problem", "bullets": ["Slow"]}]}""";
    private static final String WORD_DOCUMENT_INPUT =
        """
            {"filename": "report", "title": "Report", "sections": [{"heading": "Summary", "paragraphs": ["Text"]}]}""";

    private final AssetFileFacade assetFileFacade = mock(AssetFileFacade.class);
    private final ToolArtifactRecorder toolArtifactRecorder = mock(ToolArtifactRecorder.class);
    private final ToolCallback createChartToolCallback = new CreateChartToolCallback(
        assetFileFacade, toolArtifactRecorder);
    private final ToolCallback createPresentationToolCallback = new CreatePresentationToolCallback(
        assetFileFacade, toolArtifactRecorder);
    private final ToolCallback createWordDocumentToolCallback = new CreateWordDocumentToolCallback(
        assetFileFacade, toolArtifactRecorder);

    @BeforeEach
    void beforeEach() {
        when(assetFileFacade.createBinaryFromAi(any(), anyInt(), anyString(), anyString(), any()))
            .thenAnswer(invocation -> {
                AssetFile assetFile = new AssetFile();
                byte[] content = invocation.getArgument(4);

                assetFile.setId(5L);
                assetFile.setName(invocation.getArgument(2));
                assetFile.setSizeBytes(content.length);

                return assetFile;
            });
    }

    @Test
    void testCreateWordDocument() throws IOException {
        String result = createWordDocumentToolCallback.call(WORD_DOCUMENT_INPUT, toolContext());

        byte[] content = verifyStored("report.docx", CreateWordDocumentToolCallback.MIME_TYPE, "BINARY_FILE");

        assertThat(JsonUtils.readMap(result, Object.class)).containsEntry("id", 5)
            .containsEntry("name", "report.docx")
            .containsEntry("downloadUrl", "/api/automation/internal/asset-files/5/content")
            .containsEntry("sizeBytes", content.length);

        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content))) {
            assertThat(document.getParagraphs()).hasSize(3);
        }
    }

    @Test
    void testCreatePresentation() throws IOException {
        createPresentationToolCallback.call(PRESENTATION_INPUT, toolContext());

        byte[] content = verifyStored("pitch.pptx", CreatePresentationToolCallback.MIME_TYPE, "BINARY_FILE");

        try (XMLSlideShow slideShow = new XMLSlideShow(new ByteArrayInputStream(content))) {
            assertThat(slideShow.getSlides()).hasSize(2);
        }
    }

    @Test
    void testCreateChartTakesTheWorkspaceFromTheContextOnly() {
        createChartToolCallback.call(CHART_INPUT, toolContext());

        byte[] content = verifyStored("sales.chart.json", "application/json", "FILE");

        assertThat(JsonUtils.readMap(new String(content, StandardCharsets.UTF_8))).containsOnlyKeys(
            "data", "type", "xKey", "yKeys");
    }

    @ParameterizedTest
    @CsvSource({
        "report.v2, report.v2.docx", "REPORT.DOCX, REPORT.docx", "notes.md, notes.md.docx",
        "../../etc/passwd, ....etcpasswd.docx", "' report . ', report.docx"
    })
    void testFileNameAlwaysEndsWithTheExtension(String fileName, String expectedFileName) {
        createWordDocumentToolCallback.call(wordDocumentInput(fileName), toolContext());

        verifyStored(expectedFileName, CreateWordDocumentToolCallback.MIME_TYPE, "BINARY_FILE");
    }

    @Test
    void testLongFileNameKeepsItsExtension() {
        createWordDocumentToolCallback.call(wordDocumentInput("a".repeat(300)), toolContext());

        verifyStored("a".repeat(195) + ".docx", CreateWordDocumentToolCallback.MIME_TYPE, "BINARY_FILE");
    }

    @ParameterizedTest
    @CsvSource({
        "' ', filename is required", ".docx, filename must contain a name before its extension",
        "///, filename must contain a name before its extension"
    })
    void testFileNameWithoutANameIsRejected(String fileName, String message) {
        assertError(createWordDocumentToolCallback.call(wordDocumentInput(fileName), toolContext()), message);

        verifyNoInteractions(assetFileFacade, toolArtifactRecorder);
    }

    @Test
    void testInvalidInputIsReported() {
        assertError(createWordDocumentToolCallback.call("{", toolContext()), "Invalid input: not valid JSON");
        assertError(
            createWordDocumentToolCallback.call("{\"filename\": \"a\"}", toolContext()), "sections is required");
        assertError(
            createPresentationToolCallback.call("{\"filename\": \"a\"}", toolContext()), "slides is required");
        assertError(
            createChartToolCallback.call("{\"filename\": \"a\"}", toolContext()),
            "type must be one of area, bar, line, pie");
        assertError(
            createChartToolCallback.call("{\"filename\": \"a\", \"data\": [\"text\"]}", toolContext()),
            "Invalid input: unexpected value for 'data[0]'");

        verifyNoInteractions(assetFileFacade, toolArtifactRecorder);
    }

    @Test
    void testTooLargeInputIsRejected() {
        assertError(
            createWordDocumentToolCallback.call(wordDocumentInput("\u20AC".repeat(400_000)), toolContext()),
            "The input is too large, the limit is 1048576 bytes");

        verifyNoInteractions(assetFileFacade, toolArtifactRecorder);
    }

    @Test
    void testMissingWorkspaceContextIsReported() {
        String message = "Workspace context unavailable. Open this chat from the AI Hub of a workspace.";

        assertError(createChartToolCallback.call(CHART_INPUT), message);
        assertError(createChartToolCallback.call(CHART_INPUT, new ToolContext(Map.of())), message);

        verifyNoInteractions(assetFileFacade, toolArtifactRecorder);
    }

    @Test
    void testDeniedAccessIsReported() {
        doThrow(new AccessDeniedException("Access Denied"))
            .when(assetFileFacade)
            .createBinaryFromAi(any(), anyInt(), anyString(), anyString(), any());

        assertError(
            createWordDocumentToolCallback.call(WORD_DOCUMENT_INPUT, toolContext()),
            "The user does not have permission to create files in this workspace");

        verifyNoInteractions(toolArtifactRecorder);
    }

    @Test
    void testExceededQuotaIsReported() {
        doThrow(new AssetFileQuotaExceededException("Too large", 30, 25))
            .when(assetFileFacade)
            .createBinaryFromAi(any(), anyInt(), anyString(), anyString(), any());

        assertError(
            createPresentationToolCallback.call(PRESENTATION_INPUT, toolContext()),
            "The file does not fit the storage limit of 25 bytes (needed 30 bytes)");

        verifyNoInteractions(toolArtifactRecorder);
    }

    @Test
    void testUnexpectedFailureHidesItsMessage() {
        doThrow(new IllegalStateException("jdbc:postgresql://host"))
            .when(assetFileFacade)
            .createBinaryFromAi(any(), anyInt(), anyString(), anyString(), any());

        assertError(
            createChartToolCallback.call(CHART_INPUT, toolContext()), "createChart failed (IllegalStateException)");
    }

    @Test
    void testInputSchemasAreValidJson() {
        for (ToolCallback toolCallback : List.of(
            createChartToolCallback, createPresentationToolCallback, createWordDocumentToolCallback)) {

            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            Map<String, Object> inputSchema = JsonUtils.readMap(toolDefinition.inputSchema(), Object.class);

            assertThat(inputSchema).containsEntry("type", "object");
        }
    }

    private static void assertError(String result, String message) {
        assertThat(JsonUtils.readMap(result)).isEqualTo(Map.of("error", message));
    }

    private static ToolContext toolContext() {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(7L)
            .environmentId(1L)
            .userId(3L)
            .conversationId("thread")
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }

    private byte[] verifyStored(String fileName, String mimeType, String artifactType) {
        ArgumentCaptor<byte[]> contentArgumentCaptor = ArgumentCaptor.forClass(byte[].class);

        verify(assetFileFacade).createBinaryFromAi(
            eq(7L), eq(1), eq(fileName), eq(mimeType), contentArgumentCaptor.capture());
        verify(toolArtifactRecorder).record(
            "thread", 3L, artifactType, ToolArtifactAction.CREATED, "5", fileName);

        return contentArgumentCaptor.getValue();
    }

    private static String wordDocumentInput(String fileName) {
        return JsonUtils.write(
            Map.of("filename", fileName, "sections", List.of(Map.of("paragraphs", List.of("Text")))));
    }
}
