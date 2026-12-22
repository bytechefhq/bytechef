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

package com.bytechef.automation.configuration.facade;

import static com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper.PREFIX_CATEGORY;
import static com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper.PREFIX_PROJECT_DESCRIPTION;
import static com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper.PREFIX_PROJECT_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.config.TestOwnerContributors;
import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.SharedTemplate;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectPublishResultDTO;
import com.bytechef.automation.configuration.dto.ProjectTemplateDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.listener.ProjectDeleteEventListener;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.listener.ProjectPublishPreListener;
import com.bytechef.automation.configuration.listener.ProjectVersionDeleteEventListener;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.PreBuiltTemplateService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowServiceImpl;
import com.bytechef.automation.configuration.service.SharedTemplateService;
import com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.category.domain.Category;
import com.bytechef.platform.category.repository.CategoryRepository;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.githubproxy.client.model.FileItem;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.commons.lang3.Validate;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.HttpClientErrorException;

/**
 * @author Ivica Cardic
 * @author Igor Beslic
 */
@SpringBootTest(
    classes = ProjectIntTestConfiguration.class,
    properties = {
        "bytechef.automation.project-import.max-entry-size=64KB",
        "bytechef.workflow.repository.jdbc.enabled=true"
    })
@Import({
    PostgreSQLContainerConfiguration.class, ProjectFacadeIntTest.RecordingDeleteListenerConfiguration.class,
    ProjectFacadeIntTest.RecordingPublishListenerConfiguration.class
})
@ProjectIntTestConfigurationSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
public class ProjectFacadeIntTest {

    private static final Instant EARLIER_DATE = Instant.parse("2026-01-02T03:04:05Z");

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private TestOwnerContributors testOwnerContributors;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectTagFacade projectTagFacade;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    TagRepository tagRepository;

    @Autowired
    private WorkflowCrudRepository workflowRepository;

    @Autowired
    private WorkflowService workflowService;

    @MockitoBean
    private SharedTemplateFileStorage sharedTemplateFileStorage;

    @MockitoBean
    private SharedTemplateService sharedTemplateService;

    @MockitoBean
    private PreBuiltTemplateService preBuiltTemplateService;

    private Workspace workspace;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private ProjectDeploymentFacadeHelper projectFacadeInstanceHelper;

    @Autowired
    private ProjectWorkflowServiceImpl projectWorkflowServiceImpl;

    private static final Random random = new SecureRandom();

    @AfterEach
    public void afterEach() {
        projectWorkflowRepository.deleteAll();
        projectRepository.deleteAll();

        for (Workflow workflow : workflowRepository.findAll()) {
            workflowRepository.deleteById(workflow.getId());
        }

        workspaceRepository.deleteAll();

        categoryRepository.deleteAll();
        tagRepository.deleteAll();

    }

    @BeforeEach
    public void beforeEach() {
        workspace = workspaceRepository.save(new Workspace("test"));
    }

    @Test
    public void testAddWorkflow() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        ProjectWorkflowDTO workflowDTO = projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        ProjectWorkflow projectWorkflow =
            projectWorkflowServiceImpl.getProjectWorkflow(workflowDTO.getProjectWorkflowId());

        Optional<Workflow> workflowOptional = workflowRepository.findById(projectWorkflow.getWorkflowId());

        Assertions.assertTrue(workflowOptional.isPresent(), "Workflow not found");

        Workflow workflow = workflowOptional.get();

        assertThat(workflowDTO.getDescription()).isEqualTo(workflow.getDescription());
        assertThat(workflowDTO.getLabel()).isEqualTo(workflow.getLabel());
    }

    @Test
    public void testCreate() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        Category category = projectDTO.category();

        assertThat(category.getName()).startsWith(PREFIX_CATEGORY);

        assertThat(projectDTO.description()).startsWith(PREFIX_PROJECT_DESCRIPTION);
        assertThat(projectDTO.name()).startsWith(PREFIX_PROJECT_NAME);
        assertThat(projectDTO.id()).isNotNull();
        assertThat(projectDTO.tags()).hasSize(3);
        assertThat(projectDTO.projectWorkflowIds()).hasSize(0);
        assertThat(categoryRepository.count()).isEqualTo(1);
        assertThat(tagRepository.count()).isEqualTo(3);
    }

    @Test
    public void testDelete() {
        ProjectDTO projectDTO1 = projectFacadeInstanceHelper.createProject(workspace.getId());
        ProjectDTO projectDTO2 = projectFacadeInstanceHelper.createProject(workspace.getId());

        ProjectWorkflowDTO projectWorkflowDTO1 = projectFacadeInstanceHelper.addTestWorkflow(projectDTO1);
        ProjectWorkflowDTO projectWorkflowDTO2 = projectFacadeInstanceHelper.addTestWorkflow(projectDTO2);

        String workflowId1 = projectWorkflowDTO1.getId();
        String workflowId2 = projectWorkflowDTO2.getId();

        Long projectWorkflowId1 = projectWorkflowDTO1.getProjectWorkflowId();
        Long projectWorkflowId2 = projectWorkflowDTO2.getProjectWorkflowId();

        // Verify initial state - both workflow and project_workflow tables have records
        assertThat(projectRepository.count()).isEqualTo(2);
        assertThat(tagRepository.count()).isEqualTo(6);

        List<Workflow> workflows = workflowRepository.findAll();

        assertThat(workflows.size()).isEqualTo(2);

        assertThat(projectWorkflowRepository.count()).isEqualTo(2);

        // Verify specific workflow records exist in workflow table
        assertThat(workflowRepository.findById(workflowId1)).isPresent();
        assertThat(workflowRepository.findById(workflowId2)).isPresent();

        // Verify specific project workflow records exist in project_workflow table
        assertThat(projectWorkflowRepository.findById(projectWorkflowId1)).isPresent();
        assertThat(projectWorkflowRepository.findById(projectWorkflowId2)).isPresent();

        projectFacade.deleteProject(projectDTO1.id());

        assertThat(projectRepository.count()).isEqualTo(1);

        workflows = workflowRepository.findAll();

        assertThat(workflows.size()).isEqualTo(1);

        assertThat(projectWorkflowRepository.count()).isEqualTo(1);

        // Verify specific records for project1 are deleted from workflow table
        assertThat(workflowRepository.findById(workflowId1)).isEmpty();
        // Verify project2 workflow record still exists in workflow table
        assertThat(workflowRepository.findById(workflowId2)).isPresent();

        // Verify specific records for project1 are deleted from project_workflow table
        assertThat(projectWorkflowRepository.findById(projectWorkflowId1)).isEmpty();
        // Verify project2 project workflow record still exists in project_workflow table
        assertThat(projectWorkflowRepository.findById(projectWorkflowId2)).isPresent();

        projectFacade.deleteProject(projectDTO2.id());

        assertThat(projectRepository.count()).isEqualTo(0);
        assertThat(tagRepository.count()).isEqualTo(6);

        workflows = workflowRepository.findAll();

        assertThat(workflows.size()).isEqualTo(0);

        assertThat(projectWorkflowRepository.count()).isEqualTo(0);

        // Verify all specific workflow records are deleted from workflow table
        assertThat(workflowRepository.findById(workflowId1)).isEmpty();
        assertThat(workflowRepository.findById(workflowId2)).isEmpty();

        // Verify all specific project workflow records are deleted from project_workflow table
        assertThat(projectWorkflowRepository.findById(projectWorkflowId1)).isEmpty();
        assertThat(projectWorkflowRepository.findById(projectWorkflowId2)).isEmpty();
    }

    @Test
    public void testDeleteProjectVersion() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        projectFacade.publishProject(projectDTO.id(), "first", false);
        projectFacade.publishProject(projectDTO.id(), "second", false);

        List<String> firstVersionWorkflowIds = getProjectVersionWorkflowIds(projectDTO.id(), 1);

        assertThat(firstVersionWorkflowIds).hasSize(1);

        projectFacade.deleteProjectVersion(projectDTO.id(), 1);

        Project project = projectRepository.findById(projectDTO.id())
            .orElseThrow();

        assertThat(project.getProjectVersions())
            .extracting(ProjectVersion::getVersion)
            .containsExactlyInAnyOrder(2, 3);
        assertThat(getProjectVersionWorkflowIds(projectDTO.id(), 1)).isEmpty();
        assertThat(workflowRepository.findById(firstVersionWorkflowIds.getFirst())).isEmpty();
        assertThat(getProjectVersionWorkflowIds(projectDTO.id(), 2)).hasSize(1);
        assertThat(getProjectVersionWorkflowIds(projectDTO.id(), 3)).hasSize(1);
    }

    @Test
    public void testDeleteProjectVersionAsksListeners() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        long projectId = Objects.requireNonNull(projectDTO.id());

        projectFacade.publishProject(projectId, "first", false);
        projectFacade.publishProject(projectId, "second", false);

        List<String> firstVersionWorkflowIds = getProjectVersionWorkflowIds(projectId, 1);

        RecordingDeleteListenerConfiguration.REFUSED_PROJECT_IDS.add(projectId);

        try {
            assertThatThrownBy(() -> projectFacade.deleteProjectVersion(projectId, 1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Project version v=1 is refused");

            assertThat(RecordingDeleteListenerConfiguration.STORED_WORKFLOW_IDS.get(projectId))
                .isNotEmpty()
                .isEqualTo(firstVersionWorkflowIds);
        } finally {
            RecordingDeleteListenerConfiguration.REFUSED_PROJECT_IDS.clear();
            RecordingDeleteListenerConfiguration.STORED_WORKFLOW_IDS.clear();
        }

        Project project = getProject(projectId);

        assertThat(project.getProjectVersions())
            .extracting(ProjectVersion::getVersion)
            .containsExactlyInAnyOrder(1, 2, 3);
        assertThat(getProjectVersionWorkflowIds(projectId, 1)).isEqualTo(firstVersionWorkflowIds);
        assertThat(workflowRepository.findById(firstVersionWorkflowIds.getFirst())).isPresent();
    }

    @Test
    public void testDeleteProjectVersionRejectsDeployedVersion() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.createProjectDeployment(workspace.getId(), projectDTO);

        assertThatThrownBy(() -> projectFacade.deleteProjectVersion(projectDTO.id(), 1))
            .isInstanceOf(ConfigurationException.class);

        assertThat(getProjectVersionWorkflowIds(projectDTO.id(), 1)).hasSize(1);

        projectFacade.deleteProject(projectDTO.id());
    }

    @Test
    public void testDeleteProjectVersionRejectsDraftVersion() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        assertThatThrownBy(() -> projectFacade.deleteProjectVersion(projectDTO.id(), 1))
            .isInstanceOf(ConfigurationException.class);

        assertThat(getProjectVersionWorkflowIds(projectDTO.id(), 1)).hasSize(1);
    }

    @Test
    public void testExportProject() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        byte[] exportedData = projectFacade.exportProject(projectDTO.id(), null);

        assertThat(exportedData).isNotNull();
        assertThat(exportedData.length).isGreaterThan(0);

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(exportedData))) {
            ZipEntry zipEntry;
            boolean foundProjectJson = false;
            boolean foundWorkflowFile = false;

            while ((zipEntry = zis.getNextEntry()) != null) {
                String name = zipEntry.getName();

                if ("project.json".equals(name)) {
                    foundProjectJson = true;
                } else if (name.startsWith("workflow-")) {
                    foundWorkflowFile = true;
                }

                zis.closeEntry();
            }

            assertThat(foundProjectJson).isTrue();
            assertThat(foundWorkflowFile).isTrue();
        } catch (Exception e) {
            Assertions.fail("Failed to read exported ZIP file", e);
        }
    }

    @Test
    public void testExportProjectSkipsAgentWorkflowsAndCarriesContributedContent() throws Exception {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        ProjectWorkflow agentProjectWorkflow = addAgentWorkflow(projectDTO);

        byte[] exportedData = projectFacade.exportProject(projectDTO.id(), null);

        List<String> workflowEntryNames = new ArrayList<>();
        List<String> contentEntryNames = new ArrayList<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(exportedData))) {
            ZipEntry zipEntry;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                String name = zipEntry.getName();

                if (name.startsWith("workflow-")) {
                    workflowEntryNames.add(name);
                } else if (name.startsWith("test-content/")) {
                    contentEntryNames.add(name);
                }

                zipInputStream.closeEntry();
            }
        }

        assertThat(workflowEntryNames).hasSize(1)
            .doesNotContain("workflow-" + agentProjectWorkflow.getUuid() + ".json");
        assertThat(contentEntryNames).containsExactly(RecordingDeleteListenerConfiguration.CONTENT_FILE);

        long importedProjectId = projectFacade.importProject(exportedData, workspace.getId());

        assertThat(projectWorkflowServiceImpl.getProjectWorkflows(importedProjectId))
            .extracting(ProjectWorkflow::getType)
            .containsExactly(ProjectWorkflowType.WORKFLOW);
        assertThat(RecordingDeleteListenerConfiguration.IMPORTED_CONTENT.get(importedProjectId))
            .containsOnlyKeys(RecordingDeleteListenerConfiguration.CONTENT_FILE);
    }

    @Test
    public void testDuplicateProjectSkipsAgentWorkflowsAndDuplicatesContributedContent() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        addAgentWorkflow(projectDTO);

        RecordingDeleteListenerConfiguration.DUPLICATED_PROJECT_IDS.clear();

        ProjectDTO duplicatedProjectDTO = projectFacade.duplicateProject(projectDTO.id());

        assertThat(projectWorkflowServiceImpl.getProjectWorkflows(Objects.requireNonNull(duplicatedProjectDTO.id())))
            .extracting(ProjectWorkflow::getType)
            .containsExactly(ProjectWorkflowType.WORKFLOW);
        assertThat(workflowRepository.findAll()).hasSize(3);
        assertThat(RecordingDeleteListenerConfiguration.DUPLICATED_PROJECT_IDS)
            .containsExactly(List.of(projectDTO.id(), duplicatedProjectDTO.id()));
    }

    @Test
    public void testExportProjectSkipsDataSyncWorkflows() throws Exception {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        ProjectWorkflow dataSyncProjectWorkflow = addDataSyncWorkflow(projectDTO);

        byte[] exportedData = projectFacade.exportProject(projectDTO.id(), null);

        List<String> workflowEntryNames = new ArrayList<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(exportedData))) {
            ZipEntry zipEntry;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                String name = zipEntry.getName();

                if (name.startsWith("workflow-")) {
                    workflowEntryNames.add(name);
                }

                zipInputStream.closeEntry();
            }
        }

        assertThat(workflowEntryNames).hasSize(1)
            .doesNotContain("workflow-" + dataSyncProjectWorkflow.getUuid() + ".json");

        long importedProjectId = projectFacade.importProject(exportedData, workspace.getId());

        assertThat(projectWorkflowServiceImpl.getProjectWorkflows(importedProjectId))
            .extracting(ProjectWorkflow::getType)
            .containsExactly(ProjectWorkflowType.WORKFLOW);
    }

    @Test
    public void testDuplicateProjectSkipsDataSyncWorkflows() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        addDataSyncWorkflow(projectDTO);

        ProjectDTO duplicatedProjectDTO = projectFacade.duplicateProject(projectDTO.id());

        assertThat(projectWorkflowServiceImpl.getProjectWorkflows(Objects.requireNonNull(duplicatedProjectDTO.id())))
            .extracting(ProjectWorkflow::getType)
            .containsExactly(ProjectWorkflowType.WORKFLOW);
    }

    @Test
    public void testExportProjectVersion() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        projectFacade.publishProject(projectDTO.id(), "first", false);

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        assertThat(countExportedWorkflows(projectFacade.exportProject(projectDTO.id(), 1))).isEqualTo(1);
        assertThat(countExportedWorkflows(projectFacade.exportProject(projectDTO.id(), 2))).isEqualTo(2);
        assertThat(countExportedWorkflows(projectFacade.exportProject(projectDTO.id(), null))).isEqualTo(2);
    }

    @Test
    public void testExportProjectUnknownVersion() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        assertThatThrownBy(() -> projectFacade.exportProject(projectDTO.id(), 5))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    public void testExportProjectInvalidId() {
        Assertions.assertThrows(
            Exception.class,
            () -> projectFacade.exportProject(999999L, null));
    }

    @Test
    public void testExportSharedProject() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        FileEntry mockFileEntry = new FileEntry(
            "project_test.zip", "zip", "application/zip", "http://localhost/shared/project_test.zip");

        when(sharedTemplateFileStorage.storeFileContent(any(String.class), any()))
            .thenReturn(mockFileEntry);

        projectFacade.exportSharedProject(projectDTO.id(), null);
    }

    @Test
    public void testGetPreBuiltProjectTemplates() {
        byte[] projectZip;

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            zipOutputStream.putNextEntry(new ZipEntry("template.json"));

            String templateJson =
                "{\"description\":\"Catalog description\",\"projectVersion\":1,\"categories\":[\"sales\"]}";

            zipOutputStream.write(templateJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("project.json"));

            String projectJson = "{\"name\":\"Catalog Project\",\"description\":\"Catalog imported project\"}";

            zipOutputStream.write(projectJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("workflow-test.json"));

            String workflowJson = "\"{\\\"tasks\\\":[]}\"";

            zipOutputStream.write(workflowJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();
            zipOutputStream.finish();

            projectZip = byteArrayOutputStream.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        when(preBuiltTemplateService.getFiles("projects"))
            .thenReturn(List.of(new FileItem("projects/catalog-project.zip", 0, "sha", "ref", null)));

        when(preBuiltTemplateService.getPrebuiltTemplateData(any(String.class))).thenReturn(projectZip);

        List<ProjectTemplateDTO> projectTemplateDTOs = projectFacade.getPreBuiltProjectTemplates(null, null);

        assertThat(projectTemplateDTOs).isNotNull();
        assertThat(projectTemplateDTOs).hasSize(1);

        ProjectTemplateDTO projectTemplateDTO = projectTemplateDTOs.getFirst();

        ProjectTemplateDTO.ProjectInfo project = projectTemplateDTO.project();

        assertThat(project.name()).isEqualTo("Catalog Project");

        assertThat(projectTemplateDTO.categories()).contains("sales");
    }

    @Test
    public void testGetProject() {
        Project project = new Project();

        project.setWorkspaceId(workspace.getId());

        Category category = categoryRepository.save(new Category("category1"));

        project.setCategory(category);
        project.setName("name");

        Tag tag1 = tagRepository.save(new Tag("tag1"));
        Tag tag2 = tagRepository.save(new Tag("tag2"));

        project.setTags(List.of(tag1, tag2));

        project = projectRepository.save(project);

        assertThat(projectFacade.getProject(Validate.notNull(project.getId(), "id")))
            .hasFieldOrPropertyWithValue("category", category)
            .hasFieldOrPropertyWithValue("id", Validate.notNull(project.getId(), "id"))
            .hasFieldOrPropertyWithValue("name", "name")
            .hasFieldOrPropertyWithValue("tags", List.of(tag1, tag2));
    }

    @Test
    public void testGetProjectListsOnlyOrdinaryProjectWorkflowIds() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        ProjectWorkflowDTO projectWorkflowDTO = projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        addAgentWorkflow(projectDTO);

        assertThat(projectFacade.getProject(Objects.requireNonNull(projectDTO.id())))
            .extracting(ProjectDTO::projectWorkflowIds)
            .isEqualTo(List.of(projectWorkflowDTO.getProjectWorkflowId()));
    }

    @Test
    public void testGetProjects() {
        List<ProjectDTO> testProjectDTOs = new ArrayList<>();

        testProjectDTOs.add(projectFacadeInstanceHelper.createProject(workspace.getId()));
        testProjectDTOs.add(projectFacadeInstanceHelper.createProject(workspace.getId()));
        testProjectDTOs.add(projectFacadeInstanceHelper.createProject(workspace.getId()));
        testProjectDTOs.add(projectFacadeInstanceHelper.createProject(workspace.getId()));

        List<ProjectDTO> projectsDTOs = projectFacade.getProjects(null, null, null, null);

        assertThat(projectsDTOs).hasSize(testProjectDTOs.size());

        ProjectDTO projectDTO = projectsDTOs.get(random.nextInt(testProjectDTOs.size()));

        Project project = projectDTO.toProject();

        Category category = projectDTO.category();

        projectsDTOs = projectFacade.getProjects(category.getId(), null, null, null);

        assertThat(projectsDTOs).hasSize(1);

        assertThat(projectFacade.getProject(Validate.notNull(project.getId(), "id")))
            .isEqualTo(projectDTO)
            .hasFieldOrPropertyWithValue("category", category)
            .hasFieldOrPropertyWithValue("tags", projectDTO.tags());
    }

    @Test
    public void testAProjectIsPublishableWithAWorkflow() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        assertThat(getListedProjectDTO(projectDTO.id()).publishable()).isFalse();
        assertThat(getProjectDTO(projectDTO.id()).publishable()).isFalse();

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        assertThat(getListedProjectDTO(projectDTO.id()).publishable()).isTrue();
        assertThat(getProjectDTO(projectDTO.id()).publishable()).isTrue();
    }

    @Test
    public void testGetProjectsReportsUnpublishedChanges() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        assertThat(getListedProjectDTO(projectDTO.id()).unpublishedChanges()).isTrue();

        projectFacade.publishProject(projectDTO.id(), "first", false);

        assertThat(getListedProjectDTO(projectDTO.id()).unpublishedChanges()).isFalse();
        assertThat(getProjectDTO(projectDTO.id()).unpublishedChanges()).isFalse();

        Workflow draftWorkflow = getFirstWorkflow(projectDTO.id(), 2);

        projectWorkflowFacade.updateWorkflow(
            draftWorkflow.getId(), "{\"label\": \"Test Workflow\", \"description\": \"Changed\", \"tasks\": []}",
            draftWorkflow.getVersion());

        assertThat(getListedProjectDTO(projectDTO.id()).unpublishedChanges()).isTrue();
        assertThat(getProjectDTO(projectDTO.id()).unpublishedChanges()).isTrue();
    }

    @Test
    public void testGetProjectsReportsUnpublishedChangesWhenPublishedWorkflowIsMissing() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        projectFacade.publishProject(projectDTO.id(), "first", false);

        Workflow publishedWorkflow = getFirstWorkflow(projectDTO.id(), 1);

        workflowService.delete(publishedWorkflow.getId());

        assertThat(getListedProjectDTO(projectDTO.id()).unpublishedChanges()).isTrue();
    }

    @Test
    public void testGetWorkspaceProjectsDevelopmentDeploymentCount() {
        ProjectDTO developmentProjectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.createProjectDeployment(workspace.getId(), developmentProjectDTO);
        projectFacadeInstanceHelper.createProjectDeploymentForEnvironment(
            workspace.getId(), developmentProjectDTO, Environment.DEVELOPMENT);

        ProjectDTO productionProjectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(productionProjectDTO);

        projectFacade.publishProject(productionProjectDTO.id(), "Published for test", false);

        projectFacadeInstanceHelper.createProjectDeploymentForEnvironment(
            workspace.getId(), productionProjectDTO, Environment.PRODUCTION);

        List<ProjectDTO> projectDTOs = projectFacade.getWorkspaceProjects(
            null, null, true, null, null, null, workspace.getId());

        assertThat(projectDTOs)
            .filteredOn(projectDTO -> projectDTO.id()
                .equals(developmentProjectDTO.id()))
            .singleElement()
            .extracting(ProjectDTO::developmentDeploymentCount)
            .isEqualTo(2);
        assertThat(projectDTOs)
            .filteredOn(projectDTO -> projectDTO.id()
                .equals(productionProjectDTO.id()))
            .singleElement()
            .extracting(ProjectDTO::developmentDeploymentCount)
            .isEqualTo(0);

        assertThat(projectFacade.getProject(developmentProjectDTO.id())
            .developmentDeploymentCount()).isNull();

        projectFacade.deleteProject(developmentProjectDTO.id());
        projectFacade.deleteProject(productionProjectDTO.id());
    }

    @Test
    public void testGetProjectTagsExcludesTagsOfOtherWorkspaces() {
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other"));

        Project project = new Project();

        project.setName("name");
        project.setTags(List.of(tagRepository.save(new Tag("workspace-tag"))));
        project.setWorkspaceId(workspace.getId());

        projectRepository.save(project);

        Project otherProject = new Project();

        otherProject.setName("other");
        otherProject.setTags(List.of(tagRepository.save(new Tag("other-workspace-tag"))));
        otherProject.setWorkspaceId(otherWorkspace.getId());

        projectRepository.save(otherProject);

        assertThat(projectTagFacade.getProjectTags(workspace.getId()))
            .extracting(Tag::getName)
            .containsExactly("workspace-tag");
        assertThat(projectTagFacade.getProjectTags(otherWorkspace.getId()))
            .extracting(Tag::getName)
            .containsExactly("other-workspace-tag");
    }

    @Test
    public void testGetProjectTags() {
        Project project = new Project();

        project.setWorkspaceId(workspace.getId());

        Tag tag1 = tagRepository.save(new Tag("tag1"));
        Tag tag2 = tagRepository.save(new Tag("tag2"));

        project.setName("name");
        project.setTags(List.of(tag1, tag2));

        projectRepository.save(project);

        assertThat(
            projectTagFacade.getProjectTags(workspace.getId())
                .stream()
                .map(Tag::getName)
                .collect(Collectors.toSet())).contains("tag1", "tag2");

        project = new Project();

        project.setName("name2");
        project.setWorkspaceId(workspace.getId());

        tag1 = tagRepository.findById(Validate.notNull(tag1.getId(), "id"))
            .orElseThrow();

        project.setTags(List.of(tag1, tagRepository.save(new Tag("tag3"))));

        projectRepository.save(project);

        assertThat(
            projectTagFacade.getProjectTags(workspace.getId())
                .stream()
                .map(Tag::getName)
                .collect(Collectors.toSet())).contains("tag1", "tag2", "tag3");

        projectRepository.deleteById(Validate.notNull(project.getId(), "id"));

        assertThat(
            projectTagFacade.getProjectTags(workspace.getId())
                .stream()
                .map(Tag::getName)
                .collect(Collectors.toSet())).contains("tag1", "tag2");
    }

    @Test
    public void testGetProjectTemplatePreBuilt() {
        byte[] projectZip;

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            zipOutputStream.putNextEntry(new ZipEntry("template.json"));

            String templateJson = "{\"description\":\"PB description\",\"featured\":true,\"projectVersion\":1}";

            zipOutputStream.write(templateJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("project.json"));

            String projectJson = "{\"name\":\"PB Project\",\"description\":\"PB imported project\"}";

            zipOutputStream.write(projectJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("workflow-test.json"));

            String workflowJson = "\"{\\\"tasks\\\":[]}\"";

            zipOutputStream.write(workflowJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();
            zipOutputStream.finish();

            projectZip = byteArrayOutputStream.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        when(preBuiltTemplateService.getPrebuiltTemplateData(any(String.class)))
            .thenReturn(projectZip);

        ProjectTemplateDTO projectTemplateDTO = projectFacade.getProjectTemplate("any-id", false);

        assertThat(projectTemplateDTO).isNotNull();
        assertThat(projectTemplateDTO.description()).isEqualTo("PB description");
        assertThat(projectTemplateDTO.featured()).isTrue();
        assertThat(projectTemplateDTO.project()
            .name()).isEqualTo("PB Project");
        assertThat(projectTemplateDTO.workflows()).hasSize(1);
        assertThat(projectTemplateDTO.components()).isNotNull();
    }

    @Test
    public void testGetProjectTemplateKeepsWorkflowIdsAcrossCalls() {
        byte[] projectZip;

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            zipOutputStream.putNextEntry(new ZipEntry("template.json"));
            zipOutputStream.write("{\"description\":\"Stable\",\"projectVersion\":1}".getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("project.json"));
            zipOutputStream.write("{\"name\":\"Stable Project\"}".getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            for (String workflowName : List.of("workflow-first.json", "workflow-second.json")) {
                zipOutputStream.putNextEntry(new ZipEntry(workflowName));
                zipOutputStream.write("\"{\\\"tasks\\\":[]}\"".getBytes(StandardCharsets.UTF_8));
                zipOutputStream.closeEntry();
            }

            zipOutputStream.finish();

            projectZip = byteArrayOutputStream.toByteArray();
        } catch (Exception exception) {
            throw new RuntimeException(exception);
        }

        when(preBuiltTemplateService.getPrebuiltTemplateData(any(String.class)))
            .thenReturn(projectZip);

        ProjectTemplateDTO firstProjectTemplateDTO = Objects.requireNonNull(
            projectFacade.getProjectTemplate("stable-id", false));
        ProjectTemplateDTO secondProjectTemplateDTO = Objects.requireNonNull(
            projectFacade.getProjectTemplate("stable-id", false));

        List<String> firstIds = firstProjectTemplateDTO.workflows()
            .stream()
            .map(ProjectTemplateDTO.WorkflowInfo::id)
            .toList();
        List<String> secondIds = secondProjectTemplateDTO.workflows()
            .stream()
            .map(ProjectTemplateDTO.WorkflowInfo::id)
            .toList();

        assertThat(firstIds).hasSize(2)
            .doesNotHaveDuplicates()
            .isEqualTo(secondIds);
    }

    @Test
    public void testGetProjectTemplateReturnsNullForMissingPreBuiltTemplate() {
        when(preBuiltTemplateService.getPrebuiltTemplateData(any(String.class)))
            .thenThrow(
                HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, null, null));

        assertThat(projectFacade.getProjectTemplate("missing-id", false)).isNull();
    }

    @Test
    public void testGetProjectTemplateShared() {
        byte[] projectZip;

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            zipOutputStream.putNextEntry(new ZipEntry("template.json"));

            String templateJson = "{\"description\":\"Shared description\",\"projectVersion\":1}";

            zipOutputStream.write(templateJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("project.json"));

            String projectJson = "{\"name\":\"Imported Project\",\"description\":\"Test imported project\"}";

            zipOutputStream.write(projectJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("workflow-test.json"));

            String workflowJson = "\"{\\\"tasks\\\":[]}\""; // a JSON string containing workflow definition

            zipOutputStream.write(workflowJson.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            zipOutputStream.finish();

            projectZip = byteArrayOutputStream.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        FileEntry templateFileEntry = new FileEntry(
            "project.zip", "zip", "application/zip", "http://localhost/shared/project.zip");

        SharedTemplate sharedTemplate = new SharedTemplate();

        sharedTemplate.setTemplate(templateFileEntry);

        when(sharedTemplateFileStorage.getInputStream(any(FileEntry.class)))
            .thenReturn(new ByteArrayInputStream(projectZip));

        String projectUuid = "11111111-2222-3333-4444-555555555557";

        when(sharedTemplateService.getSharedTemplate(UUID.fromString(projectUuid)))
            .thenReturn(sharedTemplate);

        ProjectTemplateDTO projectTemplateDTO = projectFacade.getProjectTemplate(projectUuid, true);

        assertThat(projectTemplateDTO).isNotNull();
        assertThat(projectTemplateDTO.description()).isEqualTo("Shared description");
        assertThat(projectTemplateDTO.featured()).isFalse();

        ProjectTemplateDTO.ProjectInfo projectInfo = projectTemplateDTO.project();

        assertThat(projectInfo).isNotNull();
        assertThat(projectInfo.name()).isEqualTo("Imported Project");

        assertThat(projectTemplateDTO.workflows()).hasSize(1);
        assertThat(projectTemplateDTO.components()).isNotNull();
    }

    @Test
    public void testGetWorkspaceProjectsHidesEmbeddedAutomationProjects() {
        ProjectDTO automationProjectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());
        ProjectDTO plainProjectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        testOwnerContributors.addAutomationProjectId(automationProjectDTO.id());

        List<ProjectDTO> workspaceProjects = projectFacade.getWorkspaceProjects(
            null, null, false, null, null, null, workspace.getId());

        assertThat(workspaceProjects).extracting(ProjectDTO::id)
            .containsExactly(plainProjectDTO.id());
    }

    @Test
    public void testGetWorkspaceProjectWorkflowsHidesEmbeddedOwnedProjects() {
        ProjectDTO automationProjectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());
        ProjectDTO plainProjectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(automationProjectDTO);

        ProjectWorkflowDTO plainProjectWorkflowDTO = projectFacadeInstanceHelper.addTestWorkflow(plainProjectDTO);

        testOwnerContributors.addAutomationProjectId(automationProjectDTO.id());

        assertThat(projectFacade.getWorkspaceProjectWorkflows(workspace.getId()))
            .extracting(ProjectWorkflowDTO::getId)
            .containsExactly(plainProjectWorkflowDTO.getId());
    }

    @Test
    public void testGetProjectWorkflows() {
        List<Workflow> allWorkflows = workflowRepository.findAll();

        int initialWorkflowsCount = allWorkflows.size();

        createTestProjectWorkflows(3, 7, 10);

        List<Workspace> workspaces = workspaceRepository.findAll();

        for (Workspace workspace : workspaces) {
            String workspaceName = workspace.getName();

            if (!workspaceName.startsWith("test_workspace_")) {
                continue;
            }

            List<ProjectDTO> workspaceProjects = projectFacade.getWorkspaceProjects(null, null, false, null,
                null, null, workspace.getId());

            assertThat(workspaceProjects.size()).isEqualTo(7);

            for (ProjectDTO projectDTO : workspaceProjects) {
                List<ProjectWorkflowDTO> projectWorkflows = projectWorkflowFacade.getProjectWorkflows(projectDTO.id());

                assertThat(projectWorkflows.size()).isEqualTo(10);
            }

            List<ProjectWorkflowDTO> workspaceProjectWorkflows =
                projectFacade.getWorkspaceProjectWorkflows(workspace.getId());

            assertThat(workspaceProjectWorkflows.size()).isEqualTo(70);

            ProjectDTO firstWorkspaceProject = workspaceProjects.getFirst();

            projectFacade.deleteProject(firstWorkspaceProject.id());

            workspaceProjectWorkflows = projectFacade.getWorkspaceProjectWorkflows(workspace.getId());

            assertThat(workspaceProjectWorkflows.size()).isEqualTo(60);

            List<ProjectDTO> remainingWorkspaceProjects = workspaceProjects.subList(1, workspaceProjects.size());

            for (ProjectDTO workspaceProject : remainingWorkspaceProjects) {
                projectFacade.deleteProject(workspaceProject.id());
            }
        }

        allWorkflows = workflowRepository.findAll();

        assertThat(allWorkflows.size()).isEqualTo(initialWorkflowsCount);

    }

    private int countExportedWorkflows(byte[] exportedData) {
        int count = 0;

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(exportedData))) {
            ZipEntry zipEntry;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                String name = zipEntry.getName();

                if (name.startsWith("workflow-")) {
                    count++;
                }
            }
        } catch (IOException ioException) {
            Assertions.fail("Failed to read exported ZIP file", ioException);
        }

        return count;
    }

    private List<String> getProjectVersionWorkflowIds(long projectId, int projectVersion) {
        return projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectId, projectVersion)
            .stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();
    }

    private void createTestProjectWorkflows(int workspaceCount, int projectCount, int workflowCount) {
        for (int i = 0; i < workspaceCount; i++) {
            Workspace testWorkspace = workspaceRepository.save(new Workspace("test_workspace_" + i));
            for (int j = 0; j < projectCount; j++) {
                Project project = new Project();

                project.setName("test_project_" + j);

                project.setWorkspaceId(testWorkspace.getId());

                project = projectRepository.save(project);

                for (int k = 0; k < workflowCount; k++) {
                    String workflowLabel = "test_workflow_label_" + k;
                    Workflow workflow =
                        new Workflow("{\"label\":\"" + workflowLabel + "\",\"tasks\":[]}", Workflow.Format.JSON);

                    workflow.setNew(true);

                    workflow = workflowRepository.save(workflow);

                    ProjectWorkflow projectWorkflow = new ProjectWorkflow(
                        project.getId(), project.getLastProjectVersion(), workflow.getId(), UUID.randomUUID());

                    projectWorkflowRepository.save(projectWorkflow);
                }
            }
        }
    }

    @Test
    public void testGetSharedProject() {
        byte[] projectZip;

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            zipOutputStream.putNextEntry(new ZipEntry("template.json"));
            String templateJson = "{\"description\":\"Shared description\",\"projectVersion\":1}";
            zipOutputStream.write(templateJson.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("project.json"));
            String projectJson = "{\"name\":\"Imported Project\",\"description\":\"Test imported project\"}";
            zipOutputStream.write(projectJson.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("workflow-test.json"));
            String wfJson = "\"{\\\"tasks\\\":[]}\"";
            zipOutputStream.write(wfJson.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();
            zipOutputStream.finish();

            projectZip = byteArrayOutputStream.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        FileEntry templateFileEntry = new FileEntry(
            "project.zip", "zip", "application/zip", "http://localhost/shared/project.zip");

        SharedTemplate sharedTemplate = new SharedTemplate();
        sharedTemplate.setTemplate(templateFileEntry);

        when(sharedTemplateFileStorage.getInputStream(any(FileEntry.class)))
            .thenReturn(new ByteArrayInputStream(projectZip));

        String projectUuid = "11111111-2222-3333-4444-555555555555";

        when(sharedTemplateService.fetchSharedTemplate(UUID.fromString(projectUuid)))
            .thenReturn(Optional.of(sharedTemplate));

        com.bytechef.automation.configuration.dto.SharedProjectDTO sharedProjectDTO =
            projectFacade.getSharedProject(projectUuid);

        assertThat(sharedProjectDTO).isNotNull();
        assertThat(sharedProjectDTO.exported()).isTrue();
    }

    @Test
    public void testGetSharedProjectWithoutTemplate() {
        String projectUuid = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";

        SharedTemplate sharedTemplate = new SharedTemplate();
        sharedTemplate.setTemplate(null);

        when(sharedTemplateService.fetchSharedTemplate(UUID.fromString(projectUuid)))
            .thenReturn(Optional.of(sharedTemplate));

        com.bytechef.automation.configuration.dto.SharedProjectDTO sharedProjectDTO =
            projectFacade.getSharedProject(projectUuid);

        assertThat(sharedProjectDTO).isNotNull();
        assertThat(sharedProjectDTO.exported()).isFalse();
    }

    @Test
    public void testGetSharedProjectNotFound() {
        String projectUuid = "dc8040d8-52dc-41ed-8507-3b2cf652d3cd";

        when(sharedTemplateService.fetchSharedTemplate(UUID.fromString(projectUuid)))
            .thenReturn(Optional.empty());

        com.bytechef.automation.configuration.dto.SharedProjectDTO sharedProjectDTO =
            projectFacade.getSharedProject(projectUuid);

        assertThat(sharedProjectDTO).isNull();
    }

    @Test
    public void testImportProjectRejectsAnEntryAboveTheUncompressedSizeLimit() throws Exception {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try (ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {
            zipOutputStream.putNextEntry(new ZipEntry("project.json"));

            zipOutputStream.write(
                "{\"name\":\"Oversized Project\",\"description\":\"\"}".getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("workflow-oversized.json"));

            zipOutputStream.write(new byte[128 * 1024]);

            zipOutputStream.closeEntry();
        }

        byte[] zipData = byteArrayOutputStream.toByteArray();

        assertThat(zipData.length).isLessThan(64 * 1024);

        ConfigurationException configurationException = Assertions.assertThrows(
            ConfigurationException.class, () -> projectFacade.importProject(zipData, workspace.getId()));

        assertThat(configurationException.getMessage()).contains("entry exceeds");
    }

    @Test
    public void testImportProject() throws Exception {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream);

        ZipEntry sharedEntry = new ZipEntry("shared.json");

        zipOutputStream.putNextEntry(sharedEntry);

        String sharedJson = "{\"name\":\"Imported Project\",\"description\":\"Test imported project\"}";

        zipOutputStream.write(sharedJson.getBytes(StandardCharsets.UTF_8));
        zipOutputStream.closeEntry();

        ZipEntry projectEntry = new ZipEntry("project.json");

        zipOutputStream.putNextEntry(projectEntry);

        String projectJson = "{\"name\":\"Imported Project\",\"description\":\"Test imported project\"}";

        zipOutputStream.write(projectJson.getBytes(StandardCharsets.UTF_8));
        zipOutputStream.closeEntry();

        ZipEntry workflowEntry = new ZipEntry("workflow-test.json");

        zipOutputStream.putNextEntry(workflowEntry);

        String workflowJson = "\"{\\\"tasks\\\":[]}\"";

        zipOutputStream.write(workflowJson.getBytes(StandardCharsets.UTF_8));
        zipOutputStream.closeEntry();

        zipOutputStream.finish();

        byte[] zipData = byteArrayOutputStream.toByteArray();

        long importedProjectId = projectFacade.importProject(zipData, workspace.getId());

        assertThat(importedProjectId).isGreaterThan(0);

        ProjectDTO importedProject = projectFacade.getProject(importedProjectId);

        assertThat(importedProject.name()).isEqualTo("Imported Project");
        assertThat(importedProject.description()).isEqualTo("Test imported project");

        List<ProjectWorkflowDTO> workflows = projectWorkflowFacade.getProjectWorkflows(importedProjectId);

        assertThat(workflows).hasSize(1);
    }

    @Test
    public void testImportProjectTemplatePreBuilt() {
        List<ProjectDTO> initialProjects = projectFacade.getProjects(null, null, null, null);
        int initialCount = initialProjects.size();

        byte[] projectZip;

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            zipOutputStream.putNextEntry(new ZipEntry("template.json"));
            String templateJson = "{\"description\":\"PB description\",\"projectVersion\":1}";

            zipOutputStream.write(templateJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("project.json"));

            String projectJson = "{\"name\":\"PB Project\",\"description\":\"PB imported project\"}";

            zipOutputStream.write(projectJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("workflow-test.json"));

            String workflowJson = "\"{\\\"tasks\\\":[]}\"";

            zipOutputStream.write(workflowJson.getBytes(StandardCharsets.UTF_8));

            zipOutputStream.closeEntry();
            zipOutputStream.finish();

            projectZip = byteArrayOutputStream.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        when(preBuiltTemplateService.getPrebuiltTemplateData(any(String.class)))
            .thenReturn(projectZip);

        long importedProjectId = projectFacade.importProjectTemplate("any-id", workspace.getId(), false);

        assertThat(importedProjectId).isGreaterThan(0);

        List<ProjectDTO> updatedProjects = projectFacade.getProjects(null, null, null, null);
        assertThat(updatedProjects).hasSize(initialCount + 1);
    }

    @Test
    public void testImportProjectTemplateShared() {
        List<ProjectDTO> initialProjects = projectFacade.getProjects(null, null, null, null);
        int initialCount = initialProjects.size();

        byte[] projectZip;

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            zipOutputStream.putNextEntry(new ZipEntry("template.json"));

            String templateJson = "{\"description\":\"Shared description\",\"projectVersion\":1}";

            zipOutputStream.write(templateJson.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("project.json"));

            String projectJson = "{\"name\":\"Imported Project\",\"description\":\"Test imported project\"}";

            zipOutputStream.write(projectJson.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("workflow-test.json"));

            String wfJson = "\"{\\\"tasks\\\":[]}\"";

            zipOutputStream.write(wfJson.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();
            zipOutputStream.finish();

            projectZip = byteArrayOutputStream.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        FileEntry templateFileEntry = new FileEntry(
            "project.zip", "zip", "application/zip", "http://localhost/shared/project.zip");

        SharedTemplate sharedTemplate = new SharedTemplate();
        sharedTemplate.setTemplate(templateFileEntry);

        when(sharedTemplateFileStorage.getInputStream(any(FileEntry.class)))
            .thenReturn(new ByteArrayInputStream(projectZip));

        String projectUuid = "dc8040d8-52dc-41ed-8507-3b2cf652d3cc";

        when(sharedTemplateService.getSharedTemplate(UUID.fromString(projectUuid)))
            .thenReturn(sharedTemplate);

        long importedProjectId = projectFacade.importProjectTemplate(projectUuid, workspace.getId(), true);

        assertThat(importedProjectId).isGreaterThan(0);

        List<ProjectDTO> updatedProjects = projectFacade.getProjects(null, null, null, null);

        assertThat(updatedProjects).hasSize(initialCount + 1);
    }

    @Test
    public void testImportProjectTemplateWithoutTemplateJson() {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try (ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {
            zipOutputStream.putNextEntry(new ZipEntry("project.json"));
            zipOutputStream.write("{\"name\":\"missing template\"}".getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            ZipEntry zipEntry = new ZipEntry("workflow-test.json");

            zipOutputStream.putNextEntry(zipEntry);
            zipOutputStream.write("\"{\\\"tasks\\\":[]}\"".getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();
            zipOutputStream.finish();
        } catch (Exception e) {
            Assertions.fail("Failed to create test ZIP", e);
        }

        byte[] zipData = byteArrayOutputStream.toByteArray();

        // Prepare mocks to return the crafted ZIP for a valid UUID
        FileEntry templateFileEntry = new FileEntry(
            "project_missing_files.zip", "zip", "application/zip", "http://localhost/shared/project_missing_files.zip");

        SharedTemplate sharedTemplate = new SharedTemplate();
        sharedTemplate.setTemplate(templateFileEntry);

        when(sharedTemplateFileStorage.getInputStream(any(FileEntry.class)))
            .thenReturn(new ByteArrayInputStream(zipData));

        String projectUuid = "11111111-2222-3333-4444-555555555556";

        when(sharedTemplateService.getSharedTemplate(UUID.fromString(projectUuid)))
            .thenReturn(sharedTemplate);

        RuntimeException exception = Assertions.assertThrows(
            RuntimeException.class, () -> projectFacade.getProjectTemplate(projectUuid, true));

        assertThat(exception.getMessage()).contains("The template.json entry is missing");
    }

    @Test
    public void testPublishProjectKeepsWorkflowAuditFieldsInNextDraft() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        String publishedWorkflowId = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 1)
            .getFirst()
            .getWorkflowId();

        Instant createdDate = Instant.parse("2026-01-02T03:04:05Z");
        Instant lastModifiedDate = Instant.parse("2026-02-03T04:05:06Z");

        workflowRepository.updateAuditFields(
            publishedWorkflowId, "creator@localhost.com", createdDate, "modifier@localhost.com", lastModifiedDate);

        workflowService.refreshCache(publishedWorkflowId);

        projectFacade.publishProject(projectDTO.id(), "first", false);

        String draftWorkflowId = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 2)
            .getFirst()
            .getWorkflowId();

        assertThat(draftWorkflowId).isNotEqualTo(publishedWorkflowId);

        Workflow draftWorkflow = workflowRepository.findById(draftWorkflowId)
            .orElseThrow();

        assertThat(draftWorkflow.getCreatedBy()).isEqualTo("creator@localhost.com");
        assertThat(draftWorkflow.getCreatedDate()).isEqualTo(createdDate);
        assertThat(draftWorkflow.getLastModifiedBy()).isEqualTo("modifier@localhost.com");
        assertThat(draftWorkflow.getLastModifiedDate()).isEqualTo(lastModifiedDate);
    }

    @Test
    public void testPublishProjectWithDraftWorkflowsReturnsTheNewDraftIdsAndVersions() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 1)
            .getFirst();

        ProjectPublishResultDTO projectPublishResultDTO = projectFacade.publishProjectWithDraftWorkflows(
            projectDTO.id(), "first", false);

        ProjectWorkflow draftProjectWorkflow = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 2)
            .getFirst();

        Workflow draftWorkflow = workflowRepository.findById(draftProjectWorkflow.getWorkflowId())
            .orElseThrow();

        assertThat(draftProjectWorkflow.getWorkflowId()).isNotEqualTo(publishedProjectWorkflow.getWorkflowId());
        assertThat(projectPublishResultDTO.draftProjectVersion()).isEqualTo(2);
        assertThat(projectPublishResultDTO.draftWorkflows()).containsExactly(
            new ProjectPublishResultDTO.DraftWorkflow(
                publishedProjectWorkflow.getUuidAsString(), draftProjectWorkflow.getWorkflowId(),
                draftWorkflow.getVersion()));
    }

    @Test
    public void testOptionsReachPreListener() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        long projectId = Objects.requireNonNull(projectDTO.id());

        RecordingPublishListenerConfiguration.PUBLISH_OPTIONS.clear();

        ProjectPublishOptions projectPublishOptions = new ProjectPublishOptions(Set.of("first key", "second:key"));

        int draftProjectVersion = projectFacade.publishProject(projectId, "first", false, projectPublishOptions);

        projectFacade.publishProject(projectId, "second", false);
        projectFacade.publishProjectWithDraftWorkflows(projectId, "third", false);
        projectFacade.publishProjectWithDraftWorkflows(projectId, "fourth", false, projectPublishOptions);

        assertThat(draftProjectVersion).isEqualTo(2);
        assertThat(RecordingPublishListenerConfiguration.PUBLISH_OPTIONS.get(projectId))
            .containsExactly(
                projectPublishOptions, ProjectPublishOptions.DEFAULT, ProjectPublishOptions.DEFAULT,
                projectPublishOptions);
    }

    @Test
    public void testExistingPreListenersStillRun() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        long projectId = Objects.requireNonNull(projectDTO.id());

        RecordingPublishListenerConfiguration.PUBLISHED_PROJECT_IDS.clear();

        projectFacade.publishProject(projectId, "first", false);

        assertThat(RecordingPublishListenerConfiguration.PUBLISHED_PROJECT_IDS).containsExactly(projectId);

        projectFacade.publishProject(projectId, "second", false, new ProjectPublishOptions(Set.of("key")));

        assertThat(RecordingPublishListenerConfiguration.PUBLISHED_PROJECT_IDS).containsExactly(projectId, projectId);
    }

    @Test
    public void testCreateProjectStartsAtDraftVersionOneWithEqualDates() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        Project project = getProject(projectDTO.id());

        assertThat(project.getProjectVersions()).singleElement()
            .satisfies(projectVersion -> {
                assertThat(projectVersion.getVersion()).isEqualTo(1);
                assertThat(projectVersion.getStatus()).isEqualTo(ProjectVersion.Status.DRAFT);
            });
        assertThat(project.getLastModifiedDate()).isEqualTo(project.getCreatedDate());
    }

    @Test
    public void testAddWorkflowSetsProjectLastModifiedDateToTheWorkflowCreatedDate() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        backdateProjectLastModifiedDate(projectDTO.id());

        Workflow workflow = getWorkflow(projectFacadeInstanceHelper.addTestWorkflow(projectDTO));

        assertThat(workflow.getLastModifiedDate()).isEqualTo(workflow.getCreatedDate());
        assertThat(getProject(projectDTO.id()).getLastModifiedDate()).isEqualTo(workflow.getCreatedDate());
    }

    @Test
    public void testEditWorkflowContentKeepsProjectLastModifiedDate() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        Workflow workflow = getWorkflow(projectFacadeInstanceHelper.addTestWorkflow(projectDTO));

        backdateProjectLastModifiedDate(projectDTO.id());

        projectWorkflowFacade.updateWorkflow(
            workflow.getId(), "{\"label\": \"Test Workflow\", \"description\": \"Changed\", \"tasks\": []}",
            workflow.getVersion());

        assertThat(getProject(projectDTO.id()).getLastModifiedDate()).isEqualTo(EARLIER_DATE);
    }

    @Test
    public void testRenameWorkflowSetsProjectLastModifiedDateToTheWorkflowLastModifiedDate() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        Workflow workflow = getWorkflow(projectFacadeInstanceHelper.addTestWorkflow(projectDTO));

        backdateProjectLastModifiedDate(projectDTO.id());

        projectWorkflowFacade.updateWorkflow(
            workflow.getId(), "{\"label\": \"Renamed Workflow\", \"description\": \"Test Description\", \"tasks\": []}",
            workflow.getVersion());

        Workflow renamedWorkflow = workflowRepository.findById(workflow.getId())
            .orElseThrow();

        assertThat(renamedWorkflow.getLastModifiedDate()).isAfter(renamedWorkflow.getCreatedDate());
        assertThat(getProject(projectDTO.id()).getLastModifiedDate())
            .isEqualTo(renamedWorkflow.getLastModifiedDate());
    }

    @Test
    public void testDuplicateWorkflowSetsProjectLastModifiedDateToTheCopyCreatedDate() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        Workflow workflow = getWorkflow(projectFacadeInstanceHelper.addTestWorkflow(projectDTO));

        backdateProjectLastModifiedDate(projectDTO.id());

        String duplicatedWorkflowId = projectWorkflowFacade.duplicateWorkflow(projectDTO.id(), workflow.getId());

        Workflow duplicatedWorkflow = workflowRepository.findById(duplicatedWorkflowId)
            .orElseThrow();

        assertThat(getProject(projectDTO.id()).getLastModifiedDate()).isEqualTo(duplicatedWorkflow.getCreatedDate());
    }

    @Test
    public void testDeleteWorkflowMovesProjectLastModifiedDate() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        Workflow workflow = getWorkflow(projectFacadeInstanceHelper.addTestWorkflow(projectDTO));

        backdateProjectLastModifiedDate(projectDTO.id());

        projectWorkflowFacade.deleteWorkflow(workflow.getId());

        assertThat(getProject(projectDTO.id()).getLastModifiedDate()).isAfter(EARLIER_DATE);
    }

    @Test
    public void testUpdateProjectMovesProjectLastModifiedDate() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        backdateProjectLastModifiedDate(projectDTO.id());

        projectFacade.updateProject(
            ProjectDTO.builder()
                .id(projectDTO.id())
                .name("Renamed Project")
                .version(projectDTO.version())
                .workspaceId(workspace.getId())
                .build());

        assertThat(getProject(projectDTO.id()).getLastModifiedDate()).isAfter(EARLIER_DATE);
    }

    @Test
    public void testPublishProjectSetsProjectDatesToThePublishedDate() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        projectFacade.publishProject(projectDTO.id(), "first", false);

        Project project = getProject(projectDTO.id());

        Instant publishedDate = getPublishedDate(project, 1);

        assertThat(project.getCreatedDate()).isEqualTo(publishedDate);
        assertThat(project.getLastModifiedDate()).isEqualTo(publishedDate);
    }

    @Test
    public void testRestoreProjectVersionSetsProjectDatesFromThePublishDates() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        projectFacade.publishProject(projectDTO.id(), "first", false);
        projectFacade.publishProject(projectDTO.id(), "second", false);

        Project project = getProject(projectDTO.id());

        Instant firstPublishedDate = getPublishedDate(project, 1);
        Instant secondPublishedDate = getPublishedDate(project, 2);

        projectFacade.restoreProjectVersion(projectDTO.id(), 2);

        project = getProject(projectDTO.id());

        assertThat(project.getCreatedDate()).isEqualTo(firstPublishedDate);
        assertThat(project.getLastModifiedDate()).isEqualTo(secondPublishedDate);

        projectFacade.restoreProjectVersion(projectDTO.id(), 1);

        project = getProject(projectDTO.id());

        assertThat(project.getCreatedDate()).isEqualTo(firstPublishedDate);
        assertThat(project.getLastModifiedDate()).isEqualTo(firstPublishedDate);
    }

    @Test
    public void testRestoreProjectVersion() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(
            projectDTO, "{\"label\": \"Version 1\", \"description\": \"Test Description\", \"tasks\": []}");

        projectFacade.publishProject(projectDTO.id(), "first", false);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 1)
            .getFirst();
        ProjectWorkflow draftProjectWorkflow = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 2)
            .getFirst();

        String draftWorkflowId = draftProjectWorkflow.getWorkflowId();

        Workflow draftWorkflow = workflowRepository.findById(draftWorkflowId)
            .orElseThrow();

        projectWorkflowFacade.updateWorkflow(
            draftWorkflowId, "{\"label\": \"Version 2\", \"description\": \"Test Description\", \"tasks\": []}",
            draftWorkflow.getVersion());

        ProjectWorkflowDTO addedProjectWorkflowDTO = projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        assertThat(getProjectVersionWorkflowIds(projectDTO.id(), 2)).hasSize(2);

        projectFacade.restoreProjectVersion(projectDTO.id(), 1);

        List<ProjectWorkflow> restoredProjectWorkflows = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 2);

        assertThat(restoredProjectWorkflows).hasSize(1);

        ProjectWorkflow restoredProjectWorkflow = restoredProjectWorkflows.getFirst();

        assertThat(restoredProjectWorkflow.getId()).isEqualTo(draftProjectWorkflow.getId());
        assertThat(restoredProjectWorkflow.getUuid()).isEqualTo(publishedProjectWorkflow.getUuid());
        assertThat(restoredProjectWorkflow.getWorkflowId())
            .isNotEqualTo(publishedProjectWorkflow.getWorkflowId())
            .isNotEqualTo(draftWorkflowId);

        Workflow restoredWorkflow = workflowRepository.findById(restoredProjectWorkflow.getWorkflowId())
            .orElseThrow();

        assertThat(restoredWorkflow.getLabel()).isEqualTo("Version 1");

        assertThat(workflowRepository.findById(draftWorkflowId)).isEmpty();
        assertThat(workflowRepository.findById(addedProjectWorkflowDTO.getId())).isEmpty();
        assertThat(workflowRepository.findById(publishedProjectWorkflow.getWorkflowId())).isPresent();
        assertThat(getProjectVersionWorkflowIds(projectDTO.id(), 1))
            .containsExactly(publishedProjectWorkflow.getWorkflowId());
    }

    @Test
    public void testRestoreProjectVersionAddsWorkflowsMissingFromDraft() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        projectFacade.publishProject(projectDTO.id(), "first", false);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 1)
            .getFirst();
        ProjectWorkflow draftProjectWorkflow = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 2)
            .getFirst();

        projectWorkflowFacade.deleteWorkflow(draftProjectWorkflow.getWorkflowId());

        assertThat(getProjectVersionWorkflowIds(projectDTO.id(), 1)).hasSize(1);
        assertThat(getProjectVersionWorkflowIds(projectDTO.id(), 2)).isEmpty();

        projectFacade.restoreProjectVersion(projectDTO.id(), 1);

        List<ProjectWorkflow> restoredProjectWorkflows = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 2);

        assertThat(restoredProjectWorkflows).hasSize(1);
        assertThat(restoredProjectWorkflows.getFirst()
            .getUuid()).isEqualTo(publishedProjectWorkflow.getUuid());
    }

    @Test
    public void testRestoreProjectVersionLeavesAgentWorkflowsToContentContributors() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        addAgentWorkflow(projectDTO);

        projectFacade.publishProject(projectDTO.id(), "first", false);

        ProjectWorkflow draftAgentProjectWorkflow = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectDTO.id(), 2)
            .getFirst();

        projectWorkflowServiceImpl.delete(List.of(Objects.requireNonNull(draftAgentProjectWorkflow.getId())));

        projectFacade.restoreProjectVersion(projectDTO.id(), 1);

        assertThat(projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectDTO.id(), 2)).isEmpty();
        assertThat(RecordingDeleteListenerConfiguration.RESTORED_CONTENT)
            .contains(List.of(projectDTO.id(), 1L));
    }

    @Test
    public void testRestoreProjectVersionRejectsDraftVersion() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        assertThatThrownBy(() -> projectFacade.restoreProjectVersion(projectDTO.id(), 1))
            .isInstanceOf(ConfigurationException.class);
        assertThatThrownBy(() -> projectFacade.restoreProjectVersion(projectDTO.id(), 5))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    public void testUpdate() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        projectFacadeInstanceHelper.addTestWorkflow(projectDTO);

        assertThat(projectDTO.tags()).hasSize(3);

        assertThat(projectDTO.projectWorkflowIds()).hasSize(0);

        projectDTO = ProjectDTO.builder()
            .id(projectDTO.id())
            .name("Updated Name")
            .tags(List.of(new Tag("TAG_UPDATE")))
            .projectWorkflowIds(projectDTO.projectWorkflowIds())
            .version(projectDTO.version())
            .workspaceId(workspace.getId())
            .build();

        projectFacade.updateProject(projectDTO);

        projectDTO = projectFacade.getProject(projectDTO.id());

        assertThat(projectDTO.tags()).hasSize(1);
        assertThat(projectDTO.name()).isEqualTo("Updated Name");
    }

    private void backdateProjectLastModifiedDate(long projectId) {
        projectRepository.updateLastModified(projectId, "earlier@localhost.com", EARLIER_DATE);
    }

    private Workflow getFirstWorkflow(long projectId, int projectVersion) {
        List<ProjectWorkflow> projectWorkflows = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectId, projectVersion);

        ProjectWorkflow projectWorkflow = projectWorkflows.getFirst();

        return workflowService.getWorkflow(projectWorkflow.getWorkflowId());
    }

    private ProjectDTO getProjectDTO(long projectId) {
        return projectFacade.getProject(projectId);
    }

    private ProjectDTO getListedProjectDTO(long projectId) {
        List<ProjectDTO> projectDTOs = projectFacade.getProjects(null, null, null, null);

        return projectDTOs.stream()
            .filter(projectDTO -> projectDTO.id() == projectId)
            .findFirst()
            .orElseThrow();
    }

    private Project getProject(long projectId) {
        return projectRepository.findById(projectId)
            .orElseThrow();
    }

    private static Instant getPublishedDate(Project project, int version) {
        return project.fetchProjectVersion(version)
            .map(ProjectVersion::getPublishedDate)
            .orElseThrow();
    }

    private Workflow getWorkflow(ProjectWorkflowDTO projectWorkflowDTO) {
        return workflowRepository.findById(projectWorkflowDTO.getId())
            .orElseThrow();
    }

    @Nested
    @Import({
        MethodSecurityEnforcement.Config.class, PostgreSQLContainerConfiguration.class
    })
    class MethodSecurityEnforcement {

        private static final String BODY_REACHED = "body reached";
        private static final Set<String> GUARDED_METHOD_NAMES = Set.of(
            "createProject", "deleteProject", "deleteProjectVersion", "deleteSharedProject", "duplicateProject",
            "exportProject", "exportSharedProject", "getNonSystemProjects", "getProject", "getProjectEntity",
            "getProjectVersions", "getProjects", "getWorkspaceProjectWorkflows", "getWorkspaceProjects",
            "importProject", "importProjectTemplate", "publishProject", "publishProjectWithDraftWorkflows",
            "restoreProjectVersion", "updateProject");
        private static final String PROJECT_CREATE = "PROJECT_CREATE";
        private static final String PROJECT_DELETE = "PROJECT_DELETE";
        private static final long PROJECT_ID = 42L;
        private static final String PROJECT_PUBLISH = "PROJECT_PUBLISH";
        private static final String PROJECT_SETTINGS = "PROJECT_SETTINGS";
        private static final String PROJECT_TYPE = "Project";
        private static final String WORKFLOW_EDIT = "WORKFLOW_EDIT";
        private static final String WORKFLOW_VIEW = "WORKFLOW_VIEW";
        private static final long WORKSPACE_ID = 7L;
        private static final String WORKSPACE_TYPE = "Workspace";

        @MockitoBean
        private PermissionService permissionService;

        @MockitoBean
        private ProjectDeploymentService projectDeploymentService;

        @MockitoBean
        private ProjectService projectService;

        @BeforeEach
        void authenticateAsNonAdmin() {
            SecurityContextHolder.getContext()
                .setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                        "member", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

            when(projectDeploymentService.getAllProjectDeployments(anyLong()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectDeploymentService.getProjectDeployments(anyLong()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectService.create(any(Project.class))).thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectService.getProject(anyLong())).thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectService.getProjectVersions(anyLong())).thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectService.getProjects()).thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectService.getProjects(any(), any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectService.getWorkspaceProjectIds(anyLong())).thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectService.publishProject(anyLong(), any(), anyBoolean(), any()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectService.update(any(Project.class))).thenThrow(new IllegalStateException(BODY_REACHED));
            when(preBuiltTemplateService.getPrebuiltTemplateData(anyString()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
        }

        @AfterEach
        void clearSecurityContext() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testEveryGuardedMethodHasACase() {
            Set<String> guardedMethodNames = Arrays.stream(ProjectFacadeImpl.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(PreAuthorize.class))
                .map(Method::getName)
                .collect(Collectors.toSet());

            assertThat(guardedMethodNames).isEqualTo(GUARDED_METHOD_NAMES);

            for (Method method : ProjectFacade.class.getMethods()) {
                if (GUARDED_METHOD_NAMES.contains(method.getName())) {
                    assertThat(getImplementation(method).isAnnotationPresent(PreAuthorize.class))
                        .as("every public overload of %s must be guarded", method.getName())
                        .isTrue();
                }
            }
        }

        @Test
        void testCreateProjectDeniesWithoutTheWorkspaceCreateScope() {
            denyOnly(WORKSPACE_ID, WORKSPACE_TYPE, PROJECT_CREATE);

            assertDenied(() -> projectFacade.createProject(newProjectDTO(null)));
        }

        @Test
        void testCreateProjectAllowsWithTheWorkspaceCreateScope() {
            grant(WORKSPACE_ID, WORKSPACE_TYPE, PROJECT_CREATE);

            assertBodyReached(() -> projectFacade.createProject(newProjectDTO(null)));
        }

        @Test
        void testDeleteProjectDeniesWithoutTheDeleteScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, PROJECT_DELETE);

            assertDenied(() -> projectFacade.deleteProject(PROJECT_ID));
        }

        @Test
        void testDeleteProjectAllowsWithTheDeleteScope() {
            grant(PROJECT_ID, PROJECT_TYPE, PROJECT_DELETE);

            assertBodyReached(() -> projectFacade.deleteProject(PROJECT_ID));
        }

        @Test
        void testDeleteProjectVersionDeniesWithoutTheEditScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);

            assertDenied(() -> projectFacade.deleteProjectVersion(PROJECT_ID, 1));
        }

        @Test
        void testDeleteProjectVersionDeniesWithoutThePublishScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, PROJECT_PUBLISH);

            assertDenied(() -> projectFacade.deleteProjectVersion(PROJECT_ID, 1));
        }

        @Test
        void testDeleteProjectVersionAllowsWithTheEditAndPublishScopes() {
            grant(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);
            grant(PROJECT_ID, PROJECT_TYPE, PROJECT_PUBLISH);

            when(projectService.getPublishedProjectVersion(anyLong(), anyInt()))
                .thenThrow(new IllegalStateException(BODY_REACHED));

            assertBodyReached(() -> projectFacade.deleteProjectVersion(PROJECT_ID, 1));
        }

        @Test
        void testDeleteSharedProjectDeniesWithoutTheSettingsScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, PROJECT_SETTINGS);

            assertDenied(() -> projectFacade.deleteSharedProject(PROJECT_ID));
        }

        @Test
        void testDeleteSharedProjectAllowsWithTheSettingsScope() {
            grant(PROJECT_ID, PROJECT_TYPE, PROJECT_SETTINGS);

            assertBodyReached(() -> projectFacade.deleteSharedProject(PROJECT_ID));
        }

        @Test
        void testDuplicateProjectDeniesWhenTheCallerHoldsOnlyTheViewScope() {
            when(permissionService.hasResourceScope(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW)).thenReturn(true);
            when(permissionService.hasResourceScope(PROJECT_ID, PROJECT_TYPE, PROJECT_CREATE)).thenReturn(false);

            assertThatThrownBy(() -> projectFacade.duplicateProject(PROJECT_ID))
                .as("a member holding WORKFLOW_VIEW but not PROJECT_CREATE must not create a project by duplicating " +
                    "one")
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionService).hasResourceScope(PROJECT_ID, PROJECT_TYPE, PROJECT_CREATE);
        }

        @Test
        void testDuplicateProjectAllowsWhenTheCallerHoldsBothScopes() {
            when(permissionService.hasResourceScope(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW)).thenReturn(true);
            when(permissionService.hasResourceScope(PROJECT_ID, PROJECT_TYPE, PROJECT_CREATE)).thenReturn(true);

            assertThatThrownBy(() -> projectFacade.duplicateProject(PROJECT_ID))
                .as("a member holding both WORKFLOW_VIEW and PROJECT_CREATE must be allowed to duplicate a project")
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BODY_REACHED);

            verify(permissionService).hasResourceScope(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);
            verify(permissionService).hasResourceScope(PROJECT_ID, PROJECT_TYPE, PROJECT_CREATE);
        }

        @Test
        void testDuplicateProjectDeniesWhenTheCallerCannotReadTheSourceProject() {
            when(permissionService.hasResourceScope(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW)).thenReturn(false);
            when(permissionService.hasResourceScope(PROJECT_ID, PROJECT_TYPE, PROJECT_CREATE)).thenReturn(true);

            assertThatThrownBy(() -> projectFacade.duplicateProject(PROJECT_ID))
                .as("PROJECT_CREATE must not admit a caller who cannot read the project being copied")
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionService).hasResourceScope(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);
        }

        @Test
        void testDuplicateProjectDeniesWhenTheCallerHoldsNeitherScope() {
            assertThatThrownBy(() -> projectFacade.duplicateProject(PROJECT_ID))
                .as("a caller holding neither scope must be denied")
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testExportProjectDeniesWithoutTheViewScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);

            assertDenied(() -> projectFacade.exportProject(PROJECT_ID, null));
        }

        @Test
        void testExportProjectAllowsWithTheViewScope() {
            grant(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);

            assertBodyReached(() -> projectFacade.exportProject(PROJECT_ID, null));
        }

        @Test
        void testExportSharedProjectDeniesWithoutTheSettingsScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, PROJECT_SETTINGS);

            assertDenied(() -> projectFacade.exportSharedProject(PROJECT_ID, "description"));
        }

        @Test
        void testExportSharedProjectAllowsWithTheSettingsScope() {
            grant(PROJECT_ID, PROJECT_TYPE, PROJECT_SETTINGS);

            assertBodyReached(() -> projectFacade.exportSharedProject(PROJECT_ID, "description"));
        }

        @Test
        void testGetProjectDeniesWithoutTheViewScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);

            assertDenied(() -> projectFacade.getProject(PROJECT_ID));
        }

        @Test
        void testGetProjectAllowsWithTheViewScope() {
            grant(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);

            assertBodyReached(() -> projectFacade.getProject(PROJECT_ID));
        }

        @Test
        void testGetProjectEntityDeniesWithoutTheViewScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);

            assertDenied(() -> projectFacade.getProjectEntity(PROJECT_ID));
        }

        @Test
        void testGetProjectEntityAllowsWithTheViewScope() {
            grant(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);

            assertBodyReached(() -> projectFacade.getProjectEntity(PROJECT_ID));
        }

        @Test
        void testGetProjectVersionsDeniesWithoutTheViewScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);

            assertDenied(() -> projectFacade.getProjectVersions(PROJECT_ID));
        }

        @Test
        void testGetProjectVersionsAllowsWithTheViewScope() {
            grant(PROJECT_ID, PROJECT_TYPE, WORKFLOW_VIEW);

            assertBodyReached(() -> projectFacade.getProjectVersions(PROJECT_ID));
        }

        @Test
        void testGetNonSystemProjectsDeniesANonAdminHoldingEveryResourceScope() {
            when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);

            assertDenied(() -> projectFacade.getNonSystemProjects());

            verify(permissionService).isTenantAdmin();
        }

        @Test
        void testGetNonSystemProjectsAllowsATenantAdmin() {
            when(permissionService.isTenantAdmin()).thenReturn(true);

            assertBodyReached(() -> projectFacade.getNonSystemProjects());
        }

        @Test
        void testGetProjectsDeniesANonAdminHoldingEveryResourceScope() {
            when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);

            assertDenied(() -> projectFacade.getProjects(null, null, null, null));

            verify(permissionService).isTenantAdmin();
        }

        @Test
        void testGetProjectsAllowsATenantAdmin() {
            when(permissionService.isTenantAdmin()).thenReturn(true);

            assertBodyReached(() -> projectFacade.getProjects(null, null, null, null));
        }

        @Test
        void testGetWorkspaceProjectsDeniesWithoutTheWorkspaceViewScope() {
            denyOnly(WORKSPACE_ID, WORKSPACE_TYPE, WORKFLOW_VIEW);

            assertDenied(() -> projectFacade.getWorkspaceProjects(null, null, true, null, null, null, WORKSPACE_ID));
        }

        @Test
        void testGetWorkspaceProjectsAllowsWithTheWorkspaceViewScope() {
            grant(WORKSPACE_ID, WORKSPACE_TYPE, WORKFLOW_VIEW);

            assertBodyReached(
                () -> projectFacade.getWorkspaceProjects(null, null, true, null, null, null, WORKSPACE_ID));
        }

        @Test
        void testGetWorkspaceProjectWorkflowsDeniesWithoutTheWorkspaceViewScope() {
            denyOnly(WORKSPACE_ID, WORKSPACE_TYPE, WORKFLOW_VIEW);

            assertDenied(() -> projectFacade.getWorkspaceProjectWorkflows(WORKSPACE_ID));
        }

        @Test
        void testGetWorkspaceProjectWorkflowsAllowsWithTheWorkspaceViewScope() {
            grant(WORKSPACE_ID, WORKSPACE_TYPE, WORKFLOW_VIEW);

            assertBodyReached(() -> projectFacade.getWorkspaceProjectWorkflows(WORKSPACE_ID));
        }

        @Test
        void testImportProjectDeniesWithoutTheWorkspaceCreateScope() throws Exception {
            byte[] projectData = createProjectData();

            denyOnly(WORKSPACE_ID, WORKSPACE_TYPE, PROJECT_CREATE);

            assertDenied(() -> projectFacade.importProject(projectData, WORKSPACE_ID));
        }

        @Test
        void testImportProjectAllowsWithTheWorkspaceCreateScope() throws Exception {
            byte[] projectData = createProjectData();

            grant(WORKSPACE_ID, WORKSPACE_TYPE, PROJECT_CREATE);

            assertBodyReached(() -> projectFacade.importProject(projectData, WORKSPACE_ID));
        }

        @Test
        void testImportProjectTemplateDeniesWithoutTheWorkspaceCreateScope() {
            denyOnly(WORKSPACE_ID, WORKSPACE_TYPE, PROJECT_CREATE);

            assertDenied(() -> projectFacade.importProjectTemplate("template", WORKSPACE_ID, false));
        }

        @Test
        void testImportProjectTemplateAllowsWithTheWorkspaceCreateScope() {
            grant(WORKSPACE_ID, WORKSPACE_TYPE, PROJECT_CREATE);

            assertBodyReached(() -> projectFacade.importProjectTemplate("template", WORKSPACE_ID, false));
        }

        @Test
        void testPublishProjectDeniesWithoutTheEditScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);

            assertDenied(() -> projectFacade.publishProject(PROJECT_ID, "description", false));
        }

        @Test
        void testPublishProjectDeniesWithoutThePublishScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, PROJECT_PUBLISH);

            assertDenied(() -> projectFacade.publishProject(PROJECT_ID, "description", false));
        }

        @Test
        void testPublishProjectAllowsWithTheEditAndPublishScopes() {
            grant(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);
            grant(PROJECT_ID, PROJECT_TYPE, PROJECT_PUBLISH);

            assertBodyReached(() -> projectFacade.publishProject(PROJECT_ID, "description", false));
        }

        @Test
        void testPublishProjectWithOptionsRequiresTheEditAndThePublishScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);

            assertDenied(
                () -> projectFacade.publishProject(PROJECT_ID, "description", false, ProjectPublishOptions.DEFAULT));

            denyOnly(PROJECT_ID, PROJECT_TYPE, PROJECT_PUBLISH);

            assertDenied(
                () -> projectFacade.publishProject(PROJECT_ID, "description", false, ProjectPublishOptions.DEFAULT));

            grant(PROJECT_ID, PROJECT_TYPE, PROJECT_PUBLISH);

            assertBodyReached(
                () -> projectFacade.publishProject(PROJECT_ID, "description", false, ProjectPublishOptions.DEFAULT));
        }

        @Test
        void testPublishProjectWithDraftWorkflowsDeniesWithoutTheEditScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);

            assertDenied(() -> projectFacade.publishProjectWithDraftWorkflows(PROJECT_ID, "description", false));
            assertDenied(
                () -> projectFacade.publishProjectWithDraftWorkflows(
                    PROJECT_ID, "description", false, ProjectPublishOptions.DEFAULT));
        }

        @Test
        void testPublishProjectWithDraftWorkflowsDeniesWithoutThePublishScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, PROJECT_PUBLISH);

            assertDenied(() -> projectFacade.publishProjectWithDraftWorkflows(PROJECT_ID, "description", false));
            assertDenied(
                () -> projectFacade.publishProjectWithDraftWorkflows(
                    PROJECT_ID, "description", false, ProjectPublishOptions.DEFAULT));
        }

        @Test
        void testPublishProjectWithDraftWorkflowsAllowsWithTheEditAndPublishScopes() {
            grant(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);
            grant(PROJECT_ID, PROJECT_TYPE, PROJECT_PUBLISH);

            assertBodyReached(() -> projectFacade.publishProjectWithDraftWorkflows(PROJECT_ID, "description", false));
            assertBodyReached(
                () -> projectFacade.publishProjectWithDraftWorkflows(
                    PROJECT_ID, "description", false, ProjectPublishOptions.DEFAULT));
        }

        @Test
        void testRestoreProjectVersionDeniesWithoutTheEditScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);

            assertDenied(() -> projectFacade.restoreProjectVersion(PROJECT_ID, 1));
        }

        @Test
        void testRestoreProjectVersionAllowsWithTheEditScope() {
            grant(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);

            assertBodyReached(() -> projectFacade.restoreProjectVersion(PROJECT_ID, 1));
        }

        @Test
        void testUpdateProjectDeniesWithoutTheEditScope() {
            denyOnly(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);

            assertDenied(() -> projectFacade.updateProject(newProjectDTO(PROJECT_ID)));
        }

        @Test
        void testUpdateProjectAllowsWithTheEditScope() {
            grant(PROJECT_ID, PROJECT_TYPE, WORKFLOW_EDIT);

            assertBodyReached(() -> projectFacade.updateProject(newProjectDTO(PROJECT_ID)));
        }

        private void assertBodyReached(ThrowingCallable call) {
            assertThatThrownBy(call)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BODY_REACHED);
        }

        private void assertDenied(ThrowingCallable call) {
            assertThatThrownBy(call).isInstanceOf(AccessDeniedException.class);
        }

        private byte[] createProjectData() throws Exception {
            try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
                try (ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {
                    zipOutputStream.putNextEntry(new ZipEntry("project.json"));
                    zipOutputStream.write("{\"name\":\"imported\"}".getBytes(StandardCharsets.UTF_8));
                    zipOutputStream.closeEntry();

                    zipOutputStream.putNextEntry(new ZipEntry("workflow-1.json"));
                    zipOutputStream.write("\"{}\"".getBytes(StandardCharsets.UTF_8));
                    zipOutputStream.closeEntry();
                }

                return byteArrayOutputStream.toByteArray();
            }
        }

        private void denyOnly(long targetId, String targetType, String scope) {
            when(permissionService.isTenantAdmin()).thenReturn(false);
            when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);
            when(permissionService.hasResourceScope(targetId, targetType, scope)).thenReturn(false);
        }

        private Method getImplementation(Method method) {
            try {
                return ProjectFacadeImpl.class.getMethod(method.getName(), method.getParameterTypes());
            } catch (NoSuchMethodException noSuchMethodException) {
                throw new IllegalStateException(noSuchMethodException);
            }
        }

        private void grant(long targetId, String targetType, String scope) {
            when(permissionService.hasResourceScope(targetId, targetType, scope)).thenReturn(true);
        }

        private ProjectDTO newProjectDTO(Long id) {
            return ProjectDTO.builder()
                .id(id)
                .name("project")
                .workspaceId(WORKSPACE_ID)
                .build();
        }

        @EnableMethodSecurity
        static class Config {
        }
    }

    @Test
    public void testDeleteProjectInvokesDeleteListenersFirst() {
        ProjectDTO projectDTO = projectFacadeInstanceHelper.createProject(workspace.getId());

        RecordingDeleteListenerConfiguration.DELETED_PROJECT_IDS.clear();

        projectFacade.deleteProject(projectDTO.id());

        assertThat(RecordingDeleteListenerConfiguration.DELETED_PROJECT_IDS).containsExactly(projectDTO.id());
    }

    private ProjectWorkflow addAgentWorkflow(ProjectDTO projectDTO) {
        Workflow agentWorkflow = workflowService.create(
            "{\"label\":\"agent\",\"tasks\":[]}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

        Project project = projectRepository.findById(Objects.requireNonNull(projectDTO.id()))
            .orElseThrow();

        return projectWorkflowServiceImpl.addWorkflow(
            project.getId(), project.getLastProjectVersion(), agentWorkflow.getId(), ProjectWorkflowType.AI_AGENT);
    }

    private ProjectWorkflow addDataSyncWorkflow(ProjectDTO projectDTO) {
        Workflow dataSyncWorkflow = workflowService.create(
            "{\"label\":\"data sync\",\"tasks\":[]}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

        Project project = projectRepository.findById(Objects.requireNonNull(projectDTO.id()))
            .orElseThrow();

        return projectWorkflowServiceImpl.addWorkflow(
            project.getId(), project.getLastProjectVersion(), dataSyncWorkflow.getId(),
            ProjectWorkflowType.DATA_SYNC);
    }

    @TestConfiguration
    static class RecordingDeleteListenerConfiguration {

        static final List<Long> DELETED_PROJECT_IDS = new CopyOnWriteArrayList<>();
        static final List<List<Long>> DUPLICATED_PROJECT_IDS = new CopyOnWriteArrayList<>();
        static final Map<Long, Map<String, byte[]>> IMPORTED_CONTENT = new ConcurrentHashMap<>();
        static final List<List<Long>> RESTORED_CONTENT = new CopyOnWriteArrayList<>();
        static final Set<Long> REFUSED_PROJECT_IDS = ConcurrentHashMap.newKeySet();
        static final Map<Long, List<String>> STORED_WORKFLOW_IDS = new ConcurrentHashMap<>();
        static final String CONTENT_FILE = "test-content/item.json";

        @Bean
        ProjectDeleteEventListener recordingProjectDeleteEventListener() {
            return DELETED_PROJECT_IDS::add;
        }

        @Bean
        ProjectVersionDeleteEventListener refusingProjectVersionDeleteEventListener(
            ObjectProvider<ProjectWorkflowRepository> projectWorkflowRepositoryProvider,
            ObjectProvider<WorkflowCrudRepository> workflowRepositoryProvider) {

            return (projectId, projectVersion) -> {
                if (REFUSED_PROJECT_IDS.contains(projectId)) {
                    ProjectWorkflowRepository projectWorkflowRepository = projectWorkflowRepositoryProvider.getObject();
                    WorkflowCrudRepository workflowRepository = workflowRepositoryProvider.getObject();

                    List<String> storedWorkflowIds = projectWorkflowRepository
                        .findAllByProjectIdAndProjectVersion(projectId, projectVersion)
                        .stream()
                        .map(ProjectWorkflow::getWorkflowId)
                        .filter(workflowId -> workflowRepository.findById(workflowId)
                            .isPresent())
                        .toList();

                    STORED_WORKFLOW_IDS.put(projectId, storedWorkflowIds);

                    throw new IllegalStateException("Project version v=%s is refused".formatted(projectVersion));
                }
            };
        }

        @Bean
        ProjectContentContributor recordingProjectContentContributor() {
            return new ProjectContentContributor() {

                @Override
                public String getContentDirectory() {
                    return "test-content/";
                }

                @Override
                public void onProjectDuplicated(long sourceProjectId, long duplicateProjectId) {
                    DUPLICATED_PROJECT_IDS.add(List.of(sourceProjectId, duplicateProjectId));
                }

                @Override
                public Map<String, byte[]> exportProjectContent(long projectId, int projectVersion) {
                    return Map.of(CONTENT_FILE, "{}".getBytes(StandardCharsets.UTF_8));
                }

                @Override
                public void importProjectContent(long projectId, long workspaceId, Map<String, byte[]> files) {
                    IMPORTED_CONTENT.put(projectId, files);
                }

                @Override
                public boolean isProjectContentPublishable(long projectId) {
                    return true;
                }

                @Override
                public void pullProjectContent(long projectId, Map<String, byte[]> files) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public void restoreProjectContent(long projectId, int projectVersion) {
                    RESTORED_CONTENT.add(List.of(projectId, (long) projectVersion));
                }

                @Override
                public void restoreProjectWorkflowContent(long projectId, int projectVersion, String workflowUuid) {
                    throw new UnsupportedOperationException();
                }
            };
        }
    }

    @TestConfiguration
    static class RecordingPublishListenerConfiguration {

        static final List<Long> PUBLISHED_PROJECT_IDS = new CopyOnWriteArrayList<>();
        static final Map<Long, List<ProjectPublishOptions>> PUBLISH_OPTIONS = new ConcurrentHashMap<>();

        @Bean
        ProjectPublishPreListener existingProjectPublishPreListener() {
            return PUBLISHED_PROJECT_IDS::add;
        }

        @Bean
        ProjectPublishPreListener optionsProjectPublishPreListener() {
            return new ProjectPublishPreListener() {

                @Override
                public void onBeforePublishProject(long projectId) {
                    onBeforePublishProject(projectId, ProjectPublishOptions.DEFAULT);
                }

                @Override
                public void onBeforePublishProject(long projectId, ProjectPublishOptions options) {
                    List<ProjectPublishOptions> projectPublishOptions = PUBLISH_OPTIONS.computeIfAbsent(
                        projectId, key -> new CopyOnWriteArrayList<>());

                    projectPublishOptions.add(options);
                }
            };
        }
    }
}
