/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.data.table.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.domain.DataTableFileReader;
import com.bytechef.platform.data.table.exception.DataTableFileReadLimitExceededException;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiter;
import com.bytechef.platform.data.table.file.util.DataTableFileContentWriter;
import com.bytechef.platform.data.table.file.util.DataTableFileHttpHeaders;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/internal/data-tables")
@ConditionalOnCoordinator
public class DataTableFileApiController {

    private static final Logger log = LoggerFactory.getLogger(DataTableFileApiController.class);

    private final DataTableFileContentWriter dataTableFileContentWriter;
    private final DataTableFileReadLimiter dataTableFileReadLimiter;
    private final WorkspaceDataTableFacade workspaceDataTableFacade;

    @SuppressFBWarnings("EI")
    public DataTableFileApiController(
        DataTableFileContentWriter dataTableFileContentWriter, DataTableFileReadLimiter dataTableFileReadLimiter,
        WorkspaceDataTableFacade workspaceDataTableFacade) {

        this.dataTableFileContentWriter = dataTableFileContentWriter;
        this.dataTableFileReadLimiter = dataTableFileReadLimiter;
        this.workspaceDataTableFacade = workspaceDataTableFacade;
    }

    @GetMapping("/{id}/rows/{rowId}/files/{columnName}/content")
    public void getFile(
        @PathVariable long id, @PathVariable long rowId, @PathVariable String columnName,
        @RequestParam long environmentId, HttpServletResponse httpServletResponse) throws IOException {

        DataTableFileReader dataTableFileReader = new DataTableFileReader(
            TenantContext.getCurrentTenantId(), fetchLogin(), null);

        try {
            dataTableFileReadLimiter.read(
                dataTableFileReader,
                () -> {
                    sendFile(getFileContent(id, rowId, columnName, environmentId), httpServletResponse);

                    return null;
                });
        } catch (DataTableFileReadLimitExceededException exception) {
            throw toErrorResponseException(exception);
        } catch (UncheckedIOException uncheckedIOException) {
            throw uncheckedIOException.getCause();
        }
    }

    @ExceptionHandler(IOException.class)
    public void handleIOException(IOException ioException) throws IOException {
        Class<?> exceptionClass = ioException.getClass();

        log.debug("A file of a data table was not sent completely: {}", exceptionClass.getName());

        throw ioException;
    }

    private static @Nullable String fetchLogin() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        if (authentication == null) {
            return null;
        }

        return SecurityUtils.fetchCurrentUserLogin()
            .orElseGet(authentication::getName);
    }

    private DataTableFileContent getFileContent(long id, long rowId, String columnName, long environmentId) {
        try {
            return workspaceDataTableFacade.getFileContent(id, rowId, columnName, environmentId);
        } catch (DataTableException dataTableException) {
            if (dataTableException.getErrorType() != DataTableErrorType.FILE_NOT_READ) {
                throw dataTableException;
            }

            throw new ErrorResponseException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                toProblemDetail(HttpStatus.INTERNAL_SERVER_ERROR, dataTableException), null);
        }
    }

    private void sendFile(DataTableFileContent dataTableFileContent, HttpServletResponse httpServletResponse) {
        HttpHeaders httpHeaders = DataTableFileHttpHeaders.of(dataTableFileContent);

        httpHeaders.forEach(
            (name, values) -> values.forEach(value -> httpServletResponse.addHeader(name, value)));

        try {
            dataTableFileContentWriter.write(
                dataTableFileContent.content(), httpServletResponse.getOutputStream());
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }

    private static ErrorResponseException toErrorResponseException(
        DataTableFileReadLimitExceededException dataTableFileReadLimitExceededException) {

        ErrorResponseException errorResponseException = new ErrorResponseException(
            HttpStatus.TOO_MANY_REQUESTS,
            toProblemDetail(HttpStatus.TOO_MANY_REQUESTS, dataTableFileReadLimitExceededException), null);

        HttpHeaders httpHeaders = errorResponseException.getHeaders();

        httpHeaders.set(
            HttpHeaders.RETRY_AFTER, String.valueOf(dataTableFileReadLimitExceededException.getRetryAfterSeconds()));

        return errorResponseException;
    }

    private static ProblemDetail toProblemDetail(HttpStatus httpStatus, DataTableException dataTableException) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(httpStatus, dataTableException.getMessage());

        Class<?> entityClass = dataTableException.getEntityClass();

        problemDetail.setTitle("Error");
        problemDetail.setProperty("entityClass", entityClass.getSimpleName());
        problemDetail.setProperty("errorKey", dataTableException.getErrorKey());

        return problemDetail;
    }
}
