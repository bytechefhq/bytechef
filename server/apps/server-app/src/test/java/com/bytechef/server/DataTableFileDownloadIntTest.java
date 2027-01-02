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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.configuration.facade.WorkspaceUserFacade;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class DataTableFileDownloadIntTest extends AbstractAppSignInIntTest {

    private static final long APP_INSTANCE_ID = 9;
    private static final byte[] CONTENT = {
        (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, (byte) 0xff
    };
    private static final long ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableRowFacade dataTableRowFacade;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private WorkspaceService workspaceService;

    @Autowired
    private WorkspaceUserFacade workspaceUserFacade;

    private long dataTableId;
    private long rowId;

    @BeforeEach
    void beforeEach() {
        dataTableId = dataTableService.createTable(
            Workspace.DEFAULT_WORKSPACE_ID, "products_" + System.nanoTime(), null,
            List.of(new ColumnSpec("photo", ColumnType.FILE)), ENVIRONMENT_ID);

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                dataTableId, ENVIRONMENT_ID, "photo", "cat.png", "image/png", true, 7, APP_INSTANCE_ID),
            CONTENT);

        DataTableRow dataTableRow = dataTableRowFacade.insertRow(
            dataTableId,
            Map.of("photo", new DataTableFileUpload(dataTableStoredUpload.uploadId(), 7, APP_INSTANCE_ID)),
            ENVIRONMENT_ID);

        rowId = dataTableRow.id();
    }

    @AfterEach
    void deleteRow() {
        dataTableRowService.deleteRow(dataTableId, rowId, ENVIRONMENT_ID);
    }

    @Test
    void testMemberOfTheWorkspaceGetsTheFile() throws Exception {
        User ana = createUser("ana", AuthorityConstants.USER, WorkspaceRole.VIEWER);

        HttpResponse<byte[]> response = getFile(ana);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(CONTENT);

        HttpHeaders httpHeaders = response.headers();

        assertThat(httpHeaders.allValues("Content-Type")).containsExactly("image/png");
        assertThat(httpHeaders.allValues("Content-Disposition"))
            .singleElement()
            .asString()
            .startsWith("attachment;")
            .contains("cat.png");
        assertThat(httpHeaders.allValues("Cache-Control")).containsExactly("no-store");
        assertThat(httpHeaders.allValues("Content-Security-Policy")).containsExactly("default-src 'none'; sandbox");
        assertThat(httpHeaders.allValues("Cross-Origin-Resource-Policy")).containsExactly("same-origin");
        assertThat(httpHeaders.allValues("X-Content-Type-Options")).containsExactly("nosniff");
    }

    @Test
    void testMemberOfAnotherWorkspaceIsRefused() throws Exception {
        User ivo = createUser("ivo", AuthorityConstants.USER, null);

        addToNewWorkspace(ivo);

        HttpResponse<byte[]> response = getFile(ivo);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.headers()
            .firstValue("Content-Disposition")).isEmpty();
        assertThat(new String(response.body(), StandardCharsets.ISO_8859_1))
            .doesNotContain(new String(CONTENT, StandardCharsets.ISO_8859_1), "cat.png");
    }

    private void addToNewWorkspace(User user) {
        User owner = createUser("owner", AuthorityConstants.ADMIN, null);

        authenticateAsTenantAdmin(owner.getLogin());

        try {
            Workspace workspace = workspaceService.create(new Workspace("Other " + UUID.randomUUID()));

            workspaceUserFacade.addWorkspaceUser(
                Objects.requireNonNull(user.getId()), Objects.requireNonNull(workspace.getId()), WorkspaceRole.EDITOR,
                null);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private HttpResponse<byte[]> getFile(User user) throws Exception {
        try (HttpClient httpClient = createHttpClient()) {
            HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(
                    URI.create(
                        "%s/api/automation/internal/data-tables/%d/rows/%d/files/photo/content?environmentId=%d"
                            .formatted(baseUrl(), dataTableId, rowId, ENVIRONMENT_ID)))
                .header("Cookie", login(httpClient, user))
                .GET()
                .build();

            return httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
