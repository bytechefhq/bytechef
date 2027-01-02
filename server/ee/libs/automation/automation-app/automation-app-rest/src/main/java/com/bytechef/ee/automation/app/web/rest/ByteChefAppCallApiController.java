/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewSelectionDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceStateDTO;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.AppTableExecutionFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowExecutionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizer;
import com.bytechef.ee.automation.app.table.AppTableCallResults;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.app.web.rest.ByteChefAppCallApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/internal/bytechef-app-instances")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ByteChefAppCallApiController extends AbstractByteChefAppApiController {

    private static final String CROSS_ORIGIN_RESOURCE_POLICY = "Cross-Origin-Resource-Policy";
    private static final String X_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";

    private final AppFacade appFacade;
    private final AppWorkflowExecutionFacade appWorkflowExecutionFacade;
    private final ByteChefAppCallAuthorizer byteChefAppCallAuthorizer;
    private final ByteChefAppCallRequestReader byteChefAppCallRequestReader;
    private final ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade;
    private final ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade;
    private final ByteChefAppPublishFacade byteChefAppPublishFacade;
    private final ByteChefAppSourceFacade byteChefAppSourceFacade;
    private final AppTableExecutionFacade appTableExecutionFacade;

    @SuppressFBWarnings("EI")
    public ByteChefAppCallApiController(
        AppFacade appFacade, ApplicationProperties applicationProperties,
        AppWorkflowExecutionFacade appWorkflowExecutionFacade, ByteChefAppCallAuthorizer byteChefAppCallAuthorizer,
        ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade,
        ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade,
        ByteChefAppPublishFacade byteChefAppPublishFacade, ByteChefAppSourceFacade byteChefAppSourceFacade,
        AppTableExecutionFacade appTableExecutionFacade, ObjectMapper objectMapper) {

        this.appFacade = appFacade;
        this.appWorkflowExecutionFacade = appWorkflowExecutionFacade;
        this.byteChefAppCallAuthorizer = byteChefAppCallAuthorizer;
        this.byteChefAppCallRequestReader = new ByteChefAppCallRequestReader(applicationProperties, objectMapper);
        this.byteChefAppPreviewReportFacade = byteChefAppPreviewReportFacade;
        this.byteChefAppPreviewSelectionFacade = byteChefAppPreviewSelectionFacade;
        this.byteChefAppPublishFacade = byteChefAppPublishFacade;
        this.byteChefAppSourceFacade = byteChefAppSourceFacade;
        this.appTableExecutionFacade = appTableExecutionFacade;
    }

    @PostMapping(path = "/{id}/calls", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> call(@PathVariable long id, InputStream inputStream) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorize(id);

        ByteChefAppCallRequest byteChefAppCallRequest = byteChefAppCallRequestReader.read(inputStream);

        Object result = runAs(appPrincipal, () -> call(byteChefAppCallRequest));

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(AppTableCallResults.toJsonValue(result));
    }

    @DeleteMapping("/{id}/preview-selection")
    public ResponseEntity<Void> clearSelection(@PathVariable long id) {
        byteChefAppPreviewSelectionFacade.clearSelection(id);

        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    @GetMapping("/{id}/preview-selection")
    public ResponseEntity<ByteChefAppPreviewSelectionDTO> getSelection(@PathVariable long id) {
        return byteChefAppPreviewSelectionFacade.fetchSelection(id)
            .map(
                byteChefAppPreviewSelectionDTO -> ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(byteChefAppPreviewSelectionDTO))
            .orElseGet(
                () -> ResponseEntity.noContent()
                    .cacheControl(CacheControl.noStore())
                    .build());
    }

    @GetMapping("/{id}/icon")
    public ResponseEntity<byte[]> getIcon(@PathVariable long id) {
        return appFacade.getAppInstanceIcon(id)
            .map(appIcon -> ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(appIcon.contentType()))
                .header(CROSS_ORIGIN_RESOURCE_POLICY, "same-origin")
                .header(X_CONTENT_TYPE_OPTIONS, "nosniff")
                .body(appIcon.content()))
            .orElseGet(() -> ResponseEntity.notFound()
                .cacheControl(CacheControl.noStore())
                .build());
    }

    @GetMapping("/{id}/published-source")
    public ResponseEntity<ByteChefAppSourceDTO> getPublishedSource(@PathVariable long id) {
        return toSourceResponse(byteChefAppPublishFacade.getPublishedSource(id));
    }

    @GetMapping("/{id}/source")
    public ResponseEntity<ByteChefAppSourceDTO> getSource(@PathVariable long id) {
        return toSourceResponse(byteChefAppSourceFacade.getRunnableDraft(id));
    }

    @GetMapping("/{id}/source-state")
    public ResponseEntity<ByteChefAppSourceStateDTO> getSourceState(@PathVariable long id) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(byteChefAppSourceFacade.getSourceState(id));
    }

    @PostMapping(path = "/{id}/preview-reports", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> report(@PathVariable long id, InputStream inputStream) {
        ByteChefAppPreviewReportDTO byteChefAppPreviewReportDTO = byteChefAppCallRequestReader.readPreviewReport(
            inputStream);

        byteChefAppPreviewReportFacade.report(id, byteChefAppPreviewReportDTO);

        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    @PostMapping(path = "/{id}/preview-selection", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ByteChefAppPreviewSelectionDTO> select(@PathVariable long id, InputStream inputStream) {
        ByteChefAppPreviewSelectionDTO byteChefAppPreviewSelectionDTO =
            byteChefAppCallRequestReader.readPreviewSelection(inputStream);

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(byteChefAppPreviewSelectionFacade.select(id, byteChefAppPreviewSelectionDTO));
    }

    private Object call(ByteChefAppCallRequest byteChefAppCallRequest) {
        return switch (byteChefAppCallRequest) {
            case ByteChefAppCallRequest.DeleteRow(String key, long rowId) -> {
                appTableExecutionFacade.delete(key, null, rowId);

                yield Map.of();
            }
            case ByteChefAppCallRequest.GetRun(String runId) ->
                toRun(appWorkflowExecutionFacade.getWorkflowRun(runId));
            case ByteChefAppCallRequest.InsertRow(String key, Map<String, Object> values) ->
                appTableExecutionFacade.insert(key, null, values);
            case ByteChefAppCallRequest.ListOptions(String key, String column, String search, int limit, int offset) ->
                AppTableCallResults.toJson(appTableExecutionFacade.options(key, null, column, search, limit, offset));
            case ByteChefAppCallRequest.ListRows listRows ->
                AppTableCallResults.toJson(appTableExecutionFacade.list(listRows.key(), null, listRows.query()));
            case ByteChefAppCallRequest.RunWorkflow(String key, Map<String, Object> input) ->
                toRun(appWorkflowExecutionFacade.executeWorkflow(key, input, null));
            case ByteChefAppCallRequest.SummarizeRows summarizeRows ->
                AppTableCallResults
                    .toJson(appTableExecutionFacade.summarize(summarizeRows.key(), null, summarizeRows.query()));
            case ByteChefAppCallRequest.UpdateRow(String key, long rowId, Map<String, Object> values) ->
                appTableExecutionFacade.update(key, null, rowId, values);
        };
    }

    private static ResponseEntity<ByteChefAppSourceDTO> toSourceResponse(
        ByteChefAppSourceDTO byteChefAppSourceDTO) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(byteChefAppSourceDTO);
    }

    private static Map<String, @Nullable Object> toRun(AppWorkflowRunDTO appWorkflowRunDTO) {
        Map<String, @Nullable Object> run = new LinkedHashMap<>();

        run.put("runId", appWorkflowRunDTO.runId());
        run.put("workflowKey", appWorkflowRunDTO.workflowKey());
        run.put("status", appWorkflowRunDTO.status());
        run.put("result", appWorkflowRunDTO.result());
        run.put("errorMessage", appWorkflowRunDTO.errorMessage());

        return run;
    }
}
