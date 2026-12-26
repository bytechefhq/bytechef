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
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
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

    private static final String CONTENT_SECURITY_POLICY = "Content-Security-Policy";
    private static final String CROSS_ORIGIN_RESOURCE_POLICY = "Cross-Origin-Resource-Policy";
    private static final String X_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";

    private final WorkspaceDataTableFacade workspaceDataTableFacade;

    @SuppressFBWarnings("EI")
    public DataTableFileApiController(WorkspaceDataTableFacade workspaceDataTableFacade) {
        this.workspaceDataTableFacade = workspaceDataTableFacade;
    }

    @GetMapping("/{id}/rows/{rowId}/files/{columnName}/content")
    public ResponseEntity<byte[]> getFile(
        @PathVariable long id, @PathVariable long rowId, @PathVariable String columnName,
        @RequestParam long environmentId) {

        DataTableFileContent dataTableFileContent = getFileContent(id, rowId, columnName, environmentId);

        DataTableFileInfo dataTableFileInfo = dataTableFileContent.file();

        ContentDisposition contentDisposition = ContentDisposition.attachment()
            .filename(dataTableFileInfo.name(), StandardCharsets.UTF_8)
            .build();

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(toMediaType(dataTableFileInfo.mimeType()))
            .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
            .header(CONTENT_SECURITY_POLICY, "default-src 'none'; sandbox")
            .header(CROSS_ORIGIN_RESOURCE_POLICY, "same-origin")
            .header(X_CONTENT_TYPE_OPTIONS, "nosniff")
            .body(dataTableFileContent.content());
    }

    private DataTableFileContent getFileContent(long id, long rowId, String columnName, long environmentId) {
        try {
            return workspaceDataTableFacade.getFileContent(id, rowId, columnName, environmentId);
        } catch (DataTableException dataTableException) {
            if (dataTableException.getErrorType() != DataTableErrorType.FILE_NOT_READ) {
                throw dataTableException;
            }

            throw new ErrorResponseException(
                HttpStatus.INTERNAL_SERVER_ERROR, toProblemDetail(dataTableException), null);
        }
    }

    private static MediaType toMediaType(String mimeType) {
        try {
            MediaType mediaType = MediaType.parseMediaType(mimeType);

            if (!mediaType.isConcrete()) {
                return MediaType.APPLICATION_OCTET_STREAM;
            }

            Charset charset = mediaType.getCharset();

            if (charset == null) {
                return new MediaType(mediaType.getType(), mediaType.getSubtype());
            }

            return new MediaType(mediaType.getType(), mediaType.getSubtype(), charset);
        } catch (InvalidMediaTypeException invalidMediaTypeException) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private static ProblemDetail toProblemDetail(DataTableException dataTableException) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR, dataTableException.getMessage());

        Class<?> entityClass = dataTableException.getEntityClass();

        problemDetail.setTitle("Error");
        problemDetail.setProperty("entityClass", entityClass.getSimpleName());
        problemDetail.setProperty("errorKey", dataTableException.getErrorKey());

        return problemDetail;
    }
}
