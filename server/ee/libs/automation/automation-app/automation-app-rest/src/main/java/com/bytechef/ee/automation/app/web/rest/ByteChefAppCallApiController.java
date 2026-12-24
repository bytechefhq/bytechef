/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.exception.AppErrorStatuses;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.exception.ByteChefAppCallLimitExceededException;
import com.bytechef.ee.automation.app.facade.AppTableExecutionFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowExecutionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizer;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.Group;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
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
public class ByteChefAppCallApiController {

    private static final String FAILED_MESSAGE = "The call failed";
    private static final List<SimpleGrantedAuthority> GRANTED_AUTHORITIES = List.of(
        new SimpleGrantedAuthority("ROLE_APP"));

    private static final Logger log = LoggerFactory.getLogger(ByteChefAppCallApiController.class);

    private final AppWorkflowExecutionFacade appWorkflowExecutionFacade;
    private final ByteChefAppCallAuthorizer byteChefAppCallAuthorizer;
    private final ByteChefAppCallRequestReader byteChefAppCallRequestReader;
    private final ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade;
    private final ByteChefAppPublishFacade byteChefAppPublishFacade;
    private final ByteChefAppSourceFacade byteChefAppSourceFacade;
    private final AppTableExecutionFacade appTableExecutionFacade;

    @SuppressFBWarnings("EI")
    public ByteChefAppCallApiController(
        ApplicationProperties applicationProperties, AppWorkflowExecutionFacade appWorkflowExecutionFacade,
        ByteChefAppCallAuthorizer byteChefAppCallAuthorizer,
        ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade,
        ByteChefAppPublishFacade byteChefAppPublishFacade, ByteChefAppSourceFacade byteChefAppSourceFacade,
        AppTableExecutionFacade appTableExecutionFacade, ObjectMapper objectMapper) {

        this.appWorkflowExecutionFacade = appWorkflowExecutionFacade;
        this.byteChefAppCallAuthorizer = byteChefAppCallAuthorizer;
        this.byteChefAppCallRequestReader = new ByteChefAppCallRequestReader(applicationProperties, objectMapper);
        this.byteChefAppPreviewReportFacade = byteChefAppPreviewReportFacade;
        this.byteChefAppPublishFacade = byteChefAppPublishFacade;
        this.byteChefAppSourceFacade = byteChefAppSourceFacade;
        this.appTableExecutionFacade = appTableExecutionFacade;
    }

    @PostMapping(path = "/{id}/calls", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> call(@PathVariable long id, InputStream inputStream) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorize(id);

        ByteChefAppCallRequest byteChefAppCallRequest = byteChefAppCallRequestReader.read(inputStream);

        Object result = SecurityUtils.runAs(
            UsernamePasswordAuthenticationToken.authenticated(appPrincipal, null, GRANTED_AUTHORITIES),
            () -> call(byteChefAppCallRequest));

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(ByteChefAppCallResults.toJsonValue(result));
    }

    @GetMapping("/{id}/published-source")
    public ResponseEntity<ByteChefAppSourceDTO> getPublishedSource(@PathVariable long id) {
        return toSourceResponse(byteChefAppPublishFacade.getPublishedSource(id));
    }

    @GetMapping("/{id}/source")
    public ResponseEntity<ByteChefAppSourceDTO> getSource(@PathVariable long id) {
        return toSourceResponse(byteChefAppSourceFacade.getRunnableDraft(id));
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

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleAccessDeniedException(AccessDeniedException exception) {
        return toAccessDeniedResponse();
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail>
        handleByteChefAppCallLimitExceededException(ByteChefAppCallLimitExceededException exception) {

        HttpHeaders httpHeaders = new HttpHeaders();

        httpHeaders.set(HttpHeaders.RETRY_AFTER, String.valueOf(exception.getRetryAfterSeconds()));

        return toAppErrorResponse(exception, httpHeaders);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleConfigurationException(ConfigurationException exception) {
        if (!App.class.equals(exception.getEntityClass())) {
            return handleException(exception);
        }

        return toAppErrorResponse(exception, new HttpHeaders());
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleException(Exception exception) {
        log.error("A call of an app run by ByteChef failed", exception);

        return toResponse(
            ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, FAILED_MESSAGE), new HttpHeaders());
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleMethodArgumentTypeMismatchException(
        MethodArgumentTypeMismatchException exception) {

        return toAccessDeniedResponse();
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
                toOptions(appTableExecutionFacade.options(key, null, column, search, limit, offset));
            case ByteChefAppCallRequest.ListRows listRows ->
                toPage(appTableExecutionFacade.list(listRows.key(), null, listRows.query()));
            case ByteChefAppCallRequest.RunWorkflow(String key, Map<String, Object> input) ->
                toRun(appWorkflowExecutionFacade.executeWorkflow(key, input, null));
            case ByteChefAppCallRequest.SummarizeRows summarizeRows ->
                toSummary(appTableExecutionFacade.summarize(summarizeRows.key(), null, summarizeRows.query()));
            case ByteChefAppCallRequest.UpdateRow(String key, long rowId, Map<String, Object> values) ->
                appTableExecutionFacade.update(key, null, rowId, values);
        };
    }

    private static ResponseEntity<ProblemDetail> toAccessDeniedResponse() {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access denied");

        problemDetail.setProperty("errorCode", "ACCESS_DENIED");

        return toResponse(problemDetail, new HttpHeaders());
    }

    private static ResponseEntity<ProblemDetail> toAppErrorResponse(
        ConfigurationException exception, HttpHeaders httpHeaders) {

        int errorKey = exception.getErrorKey();

        HttpStatus httpStatus = errorKey == AppErrorType.APP_DISABLED.getErrorKey()
            ? HttpStatus.CONFLICT : AppErrorStatuses.toHttpStatus(errorKey);
        String detail = exception.getMessage();

        if (httpStatus == HttpStatus.INTERNAL_SERVER_ERROR) {
            log.error("A call of an app run by ByteChef failed", exception);

            detail = FAILED_MESSAGE;
        }

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(httpStatus, detail);

        problemDetail.setProperty("errorCode", AppErrorType.nameOf(errorKey));
        problemDetail.setProperty("errorKey", errorKey);

        return toResponse(problemDetail, httpHeaders);
    }

    private static Map<String, Object> toOptions(AppTableOptionsDTO appTableOptionsDTO) {
        Map<String, Object> options = new LinkedHashMap<>();

        options.put("options", appTableOptionsDTO.options());
        options.put("isTruncated", appTableOptionsDTO.truncated());

        return options;
    }

    private static Map<String, Object> toPage(AppTablePageDTO appTablePageDTO) {
        Map<String, Object> page = new LinkedHashMap<>();

        page.put("rows", appTablePageDTO.rows());
        page.put("total", appTablePageDTO.total());

        return page;
    }

    private static ResponseEntity<ProblemDetail> toResponse(ProblemDetail problemDetail, HttpHeaders httpHeaders) {
        return ResponseEntity.status(problemDetail.getStatus())
            .headers(httpHeaders)
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problemDetail);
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

    private static Map<String, Object> toSummary(AppTableSummaryDTO appTableSummaryDTO) {
        List<Map<String, Object>> groups = new ArrayList<>();

        for (Group group : appTableSummaryDTO.groups()) {
            Map<String, Object> groupValues = new LinkedHashMap<>();

            groupValues.put("keys", group.keys());
            groupValues.put("values", group.values());

            groups.add(groupValues);
        }

        Map<String, Object> summary = new LinkedHashMap<>();

        summary.put("groups", groups);
        summary.put("isTruncated", appTableSummaryDTO.truncated());
        summary.put("timeZone", appTableSummaryDTO.timeZone());

        return summary;
    }
}
