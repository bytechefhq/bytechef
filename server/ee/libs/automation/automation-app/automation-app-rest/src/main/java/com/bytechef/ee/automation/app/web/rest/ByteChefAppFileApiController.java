/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.dto.AppChatFileContentDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileDTO;
import com.bytechef.ee.automation.app.dto.AppFileUploadDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppChatFileFacade;
import com.bytechef.ee.automation.app.facade.AppTableExecutionFacade;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizer;
import com.bytechef.ee.automation.app.table.AppFileNameHeader;
import com.bytechef.ee.automation.app.table.AppFileReads;
import com.bytechef.ee.automation.app.table.AppFileUploadRequests;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiter;
import com.bytechef.platform.data.table.file.util.DataTableFileContentWriter;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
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
@RestController("com.bytechef.ee.automation.app.web.rest.ByteChefAppFileApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/internal/bytechef-app-instances")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ByteChefAppFileApiController extends AbstractByteChefAppApiController {

    private static final Logger log = LoggerFactory.getLogger(ByteChefAppFileApiController.class);

    private final AppChatFileFacade appChatFileFacade;
    private final AppTableExecutionFacade appTableExecutionFacade;
    private final ByteChefAppCallAuthorizer byteChefAppCallAuthorizer;
    private final ByteChefAppCallRequestReader byteChefAppCallRequestReader;
    private final DataTableFileContentWriter dataTableFileContentWriter;
    private final DataTableFileReadLimiter dataTableFileReadLimiter;

    @SuppressFBWarnings("EI")
    public ByteChefAppFileApiController(
        AppChatFileFacade appChatFileFacade, ApplicationProperties applicationProperties,
        AppTableExecutionFacade appTableExecutionFacade,
        ByteChefAppCallAuthorizer byteChefAppCallAuthorizer, DataTableFileContentWriter dataTableFileContentWriter,
        DataTableFileReadLimiter dataTableFileReadLimiter, ObjectMapper objectMapper) {

        this.appChatFileFacade = appChatFileFacade;
        this.appTableExecutionFacade = appTableExecutionFacade;
        this.byteChefAppCallAuthorizer = byteChefAppCallAuthorizer;
        this.byteChefAppCallRequestReader = new ByteChefAppCallRequestReader(applicationProperties, objectMapper);
        this.dataTableFileContentWriter = dataTableFileContentWriter;
        this.dataTableFileReadLimiter = dataTableFileReadLimiter;
    }

    @DeleteMapping("/{id}/chat-files/{fileId}")
    public ResponseEntity<Void> deleteChatFile(@PathVariable long id, @PathVariable String fileId) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        runAs(appPrincipal, () -> {
            appChatFileFacade.deleteFile(fileId);

            return true;
        });

        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    @GetMapping("/{id}/chat-files/{fileId}")
    public ResponseEntity<byte[]> getChatFile(@PathVariable long id, @PathVariable String fileId) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorize(id);

        AppChatFileContentDTO appChatFileContentDTO = runAs(appPrincipal, () -> appChatFileFacade.getFile(fileId));

        AppConversationFileType type = appChatFileContentDTO.type();
        ContentDisposition contentDisposition = ContentDisposition.attachment()
            .filename(appChatFileContentDTO.name(), StandardCharsets.UTF_8)
            .build();

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType(type.getMimeType()))
            .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
            .header("Content-Security-Policy", "sandbox")
            .header("X-Content-Type-Options", "nosniff")
            .body(appChatFileContentDTO.content());
    }

    @PostMapping(path = "/{id}/files", consumes = MediaType.APPLICATION_JSON_VALUE)
    public void getFile(@PathVariable long id, InputStream inputStream, HttpServletResponse httpServletResponse)
        throws IOException {

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        ByteChefAppFileRequest byteChefAppFileRequest = byteChefAppCallRequestReader.readFileRequest(inputStream);

        AppFileReads.send(
            appPrincipal, dataTableFileReadLimiter, dataTableFileContentWriter,
            () -> runAs(appPrincipal, () -> getFile(byteChefAppFileRequest)), httpServletResponse);
    }

    @PostMapping("/{id}/agents/{agentKey}/chat-files")
    public ResponseEntity<AppChatFileDTO> uploadChatFile(
        @PathVariable long id, @PathVariable String agentKey, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException, IOException {

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        AppFileUploadRequests.readParameters(httpServletRequest);

        String name = AppFileNameHeader.read(httpServletRequest.getHeader(AppFileNameHeader.NAME));
        OptionalLong announcedLength = AppFileUploadRequests.getAnnouncedLength(httpServletRequest);
        InputStream inputStream = httpServletRequest.getInputStream();

        AppChatFileDTO appChatFileDTO = runAs(
            appPrincipal, () -> appChatFileFacade.uploadFile(agentKey, name, announcedLength, inputStream));

        return ResponseEntity.status(HttpStatus.CREATED)
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(appChatFileDTO);
    }

    @PostMapping("/{id}/uploads")
    public ResponseEntity<AppFileUploadDTO> uploadFile(@PathVariable long id, HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException, IOException {

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        Map<String, String> parameters = AppFileUploadRequests.readParameters(httpServletRequest, "key", "column");
        String name = AppFileNameHeader.read(httpServletRequest.getHeader(AppFileNameHeader.NAME));
        OptionalLong announcedLength = AppFileUploadRequests.getAnnouncedLength(httpServletRequest);
        InputStream inputStream = httpServletRequest.getInputStream();

        AppFileUploadDTO appFileUploadDTO = runAs(
            appPrincipal,
            () -> appTableExecutionFacade.uploadFile(
                parameters.get("key"), null, parameters.get("column"), name, announcedLength, inputStream));

        return ResponseEntity.status(HttpStatus.CREATED)
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(appFileUploadDTO);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleHttpMediaTypeNotSupportedException(
        HttpMediaTypeNotSupportedException exception) {

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE, "The content type of the body is not supported");

        problemDetail.setProperty("errorCode", AppErrorType.nameOf(AppErrorType.APP_CALL_INVALID.getErrorKey()));
        problemDetail.setProperty("errorKey", AppErrorType.APP_CALL_INVALID.getErrorKey());

        return toResponse(problemDetail, new HttpHeaders());
    }

    @ExceptionHandler
    void handleIOException(IOException exception) throws IOException {
        Class<?> exceptionClass = exception.getClass();

        log.debug("A file of an app run by ByteChef was not sent completely: {}", exceptionClass.getName());

        throw exception;
    }

    private DataTableFileContent getFile(ByteChefAppFileRequest byteChefAppFileRequest) {
        return appTableExecutionFacade.getFile(
            byteChefAppFileRequest.key(), null, byteChefAppFileRequest.rowId(), byteChefAppFileRequest.column(),
            byteChefAppFileRequest.purpose());
    }
}
