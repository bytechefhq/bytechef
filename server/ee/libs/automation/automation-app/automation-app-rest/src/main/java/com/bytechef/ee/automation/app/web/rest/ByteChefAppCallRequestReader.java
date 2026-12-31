/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import static com.bytechef.ee.automation.app.table.AppTableCallReader.invalid;
import static com.bytechef.ee.automation.app.table.AppTableCallReader.readElements;
import static com.bytechef.ee.automation.app.table.AppTableCallReader.readEnum;
import static com.bytechef.ee.automation.app.table.AppTableCallReader.readOptionalText;
import static com.bytechef.ee.automation.app.table.AppTableCallReader.readText;
import static com.bytechef.ee.automation.app.table.AppTableCallReader.requireFields;
import static com.bytechef.ee.automation.app.table.AppTableCallReader.requireObject;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.chat.AppChatRequestDecision;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.Place;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.PreviewError;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewSelectionDTO;
import com.bytechef.ee.automation.app.table.AppChatRequestDecisionReader;
import com.bytechef.ee.automation.app.table.AppFilePurpose;
import com.bytechef.ee.automation.app.table.AppTableCallReader;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppCallRequestReader {

    private static final int MAX_SMALL_BODY_BYTES = 65_536;

    private final ApplicationProperties applicationProperties;
    private final AppTableCallReader appTableCallReader;

    ByteChefAppCallRequestReader(ApplicationProperties applicationProperties, ObjectMapper objectMapper) {
        this.applicationProperties = applicationProperties;
        this.appTableCallReader = new AppTableCallReader(objectMapper);
    }

    ByteChefAppCallRequest read(InputStream inputStream) {
        JsonNode bodyJsonNode = readBody(inputStream);

        String method = readText(bodyJsonNode, "method");

        return switch (method) {
            case "delete" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "rowId"));

                yield new ByteChefAppCallRequest.DeleteRow(readText(bodyJsonNode, "key"),
                    appTableCallReader.toRowId(bodyJsonNode.get("rowId")));
            }
            case "getRun" -> {
                requireFields(bodyJsonNode, Set.of("method", "runId"));

                yield new ByteChefAppCallRequest.GetRun(readText(bodyJsonNode, "runId"));
            }
            case "insert" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "values"));

                yield new ByteChefAppCallRequest.InsertRow(
                    readText(bodyJsonNode, "key"), appTableCallReader.readValues(bodyJsonNode));
            }
            case "list" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "query"));

                yield new ByteChefAppCallRequest.ListRows(
                    readText(bodyJsonNode, "key"), appTableCallReader.readQuery(bodyJsonNode.get("query")));
            }
            case "options" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "column", "search", "limit", "offset"));

                String key = readText(bodyJsonNode, "key");

                AppTableCallReader.Options options = appTableCallReader.readOptions(bodyJsonNode);

                yield new ByteChefAppCallRequest.ListOptions(
                    key, options.column(), options.search(), options.limit(), options.offset());
            }
            case "runWorkflow" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "input"));

                yield new ByteChefAppCallRequest.RunWorkflow(
                    readText(bodyJsonNode, "key"),
                    bodyJsonNode.has("input") ? appTableCallReader.readMap(bodyJsonNode, "input") : Map.of());
            }
            case "summarize" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "query"));

                yield new ByteChefAppCallRequest.SummarizeRows(
                    readText(bodyJsonNode, "key"),
                    appTableCallReader.readSummaryQuery(bodyJsonNode.get("query")));
            }
            case "update" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "rowId", "values"));

                yield new ByteChefAppCallRequest.UpdateRow(
                    readText(bodyJsonNode, "key"), appTableCallReader.toRowId(bodyJsonNode.get("rowId")),
                    appTableCallReader.readValues(bodyJsonNode));
            }
            default -> throw invalid("The method is unknown");
        };
    }

    AppChatRequestDecision readDecision(InputStream inputStream) {
        return AppChatRequestDecisionReader.read(appTableCallReader.readBody(inputStream, MAX_SMALL_BODY_BYTES));
    }

    ByteChefAppFileRequest readFileRequest(InputStream inputStream) {
        JsonNode bodyJsonNode = readBody(inputStream);

        requireFields(bodyJsonNode, Set.of("key", "rowId", "column", "purpose"));

        return new ByteChefAppFileRequest(
            readText(bodyJsonNode, "key"), appTableCallReader.toRowId(bodyJsonNode.get("rowId")),
            readText(bodyJsonNode, "column"), readEnum(bodyJsonNode, "purpose", AppFilePurpose.class));
    }

    ByteChefAppMessageRequest readMessageRequest(InputStream inputStream) {
        JsonNode bodyJsonNode = appTableCallReader.readBody(inputStream, MAX_SMALL_BODY_BYTES);

        requireFields(bodyJsonNode, Set.of("clientMessageId", "text", "fileIds"));

        return new ByteChefAppMessageRequest(
            readText(bodyJsonNode, "clientMessageId"), readText(bodyJsonNode, "text"),
            readTexts(bodyJsonNode, "fileIds"));
    }

    ByteChefAppPreviewReportDTO readPreviewReport(InputStream inputStream) {
        JsonNode bodyJsonNode = appTableCallReader.readBody(inputStream, MAX_SMALL_BODY_BYTES);

        requireFields(bodyJsonNode, Set.of("sha256", "state", "errors"));

        JsonNode errorsJsonNode = bodyJsonNode.get("errors");

        if (errorsJsonNode == null) {
            throw invalid("'errors' must be an array");
        }

        List<PreviewError> errors = new ArrayList<>();

        for (JsonNode errorJsonNode : readElements(errorsJsonNode, "errors")) {
            errors.add(readPreviewError(errorJsonNode));
        }

        return new ByteChefAppPreviewReportDTO(
            readText(bodyJsonNode, "sha256"), readEnum(bodyJsonNode, "state", State.class), errors);
    }

    ByteChefAppPreviewSelectionDTO readPreviewSelection(InputStream inputStream) {
        JsonNode bodyJsonNode = appTableCallReader.readBody(inputStream, MAX_SMALL_BODY_BYTES);

        requireFields(bodyJsonNode, Set.of("sha256", "line", "names", "parents", "column"));

        Integer line = readPosition(bodyJsonNode, "line");

        if (line == null) {
            throw invalid("'line' must be a whole number");
        }

        return new ByteChefAppPreviewSelectionDTO(
            readText(bodyJsonNode, "sha256"), line, readTexts(bodyJsonNode, "names"),
            readTexts(bodyJsonNode, "parents"), readOptionalText(bodyJsonNode, "column"));
    }

    private JsonNode readBody(InputStream inputStream) {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        return appTableCallReader.readBody(inputStream, bytechefHosting.getMaxRequestBytes());
    }

    private static @Nullable Integer readPosition(JsonNode jsonNode, String name) {
        JsonNode valueJsonNode = jsonNode.get(name);

        if (valueJsonNode == null || valueJsonNode.isNull()) {
            return null;
        }

        if (!valueJsonNode.isIntegralNumber()) {
            throw invalid("'%s' must be a whole number".formatted(name));
        }

        return valueJsonNode.canConvertToInt() ? valueJsonNode.intValue() : null;
    }

    private static PreviewError readPreviewError(JsonNode errorJsonNode) {
        requireObject(errorJsonNode, "error");
        requireFields(errorJsonNode, Set.of("place", "code", "line", "column", "detail"));

        return new PreviewError(
            readEnum(errorJsonNode, "place", Place.class), readOptionalText(errorJsonNode, "code"),
            readPosition(errorJsonNode, "line"), readPosition(errorJsonNode, "column"),
            readOptionalText(errorJsonNode, "detail"));
    }

    private static List<String> readTexts(JsonNode bodyJsonNode, String name) {
        List<String> texts = new ArrayList<>();

        for (JsonNode textJsonNode : readElements(bodyJsonNode.get(name), name)) {
            if (!textJsonNode.isString()) {
                throw invalid("'%s' must be an array of texts".formatted(name));
            }

            texts.add(textJsonNode.asString());
        }

        return texts;
    }
}
