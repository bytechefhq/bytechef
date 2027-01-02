/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.dto.AppFileUploadDTO;
import com.bytechef.ee.automation.app.dto.AppTableDTO;
import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableRows;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorStatuses;
import com.bytechef.ee.automation.app.facade.AppTableExecutionFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.security.AppCallRateLimiter;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.table.AppFileNameHeader;
import com.bytechef.ee.automation.app.table.AppFilePurpose;
import com.bytechef.ee.automation.app.table.AppFileReads;
import com.bytechef.ee.automation.app.table.AppFileUploadRequests;
import com.bytechef.ee.automation.app.table.AppTableCallReader;
import com.bytechef.ee.automation.app.table.AppTableCallResults;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiter;
import com.bytechef.platform.data.table.file.util.DataTableFileContentWriter;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.DisconnectedClientHelper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.app.public_.web.rest.AppTableApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.app:/api/app}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppTableApiController extends AbstractAppApiController {

    private static final String FAILED_MESSAGE = "The call failed";
    private static final Set<String> FILE_FIELDS = Set.of("column", "purpose", "rowId");
    private static final String FILES_PATH = "/tables/{tableKey}/files";
    private static final String INVALID_REQUEST_CODE = "INVALID_REQUEST";
    private static final String INVALID_ROWS_MESSAGE = "'rows' must be ALL or OWN";
    private static final Set<String> OPTIONS_FIELDS = Set.of("column", "limit", "offset", "search");
    private static final String OPTIONS_PATH = "/tables/{tableKey}/options";
    private static final String QUERY_PATH = "/tables/{tableKey}/rows/query";
    private static final String REFUSED_MESSAGE = "The request could not be carried out";
    private static final String ROW_PATH = "/tables/{tableKey}/rows/{rowId}";
    private static final String ROWS_PATH = "/tables/{tableKey}/rows";
    private static final String SUMMARY_PATH = "/tables/{tableKey}/summary";
    private static final String TABLES_PATH = "/tables";
    private static final String UPLOADS_PATH = "/tables/{tableKey}/uploads";
    private static final Set<String> VALUES_FIELDS = Set.of("values");

    private static final Logger log = LoggerFactory.getLogger(AppTableApiController.class);

    private final AppCallRateLimiter appCallRateLimiter;
    private final ApplicationProperties applicationProperties;
    private final AppTableCallReader appTableCallReader;
    private final AppTableExecutionFacade appTableExecutionFacade;
    private final DataTableFileContentWriter dataTableFileContentWriter;
    private final DataTableFileReadLimiter dataTableFileReadLimiter;

    @SuppressFBWarnings("EI2")
    public AppTableApiController(
        AppCallRateLimiter appCallRateLimiter, ApplicationProperties applicationProperties,
        AppTableExecutionFacade appTableExecutionFacade, DataTableFileContentWriter dataTableFileContentWriter,
        DataTableFileReadLimiter dataTableFileReadLimiter, ObjectMapper objectMapper) {

        this.appCallRateLimiter = appCallRateLimiter;
        this.applicationProperties = applicationProperties;
        this.appTableCallReader = new AppTableCallReader(objectMapper);
        this.appTableExecutionFacade = appTableExecutionFacade;
        this.dataTableFileContentWriter = dataTableFileContentWriter;
        this.dataTableFileReadLimiter = dataTableFileReadLimiter;
    }

    @DeleteMapping(ROW_PATH)
    public ResponseEntity<Void> deleteRow(
        @PathVariable String tableKey, @PathVariable String rowId, HttpServletRequest httpServletRequest) {

        countCall();

        AppTableRows rows = readRows(httpServletRequest);

        appTableExecutionFacade.delete(tableKey, rows, appTableCallReader.toRowId(rowId));

        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    @PostMapping(FILES_PATH)
    public void getFile(
        @PathVariable String tableKey, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse)
        throws HttpMediaTypeNotSupportedException, IOException {

        checkContentType(httpServletRequest);

        JsonNode bodyJsonNode = readBody(httpServletRequest);

        AppTableCallReader.requireFields(bodyJsonNode, FILE_FIELDS);

        long rowId = appTableCallReader.toRowId(bodyJsonNode.get("rowId"));
        String column = AppTableCallReader.readText(bodyJsonNode, "column");
        AppFilePurpose appFilePurpose = bodyJsonNode.has("purpose")
            ? AppTableCallReader.readEnum(bodyJsonNode, "purpose", AppFilePurpose.class) : null;
        AppTableRows rows = readRows(httpServletRequest);

        AppFileReads.send(
            AppPrincipal.getCurrent(), dataTableFileReadLimiter, dataTableFileContentWriter,
            () -> appTableExecutionFacade.getFile(tableKey, rows, rowId, column, appFilePurpose),
            httpServletResponse);
    }

    @GetMapping(TABLES_PATH)
    public ResponseEntity<Object> getTables() {
        List<AppTableDTO> appTableDTOs = appTableExecutionFacade.getTables();

        List<Table> tables = appTableDTOs.stream()
            .map(Table::new)
            .toList();

        return toDataResponse(HttpStatus.OK, tables);
    }

    @PostMapping(ROWS_PATH)
    public ResponseEntity<Object> insertRow(@PathVariable String tableKey, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException {

        Map<String, Object> values = readValues(readCountedBody(httpServletRequest));
        AppTableRows rows = readRows(httpServletRequest);

        return toResultResponse(HttpStatus.CREATED, appTableExecutionFacade.insert(tableKey, rows, values));
    }

    @PostMapping(OPTIONS_PATH)
    public ResponseEntity<Object> options(@PathVariable String tableKey, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException {

        JsonNode bodyJsonNode = readCountedBody(httpServletRequest);

        AppTableCallReader.requireFields(bodyJsonNode, OPTIONS_FIELDS);

        AppTableCallReader.Options options = appTableCallReader.readOptions(bodyJsonNode);
        AppTableRows rows = readRows(httpServletRequest);

        AppTableOptionsDTO appTableOptionsDTO = appTableExecutionFacade.options(
            tableKey, rows, options.column(), options.search(), options.limit(), options.offset());

        return toResultResponse(HttpStatus.OK, AppTableCallResults.toJson(appTableOptionsDTO));
    }

    @PostMapping(QUERY_PATH)
    public ResponseEntity<Object> queryRows(@PathVariable String tableKey, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException {

        AppTableQueryDTO appTableQueryDTO = appTableCallReader.readQuery(readCountedBody(httpServletRequest));
        AppTableRows rows = readRows(httpServletRequest);

        AppTablePageDTO appTablePageDTO = appTableExecutionFacade.list(tableKey, rows, appTableQueryDTO);

        return toResultResponse(HttpStatus.OK, AppTableCallResults.toJson(appTablePageDTO));
    }

    @PostMapping(SUMMARY_PATH)
    public ResponseEntity<Object> summarize(@PathVariable String tableKey, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException {

        AppTableSummaryQueryDTO appTableSummaryQueryDTO = appTableCallReader.readSummaryQuery(
            readCountedBody(httpServletRequest));
        AppTableRows rows = readRows(httpServletRequest);

        AppTableSummaryDTO appTableSummaryDTO = appTableExecutionFacade.summarize(
            tableKey, rows, appTableSummaryQueryDTO);

        return toResultResponse(HttpStatus.OK, AppTableCallResults.toJson(appTableSummaryDTO));
    }

    @PatchMapping(ROW_PATH)
    public ResponseEntity<Object> updateRow(
        @PathVariable String tableKey, @PathVariable String rowId, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException {

        Map<String, Object> values = readValues(readCountedBody(httpServletRequest));
        AppTableRows rows = readRows(httpServletRequest);

        return toResultResponse(
            HttpStatus.OK,
            appTableExecutionFacade.update(tableKey, rows, appTableCallReader.toRowId(rowId), values));
    }

    @PostMapping(UPLOADS_PATH)
    public ResponseEntity<Object> uploadFile(@PathVariable String tableKey, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException, IOException {

        Map<String, String> parameters = AppFileUploadRequests.readParameters(httpServletRequest, "column");
        AppTableRows rows = readRows(httpServletRequest);
        String name = AppFileNameHeader.read(httpServletRequest.getHeader(AppFileNameHeader.NAME));
        OptionalLong announcedLength = AppFileUploadRequests.getAnnouncedLength(httpServletRequest);

        AppFileUploadDTO appFileUploadDTO = appTableExecutionFacade.uploadFile(
            tableKey, rows, parameters.get("column"), name, announcedLength, httpServletRequest.getInputStream());

        return toDataResponse(HttpStatus.CREATED, appFileUploadDTO);
    }

    @RequestMapping({
        FILES_PATH, OPTIONS_PATH, QUERY_PATH, ROWS_PATH, SUMMARY_PATH, UPLOADS_PATH
    })
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    public ResponseEntity<ErrorBody> handleOtherMethodOfPostPaths() {
        return toMethodNotAllowedResponse("POST");
    }

    @RequestMapping(ROW_PATH)
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    public ResponseEntity<ErrorBody> handleOtherMethodOfRowPath() {
        return toMethodNotAllowedResponse("DELETE,PATCH");
    }

    @RequestMapping(TABLES_PATH)
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    public ResponseEntity<ErrorBody> handleOtherMethodOfTablesPath() {
        return toMethodNotAllowedResponse("GET");
    }

    @RequestMapping("/tables/**")
    @SuppressFBWarnings("SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING")
    public ResponseEntity<ErrorBody> handleUnknownPath() {
        return toResponse(HttpStatus.NOT_FOUND, INVALID_REQUEST_CODE, "The path does not exist");
    }

    @Override
    public ResponseEntity<ErrorBody> handleConfigurationException(ConfigurationException configurationException) {
        return toErrorResponse(configurationException);
    }

    @ExceptionHandler(Exception.class)
    public @Nullable ResponseEntity<ErrorBody> handleException(Exception exception) {
        if (DisconnectedClientHelper.isClientDisconnectedException(exception)) {
            log.debug("The caller of a data table call of an app hung up: {}", exception.getMessage());

            return null;
        }

        log.error("A data table call of an app failed", exception);

        return toResponse(HttpStatus.INTERNAL_SERVER_ERROR, "APP_EXECUTION_FAILED", FAILED_MESSAGE);
    }

    @Override
    public ResponseEntity<ErrorBody> handleExecutionException(AbstractException abstractException) {
        return toErrorResponse(abstractException);
    }

    @Override
    public ResponseEntity<ErrorBody> handleIllegalArgumentException(IllegalArgumentException illegalArgumentException) {
        log.debug("A data table call of an app was refused: {}", illegalArgumentException.getMessage());

        return toResponse(HttpStatus.BAD_REQUEST, INVALID_REQUEST_CODE, REFUSED_MESSAGE);
    }

    @ExceptionHandler
    void handleIOException(IOException exception) throws IOException {
        Class<?> exceptionClass = exception.getClass();

        log.debug("A file of an app was not received or sent completely: {}", exceptionClass.getName());

        throw exception;
    }

    private static void checkContentType(HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException {

        MediaType contentType = fetchContentType(httpServletRequest);

        if (contentType == null || !contentType.equalsTypeAndSubtype(MediaType.APPLICATION_JSON)) {
            throw new HttpMediaTypeNotSupportedException(contentType, List.of(MediaType.APPLICATION_JSON));
        }
    }

    private void countCall() {
        appCallRateLimiter.countCall(AppPrincipal.getCurrent());
    }

    private static @Nullable MediaType fetchContentType(HttpServletRequest httpServletRequest) {
        String contentType = httpServletRequest.getContentType();

        if (contentType == null || contentType.isBlank()) {
            return null;
        }

        try {
            return MediaType.parseMediaType(contentType);
        } catch (InvalidMediaTypeException invalidMediaTypeException) {
            return null;
        }
    }

    private JsonNode readBody(HttpServletRequest httpServletRequest) {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        try {
            return appTableCallReader.readBody(
                httpServletRequest.getInputStream(), bytechefHosting.getMaxRequestBytes());
        } catch (IOException ioException) {
            throw AppTableCallReader.invalid("The body could not be read");
        }
    }

    private JsonNode readCountedBody(HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException {

        checkContentType(httpServletRequest);
        countCall();

        return readBody(httpServletRequest);
    }

    private static AppTableRows readRows(HttpServletRequest httpServletRequest) {
        String[] values;

        try {
            values = httpServletRequest.getParameterValues("rows");
        } catch (IllegalStateException illegalStateException) {
            throw AppTableCallReader.invalid(INVALID_ROWS_MESSAGE);
        }

        if (values != null && values.length == 1) {
            for (AppTableRows rows : AppTableRows.values()) {
                String name = rows.name();

                if (name.equals(values[0])) {
                    return rows;
                }
            }
        }

        throw AppTableCallReader.invalid(INVALID_ROWS_MESSAGE);
    }

    private Map<String, Object> readValues(JsonNode bodyJsonNode) {
        AppTableCallReader.requireFields(bodyJsonNode, VALUES_FIELDS);

        return appTableCallReader.readValues(bodyJsonNode);
    }

    private static ResponseEntity<Object> toDataResponse(HttpStatus httpStatus, Object body) {
        return ResponseEntity.status(httpStatus)
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(body);
    }

    private ResponseEntity<ErrorBody> toErrorResponse(AbstractException abstractException) {
        if (!App.class.equals(abstractException.getEntityClass()) ||
            AppErrorStatuses.toHttpStatus(abstractException.getErrorKey()) == HttpStatus.INTERNAL_SERVER_ERROR) {

            return handleException(abstractException);
        }

        return translate(abstractException);
    }

    private static ResponseEntity<ErrorBody> toMethodNotAllowedResponse(String allowedMethods) {
        ResponseEntity<ErrorBody> response = toResponse(
            HttpStatus.METHOD_NOT_ALLOWED, INVALID_REQUEST_CODE, "The method is not supported");

        return ResponseEntity.status(response.getStatusCode())
            .headers(response.getHeaders())
            .header(HttpHeaders.ALLOW, allowedMethods)
            .body(response.getBody());
    }

    private static ResponseEntity<Object> toResultResponse(HttpStatus httpStatus, Object result) {
        return toDataResponse(httpStatus, AppTableCallResults.toJsonValue(result));
    }

    private record Table(
        String tableKey, AppTableRows rows, boolean available, Map<String, ColumnType> columns,
        List<String> writableColumns, List<AppDataTableOperation> operations, Map<String, AppTableDTO.Link> links,
        boolean needsUser) {

        Table(AppTableDTO appTableDTO) {
            this(
                appTableDTO.key(), appTableDTO.rows(), appTableDTO.available(), appTableDTO.columns(),
                appTableDTO.writableColumns(), appTableDTO.operations(), appTableDTO.links(),
                appTableDTO.needsUser());
        }
    }
}
