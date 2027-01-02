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
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.datatable.DataTableComponentHandler;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.DataTableWorkspaceResolver;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
class DataTableGetFileIntTest extends AbstractAppSignInIntTest {

    private static final long APP_INSTANCE_ID = 9;
    private static final byte[] CONTENT = {
        (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, (byte) 0xff
    };
    private static final String DEFINITION = """
        {"label": "Get File", "inputs": [],
         "triggers": [
            {"label": "Record Created", "name": "trigger_1", "type": "dataTable/v1/recordCreated",
             "parameters": {"table": "TABLE_NAME"}}],
         "tasks": [
            {"label": "Get File", "name": "dataTable_1", "type": "dataTable/v1/getFile",
             "parameters": {"table": "TABLE_NAME", "id": "${trigger_1.id}", "column": "photo"}}],
         "outputs": [{"name": "file", "value": "${dataTable_1}"}]}""";
    private static final long ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
    private static final byte[] OTHER_CONTENT = {
        1, 2, 3
    };
    private static final long UPLOADED_BY = 7;

    @Autowired
    @Qualifier("dataTable_v1_ComponentHandler")
    private ComponentHandler componentHandler;

    @Autowired
    private ContextFactory contextFactory;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileStorage dataTableFileStorage;

    @Autowired
    private DataTableRowFacade dataTableRowFacade;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private DataTableWebhookService dataTableWebhookService;

    @Autowired
    private DataTableWorkspaceResolver dataTableWorkspaceResolver;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private WorkspaceService workspaceService;

    private long dataTableId;
    private long projectId;
    private String tableName;
    private String workflowId;

    @BeforeEach
    void beforeEach() {
        tableName = "products_" + System.nanoTime();

        dataTableId = createTable(Workspace.DEFAULT_WORKSPACE_ID, ENVIRONMENT_ID);

        authenticateAsNewAdmin();

        try {
            projectId = createProject(Workspace.DEFAULT_WORKSPACE_ID);
            workflowId = addWorkflow(projectId);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void testCopyHasTheUploadedBytes(CapturedOutput capturedOutput) throws Exception {
        long rowId = insertRow(dataTableId, "cat.png", "image/png", CONTENT);

        StoredFile storedFile = getStoredFile(dataTableId);

        FileEntry fileEntry = getFile(rowId, ENVIRONMENT_ID);

        assertThat(fileEntry.getName()).isEqualTo("cat.png");
        assertThat(fileEntry.getExtension()).isEqualTo("png");
        assertThat(fileEntry.getMimeType()).isEqualTo("image/png");
        assertThat(readFile(fileEntry)).isEqualTo(CONTENT);
        assertThat(fileEntry.getUrl()).isNotBlank();
        assertNoStorageAddress(toText(fileEntry), storedFile);
        assertNoStorageAddress(capturedOutput.getAll(), storedFile);
    }

    @Test
    void testTypeOfTheCopyFollowsFromTheName() throws Exception {
        long scanRowId = insertRow(dataTableId, "scan", "application/pdf", CONTENT);
        long noteRowId = insertRow(dataTableId, "note.txt", "image/png", CONTENT);

        FileEntry scanFileEntry = getFile(scanRowId, ENVIRONMENT_ID);

        assertThat(scanFileEntry.getName()).isEqualTo("scan");
        assertThat(scanFileEntry.getMimeType()).isEqualTo("application/octet-stream");

        FileEntry noteFileEntry = getFile(noteRowId, ENVIRONMENT_ID);

        assertThat(noteFileEntry.getName()).isEqualTo("note.txt");
        assertThat(noteFileEntry.getMimeType()).isEqualTo("text/plain");
    }

    @Test
    void testEachWorkspaceGetsItsOwnFileOfTheSameTableAndRow() throws Exception {
        long rowId = insertRow(dataTableId, "cat.png", "image/png", CONTENT);

        long otherWorkspaceId = createWorkspace();

        long otherDataTableId = createTable(otherWorkspaceId, ENVIRONMENT_ID);

        long otherRowId = insertRow(otherDataTableId, "dog.png", "image/png", OTHER_CONTENT);

        assertThat(otherDataTableId).isNotEqualTo(dataTableId);
        assertThat(otherRowId).isEqualTo(rowId);

        FileEntry fileEntry = getFile(rowId, ENVIRONMENT_ID);

        assertThat(fileEntry.getName()).isEqualTo("cat.png");
        assertThat(readFile(fileEntry)).isEqualTo(CONTENT);

        FileEntry otherFileEntry = getFile(
            componentHandler, createWorkflow(otherWorkspaceId), otherRowId, ENVIRONMENT_ID);

        assertThat(otherFileEntry.getName()).isEqualTo("dog.png");
        assertThat(readFile(otherFileEntry)).isEqualTo(OTHER_CONTENT);
    }

    @Test
    void testRowInDevelopmentIsNotFoundInProduction() {
        long productionEnvironmentId = Environment.PRODUCTION.ordinal();

        assertThat(createTable(Workspace.DEFAULT_WORKSPACE_ID, productionEnvironmentId)).isEqualTo(dataTableId);

        long rowId = insertRow(dataTableId, "cat.png", "image/png", CONTENT);

        assertGetFileFails(
            componentHandler, rowId, productionEnvironmentId,
            "Record %s not found in data table '%s'".formatted(rowId, tableName));
    }

    @Test
    void testCopyOutlivesTheFileOfTheRow(CapturedOutput capturedOutput) throws Exception {
        long rowId = insertRow(dataTableId, "cat.png", "image/png", CONTENT);

        StoredFile storedFile = getStoredFile(dataTableId);

        FileEntry fileEntry = getFile(rowId, ENVIRONMENT_ID);

        dataTableRowFacade.updateRow(
            dataTableId, rowId, Map.of("photo", storeUpload(dataTableId, "dog.png", "image/png", OTHER_CONTENT)),
            ENVIRONMENT_ID);

        awaitFileGone(storedFile);

        assertThat(readFile(getFile(rowId, ENVIRONMENT_ID))).isEqualTo(OTHER_CONTENT);

        StoredFile replacingStoredFile = getStoredFile(dataTableId);

        dataTableRowService.deleteRow(dataTableId, rowId, ENVIRONMENT_ID);

        awaitFileGone(replacingStoredFile);

        assertThat(readFile(fileEntry)).isEqualTo(CONTENT);

        Throwable throwable = assertGetFileFails(
            componentHandler, rowId, ENVIRONMENT_ID,
            "Record %s not found in data table '%s'".formatted(rowId, tableName));

        assertNoStorageAddress(ExceptionUtils.getStackTrace(throwable), storedFile, replacingStoredFile);
        assertNoStorageAddress(capturedOutput.getAll(), storedFile, replacingStoredFile);
    }

    @Test
    void testStorageThatFailsGivesNoAddress(CapturedOutput capturedOutput) {
        long rowId = insertRow(dataTableId, "cat.png", "image/png", CONTENT);

        StoredFile storedFile = getStoredFile(dataTableId);

        assertThat(dataTableFileStorage.deleteFile(storedFile.name())).isTrue();

        Throwable throwable = assertGetFileFails(
            componentHandler, rowId, ENVIRONMENT_ID, "The file could not be read");

        assertNoStorageAddress(ExceptionUtils.getStackTrace(throwable), storedFile);
        assertThat(capturedOutput.getAll()).contains("File %s could not be read".formatted(storedFile.id()));
        assertNoStorageAddress(capturedOutput.getAll(), storedFile);
    }

    @Test
    void testFileRemovedWhileItIsReadGivesNoAddress(CapturedOutput capturedOutput) {
        long rowId = insertRow(dataTableId, "cat.png", "image/png", CONTENT);

        StoredFile storedFile = getStoredFile(dataTableId);

        DataTableFileFacade removingDataTableFileFacade = mock(DataTableFileFacade.class);

        when(removingDataTableFileFacade.fetchFileContent(anyLong(), anyLong(), any())).thenAnswer(invocation -> {
            dataTableRowService.deleteRow(dataTableId, rowId, ENVIRONMENT_ID);

            return dataTableFileFacade.fetchFileContent(
                invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2));
        });

        ComponentHandler removingComponentHandler = new DataTableComponentHandler(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWebhookService,
            dataTableWorkspaceResolver, removingDataTableFileFacade);

        Throwable throwable = assertGetFileFails(
            removingComponentHandler, rowId, ENVIRONMENT_ID,
            "The file in column 'photo' of record %s was removed or replaced while it was read. Run the step again"
                .formatted(rowId));

        assertNoStorageAddress(ExceptionUtils.getStackTrace(throwable), storedFile);
        assertNoStorageAddress(capturedOutput.getAll(), storedFile);
    }

    @Test
    void testDeployedWorkflowGetsTheFileOfACreatedRow(CapturedOutput capturedOutput) throws Exception {
        long projectDeploymentId = deployProject();

        try {
            TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

            transactionTemplate.executeWithoutResult(
                status -> insertRow(dataTableId, "cat.png", "image/png", CONTENT));

            StoredFile storedFile = getStoredFile(dataTableId);

            Job job = Awaitility.await()
                .atMost(Duration.ofSeconds(60))
                .until(this::fetchEndedJob, Optional::isPresent)
                .orElseThrow();

            assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);

            Map<String, ?> outputs = taskFileStorage.readJobOutputs(Objects.requireNonNull(job.getOutputs()));

            Parameters outputParameters = ParametersFactory.create(outputs);

            FileEntry fileEntry = outputParameters.getRequiredFileEntry("file");

            assertThat(fileEntry.getName()).isEqualTo("cat.png");
            assertThat(readFile(fileEntry)).isEqualTo(CONTENT);
            assertNoStorageAddress(String.valueOf(outputs), storedFile);
            assertNoStorageAddress(capturedOutput.getAll(), storedFile);
        } finally {
            authenticateAsNewAdmin();

            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, false);
        }
    }

    @Test
    void testPagesAndDrawingsRunNoScriptsAtThePublicAddress() throws Exception {
        assertRunsNoScripts(
            "page.html", "text/html", "<html><body><script>document.title = 'changed'</script></body></html>");
        assertRunsNoScripts(
            "drawing.svg", "image/svg+xml",
            "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>document.title = 'changed'</script></svg>");
    }

    private String addWorkflow(long workflowProjectId) {
        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            workflowProjectId, DEFINITION.replace("TABLE_NAME", tableName));

        return projectWorkflow.getWorkflowId();
    }

    private Throwable assertGetFileFails(
        ComponentHandler getFileComponentHandler, long rowId, long environmentId, String message) {

        Throwable throwable = catchThrowable(() -> getFile(getFileComponentHandler, workflowId, rowId, environmentId));

        assertThat(throwable).isInstanceOf(DataTableException.class)
            .hasMessage(message);

        return throwable;
    }

    private static void assertNoStorageAddress(String text, StoredFile... storedFiles) {
        for (StoredFile storedFile : storedFiles) {
            assertThat(text).doesNotContain(storedFile.name(), storedFile.url());
        }
    }

    private void assertRunsNoScripts(String name, String mimeType, String text) throws Exception {
        byte[] content = text.getBytes(StandardCharsets.UTF_8);

        FileEntry fileEntry = getFile(insertRow(dataTableId, name, mimeType, content), ENVIRONMENT_ID);

        com.bytechef.file.storage.domain.FileEntry storedFileEntry = new com.bytechef.file.storage.domain.FileEntry(
            fileEntry.getName(), fileEntry.getExtension(), fileEntry.getMimeType(), fileEntry.getUrl());

        String id = URLEncoder.encode(storedFileEntry.toId(), StandardCharsets.UTF_8);

        try (HttpClient httpClient = createHttpClient()) {
            HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl() + "/file-entries/" + id + "/content"))
                .GET()
                .build();

            HttpResponse<byte[]> httpResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofByteArray());

            assertThat(httpResponse.statusCode()).isEqualTo(200);
            assertThat(httpResponse.body()).isEqualTo(content);

            HttpHeaders httpHeaders = httpResponse.headers();

            assertThat(httpHeaders.firstValue("Content-Type"))
                .hasValueSatisfying(contentType -> assertThat(contentType).startsWith(mimeType));
            assertThat(httpHeaders.allValues("Content-Security-Policy")).contains("sandbox");
            assertThat(httpHeaders.allValues("X-Content-Type-Options")).contains("nosniff");
        }
    }

    private void authenticateAsNewAdmin() {
        User owner = createUser("owner", AuthorityConstants.ADMIN, null);

        authenticateAsTenantAdmin(owner.getLogin());
    }

    private void awaitFileGone(StoredFile storedFile) {
        Awaitility.await()
            .atMost(Duration.ofSeconds(60))
            .until(
                () -> jdbcTemplate.queryForList(
                    "SELECT id FROM data_table_file WHERE id = ?", Long.class, storedFile.id()),
                List::isEmpty);

        assertThat(catchThrowable(() -> dataTableFileStorage.readFile(storedFile.name(), storedFile.url())))
            .isNotNull();
    }

    private ActionContext createActionContext(String actionWorkflowId, long environmentId) {
        return contextFactory.createActionContext(
            "dataTable", 1, "getFile", null, null, null, null, actionWorkflowId, null, environmentId,
            PlatformType.AUTOMATION, false);
    }

    private long createProject(long workspaceId) {
        return projectFacade.createProject(
            ProjectDTO.builder()
                .name("Get File " + UUID.randomUUID())
                .workspaceId(workspaceId)
                .build());
    }

    private long createTable(long workspaceId, long environmentId) {
        return dataTableService.createTable(
            workspaceId, tableName, null, List.of(new ColumnSpec("photo", ColumnType.FILE)), environmentId);
    }

    private String createWorkflow(long workspaceId) {
        authenticateAsNewAdmin();

        try {
            return addWorkflow(createProject(workspaceId));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private long createWorkspace() {
        authenticateAsNewAdmin();

        try {
            Workspace workspace = workspaceService.create(new Workspace("Other " + UUID.randomUUID()));

            return Objects.requireNonNull(workspace.getId());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private long deployProject() {
        authenticateAsNewAdmin();

        try {
            projectFacade.publishProject(projectId, "v1", false);

            DeployedProject deployedProject = projectDeploymentFacade.deployProject(
                projectId, 1, Environment.DEVELOPMENT, "Get File " + UUID.randomUUID(), null);

            projectDeploymentFacade.enableProjectDeployment(deployedProject.projectDeploymentId(), true);

            return deployedProject.projectDeploymentId();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private Optional<Job> fetchEndedJob() {
        return jobRepository.findTop1ByWorkflowIdOrderByIdDesc(workflowId)
            .filter(
                job -> job.getStatus() == Job.Status.COMPLETED || job.getStatus() == Job.Status.FAILED ||
                    job.getStatus() == Job.Status.STOPPED);
    }

    private FileEntry getFile(long rowId, long environmentId) throws Exception {
        return getFile(componentHandler, workflowId, rowId, environmentId);
    }

    private FileEntry getFile(
        ComponentHandler getFileComponentHandler, String actionWorkflowId, long rowId, long environmentId)
        throws Exception {

        SecurityContext securityContext = SecurityContextHolder.getContext();

        assertThat(securityContext.getAuthentication()).isNull();

        ComponentDefinition componentDefinition = getFileComponentHandler.getDefinition();

        ActionDefinition actionDefinition = componentDefinition.getActions()
            .stream()
            .filter(action -> Objects.equals(action.getName(), "getFile"))
            .findFirst()
            .orElseThrow();

        PerformFunction performFunction = (PerformFunction) actionDefinition.getPerform()
            .orElseThrow();

        return (FileEntry) performFunction.apply(
            ParametersFactory.create(Map.of("table", tableName, "id", rowId, "column", "photo")),
            ParametersFactory.create(Map.of()), createActionContext(actionWorkflowId, environmentId));
    }

    private StoredFile getStoredFile(long storedDataTableId) {
        StoredFile storedFile = jdbcTemplate.queryForObject(
            "SELECT id, storage_name, storage_url FROM data_table_file WHERE data_table_id = ?",
            (resultSet, rowNumber) -> new StoredFile(
                resultSet.getLong("id"), resultSet.getString("storage_name"), resultSet.getString("storage_url")),
            storedDataTableId);

        assertThat(storedFile).isNotNull();
        assertThat(storedFile.name()).isNotBlank();
        assertThat(storedFile.url()).isNotBlank();

        return storedFile;
    }

    private long insertRow(long rowDataTableId, String name, String mimeType, byte[] content) {
        DataTableRow dataTableRow = dataTableRowFacade.insertRow(
            rowDataTableId, Map.of("photo", storeUpload(rowDataTableId, name, mimeType, content)), ENVIRONMENT_ID);

        return dataTableRow.id();
    }

    private byte[] readFile(FileEntry fileEntry) {
        ActionContext actionContext = createActionContext(workflowId, ENVIRONMENT_ID);

        return actionContext.file(file -> file.readAllBytes(fileEntry));
    }

    private DataTableFileUpload storeUpload(
        long uploadDataTableId, String name, String mimeType, byte[] content) {

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                uploadDataTableId, ENVIRONMENT_ID, "photo", name, mimeType, mimeType.startsWith("image/"), UPLOADED_BY,
                APP_INSTANCE_ID),
            content);

        return new DataTableFileUpload(dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID);
    }

    private static String toText(FileEntry fileEntry) {
        return String.join(
            " ",
            Arrays.asList(
                fileEntry.getName(), String.valueOf(fileEntry.getExtension()), fileEntry.getMimeType(),
                fileEntry.getUrl(), fileEntry.toString()));
    }

    private record StoredFile(long id, String name, String url) {
    }
}
