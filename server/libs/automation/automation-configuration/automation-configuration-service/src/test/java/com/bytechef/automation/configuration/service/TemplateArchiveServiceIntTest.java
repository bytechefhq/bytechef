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

package com.bytechef.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.TemplateArchiveDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowSource;
import com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.category.repository.CategoryRepository;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectIntTestConfiguration.class,
    properties = {
        "bytechef.workflow.repository.jdbc.enabled=true"
    })
@Import(PostgreSQLContainerConfiguration.class)
@ProjectIntTestConfigurationSharedMocks
public class TemplateArchiveServiceIntTest {

    private static final String CONTRIBUTED_ENTRY_NAME = "test-content/item.json";

    private static final String FIRST_DEFINITION = """
        {"label":"First","triggers":[{"name":"trigger_1","type":"webhook/v1/newEvent"}],\
        "tasks":[{"name":"logger_1","type":"logger/v1/info"},{"name":"condition_1","type":"condition/v1"}]}""";

    private static final String SECOND_DEFINITION = """
        {"label":"Second","tasks":[{"name":"airtable_1","type":"airtable/v1/createRecord"},\
        {"name":"logger_1","type":"logger/v1/info"}]}""";

    private static final String MALFORMED_DEFINITION = """
        {"label":"Malformed","triggers":[{"name":"trigger_1"},{"name":"trigger_2","type":"broken"}],\
        "tasks":[{"name":"logger_1","type":"logger/v1/info"},{"name":"broken_1","type":"broken"},\
        {"name":"broken_2","type":"airtable/vX/createRecord"},\
        {"name":"branch_1","type":"branch/v1","parameters":{"cases":[{"key":"a","tasks":[{"name":"untyped_1"}]}]}},\
        {"name":"var_1","type":"var/v1/set","parameters":{"value":[{"name":"a","type":"slack/v1/send"},"b"]}}]}""";

    @Autowired
    private CategoryRepository categoryRepository;

    @MockitoBean
    private PreBuiltTemplateService preBuiltTemplateService;

    @MockitoBean
    private ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier;

    @Autowired
    private ProjectDeploymentFacadeHelper projectDeploymentFacadeHelper;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private TemplateArchiveService templateArchiveService;

    @Autowired
    private WorkflowCrudRepository workflowRepository;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long projectId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("test"));

        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectId = projectDTO.id();
    }

    @AfterEach
    void afterEach() {
        projectWorkflowRepository.deleteAll();
        projectRepository.deleteAll();

        for (Workflow workflow : workflowRepository.findAll()) {
            workflowRepository.deleteById(workflow.getId());
        }

        workspaceRepository.deleteAll();
        categoryRepository.deleteAll();
        tagRepository.deleteAll();
    }

    @Test
    void testCreateWorkflowArchiveUsesGivenVersion() throws IOException {
        projectWorkflowFacade.addWorkflow(projectId, FIRST_DEFINITION);

        projectFacade.publishProject(projectId, "v1", false);

        ProjectWorkflow draftProjectWorkflow = projectWorkflowService.getProjectWorkflows(projectId, 2)
            .getFirst();

        Workflow draftWorkflow = workflowService.getWorkflow(draftProjectWorkflow.getWorkflowId());

        workflowService.update(draftWorkflow.getId(), SECOND_DEFINITION, draftWorkflow.getVersion());

        String workflowUuid = draftProjectWorkflow.getUuidAsString();

        TemplateArchiveDTO templateArchiveDTO = templateArchiveService.createWorkflowArchive(
            projectId, 1, workflowUuid, "d");

        Map<String, String> entries = readEntries(templateArchiveDTO);

        assertThat(entries).containsOnlyKeys("workflow-%s.json".formatted(workflowUuid), "template.json");
        assertThat(entries.get("workflow-%s.json".formatted(workflowUuid))).isEqualTo(FIRST_DEFINITION);
        assertThat(entries.get("template.json"))
            .contains("\"projectVersion\":1", "\"description\":\"d\"")
            .doesNotContain("featured");
        assertThat(templateArchiveDTO.componentNames()).containsExactly("logger", "webhook");
        assertThat(templateArchiveDTO.workflowCount()).isEqualTo(1);
    }

    @Test
    void testCreateWorkflowArchiveMissingWorkflowThrows() {
        String workflowUuid = String.valueOf(UUID.randomUUID());

        assertThatThrownBy(() -> templateArchiveService.createWorkflowArchive(projectId, 1, workflowUuid, "d"))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testCreateProjectArchiveEntries() throws IOException {
        projectWorkflowFacade.addWorkflow(projectId, FIRST_DEFINITION);
        projectWorkflowFacade.addWorkflow(projectId, SECOND_DEFINITION);

        List<String> workflowEntryNames = projectWorkflowService.getProjectWorkflows(projectId, 1)
            .stream()
            .map(projectWorkflow -> "workflow-%s.json".formatted(projectWorkflow.getUuidAsString()))
            .toList();

        assertThat(workflowEntryNames).hasSize(2);

        TemplateArchiveDTO templateArchiveDTO = templateArchiveService.createProjectArchive(projectId, 1, null);

        Map<String, String> entries = readEntries(templateArchiveDTO);

        assertThat(entries).containsOnlyKeys(
            "project.json", workflowEntryNames.get(0), workflowEntryNames.get(1), CONTRIBUTED_ENTRY_NAME);
        assertThat(entries.values()).contains(JsonUtils.write(FIRST_DEFINITION), JsonUtils.write(SECOND_DEFINITION));
        assertThat(templateArchiveDTO.componentNames()).containsExactly("airtable", "logger", "webhook");
        assertThat(templateArchiveDTO.workflowCount()).isEqualTo(2);

        projectFacade.publishProject(projectId, "v1", false);

        Map<String, String> describedEntries = readEntries(
            templateArchiveService.createProjectArchive(projectId, 1, "d"));

        assertThat(describedEntries).containsOnlyKeys(
            "template.json", "project.json", workflowEntryNames.get(0), workflowEntryNames.get(1),
            CONTRIBUTED_ENTRY_NAME);
        assertThat(describedEntries.get("template.json"))
            .contains("\"projectVersion\":1", "\"description\":\"d\"", "\"featured\":false");
    }

    @Test
    void testCreateProjectArchiveSkipsMalformedComponentTypes() throws IOException {
        projectWorkflowFacade.addWorkflow(projectId, MALFORMED_DEFINITION);

        TemplateArchiveDTO templateArchiveDTO = templateArchiveService.createProjectArchive(projectId, 1, null);

        assertThat(readEntries(templateArchiveDTO).values()).contains(JsonUtils.write(MALFORMED_DEFINITION));
        assertThat(templateArchiveDTO.componentNames()).containsExactly("logger", "slack", "var");
        assertThat(templateArchiveDTO.workflowCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"items\":[{\"tasks\":\"Buy milk\"}]}",
        "{\"items\":[{\"tasks\":[]},null]}",
        "{\"items\":[{\"tasks\":[\"Buy milk\",null]}]}",
        "{\"columns\":[{\"name\":\"ime\",\"type\":\"STRING\"}]}",
        "{\"branches\":[[],null]}"
    })
    void testCreateProjectArchiveIgnoresUserData(String parameters) throws IOException {
        TemplateArchiveDTO templateArchiveDTO = createArchiveOfTaskWithParameters(parameters);

        assertThat(templateArchiveDTO.componentNames()).containsExactly("var");
        assertThat(templateArchiveDTO.workflowCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"caseTrue\":[{\"name\":\"a\",\"type\":\"logger/v1/info\",\"disabled\":\"${trigger_1.x}\"}]}",
        "{\"caseTrue\":[{\"name\":\"a\",\"type\":\"logger/v1/info\",\"maxRetries\":\"abc\"}]}",
        "{\"branches\":[[{\"name\":\"a\",\"type\":\"logger/v1/info\"}],null]}",
        "{\"iteratee\":[{\"name\":\"a\",\"type\":\"logger/v1/info\"},null,\"text\"]}",
        "{\"cases\":[{\"tasks\":[{\"name\":\"b\"},null,{\"name\":\"a\",\"type\":\"logger/v1/info\"}]},null]}"
    })
    void testCreateProjectArchiveKeepsNamesBesideMalformedContent(String parameters) throws IOException {
        TemplateArchiveDTO templateArchiveDTO = createArchiveOfTaskWithParameters(parameters);

        assertThat(templateArchiveDTO.componentNames()).containsExactly("logger", "var");
        assertThat(templateArchiveDTO.workflowCount()).isEqualTo(1);
    }

    @Test
    void testCreateProjectArchiveKeepsValidSiblingsOfMalformedNestedTask() throws IOException {
        TemplateArchiveDTO templateArchiveDTO = createArchiveOfTaskWithParameters("""
            {"iteratee":[{"name":"a","type":"logger/v1/info"},{"name":"b","type":"broken"},\
            {"name":"c"},{"name":"d","type":"slack/v1/send"}]}""");

        assertThat(templateArchiveDTO.componentNames()).containsExactly("logger", "slack", "var");
    }

    @Test
    void testCreateProjectArchiveCollectsNestedComponentNames() throws IOException {
        TemplateArchiveDTO templateArchiveDTO = createArchiveOfTaskWithParameters("""
            {"caseTrue":[{"name":"a","type":"condition/v1","parameters":{"caseFalse":\
            [{"name":"b","type":"airtable/v1/createRecord"}]}}],\
            "cases":[{"key":"x","tasks":[{"name":"c","type":"discord/v1/send"}]}],\
            "branches":[[{"name":"d","type":"github/v1/createIssue"}],[{"name":"e","type":"hubspot/v1/get"}]],\
            "iteratee":{"name":"f","type":"loop/v1","parameters":{"iteratee":\
            [{"name":"g","type":"jira/v1/createIssue"}]}}}""");

        assertThat(templateArchiveDTO.componentNames())
            .containsExactly("airtable", "discord", "github", "hubspot", "jira", "var");
    }

    private TemplateArchiveDTO createArchiveOfTaskWithParameters(String parameters) {
        projectWorkflowFacade.addWorkflow(projectId, """
            {"label":"Nested","tasks":[{"name":"var_1","type":"var/v1/set","parameters":%s}]}"""
            .formatted(parameters));

        return templateArchiveService.createProjectArchive(projectId, 1, null);
    }

    @Test
    void testCreateProjectArchiveUsesTheCodeWorkflowSourceOfTheGivenVersion() throws IOException {
        projectFacade.publishProject(projectId, "v1", false);

        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowSource(projectId))
            .thenReturn(Optional.of(new CodeWorkflowSource("JAVASCRIPT", "newest")));
        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowSource(projectId, 1))
            .thenReturn(Optional.of(new CodeWorkflowSource("JAVASCRIPT", "first")));
        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowSource(projectId, 2))
            .thenReturn(Optional.of(new CodeWorkflowSource("JAVASCRIPT", "second")));

        assertThat(readEntries(templateArchiveService.createProjectArchive(projectId, 1, null)))
            .containsEntry("code-workflow.JAVASCRIPT", "first");
        assertThat(readEntries(templateArchiveService.createProjectArchive(projectId, 2, null)))
            .containsEntry("code-workflow.JAVASCRIPT", "second");
        assertThat(readEntries(templateArchiveService.createSharedProjectArchive(projectId, 2, null)))
            .containsEntry("code-workflow.JAVASCRIPT", "second");
    }

    @Test
    void testCreateProjectArchiveTellsWhetherItHasContentOutsideTheCodeWorkflowSource() throws IOException {
        TemplateArchiveDTO ordinaryTemplateArchiveDTO = templateArchiveService.createProjectArchive(
            projectId, 1, null);

        assertThat(readEntries(ordinaryTemplateArchiveDTO)).containsKey(CONTRIBUTED_ENTRY_NAME);
        assertThat(ordinaryTemplateArchiveDTO.contentOutsideCodeWorkflowSource()).isFalse();

        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowSource(projectId, 1))
            .thenReturn(Optional.of(new CodeWorkflowSource("JAVASCRIPT", "source")));

        TemplateArchiveDTO codeTemplateArchiveDTO = templateArchiveService.createProjectArchive(projectId, 1, null);

        assertThat(readEntries(codeTemplateArchiveDTO))
            .containsKeys(CONTRIBUTED_ENTRY_NAME, "code-workflow.JAVASCRIPT");
        assertThat(codeTemplateArchiveDTO.contentOutsideCodeWorkflowSource()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"parameters\":{\"branches\":[[],[$task]]}}",
        "{\"parameters\":{\"branches\":[null,[\"text\",null,$task]]}}",
        "{\"parameters\":{\"tasks\":[$task]}}",
        "{\"parameters\":{\"tasks\":[null,{\"name\":\"a\"},$task]}}",
        "{\"parameters\":{\"cases\":[{\"key\":\"a\"},{\"key\":\"b\",\"tasks\":[$task]}]}}",
        "{\"parameters\":{\"iteratee\":{\"pre\":[$task]}}}",
        "{\"pre\":[$task]}",
        "{\"post\":[$task]}",
        "{\"finalize\":[$task]}"
    })
    void testArchiveFindsCodeWorkflowTaskAnywhere(String properties) {
        String workflowUuid = addWorkflowWithTaskProperties(
            properties.replace("$task", "{\"name\":\"perform_1\",\"type\":\"codeWorkflow/v1/perform\"}"));

        assertThat(isCodeWorkflowSourceMissing()).isTrue();

        TemplateArchiveDTO workflowTemplateArchiveDTO = templateArchiveService.createWorkflowArchive(
            projectId, 1, workflowUuid, null);

        assertThat(workflowTemplateArchiveDTO.codeWorkflowSourceMissing()).isTrue();

        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowSource(projectId, 1))
            .thenReturn(Optional.of(new CodeWorkflowSource("JAVASCRIPT", "source")));

        assertThat(isCodeWorkflowSourceMissing()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}",
        "{\"parameters\":{\"type\":null,\"items\":[[],{\"type\":5},{\"type\":[\"a\"]},{\"type\":\"\"}]}}",
        "{\"parameters\":{\"items\":[{\"type\":\"codeWorkflowOther/v1/perform\"}]}}",
        "{\"parameters\":{\"text\":\"codeWorkflow/v1/perform\"}}"
    })
    void testArchiveOfWorkflowWithoutCodeWorkflowTask(String properties) {
        String workflowUuid = addWorkflowWithTaskProperties(properties);

        assertThat(isCodeWorkflowSourceMissing()).isFalse();

        TemplateArchiveDTO workflowTemplateArchiveDTO = templateArchiveService.createWorkflowArchive(
            projectId, 1, workflowUuid, null);

        assertThat(workflowTemplateArchiveDTO.codeWorkflowSourceMissing()).isFalse();
    }

    private String addWorkflowWithTaskProperties(String properties) {
        Map<String, Object> task = new LinkedHashMap<>(JsonUtils.readMap(properties));

        task.put("name", "var_1");
        task.put("type", "var/v1/set");

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            projectId, JsonUtils.write(Map.of("label", "Code", "tasks", List.of(task))));

        return projectWorkflow.getUuidAsString();
    }

    private boolean isCodeWorkflowSourceMissing() {
        TemplateArchiveDTO templateArchiveDTO = templateArchiveService.createProjectArchive(projectId, 1, null);

        return templateArchiveDTO.codeWorkflowSourceMissing();
    }

    @Test
    void testCreateProjectArchiveUnknownVersionThrows() {
        assertThatThrownBy(() -> templateArchiveService.createProjectArchive(projectId, 7, null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("Project version v=7 not found");
    }

    @Test
    void testCreateSharedProjectArchiveWithoutDescriptionKeepsTemplateEntry() throws IOException {
        TemplateArchiveDTO templateArchiveDTO = templateArchiveService.createSharedProjectArchive(projectId, 1, null);

        assertThat(readEntries(templateArchiveDTO)).containsOnlyKeys(
            "template.json", "project.json", CONTRIBUTED_ENTRY_NAME);
    }

    @Test
    void testCreateProjectArchiveExportsTheContributedContentOfTheGivenVersion() throws IOException {
        projectFacade.publishProject(projectId, "v1", false);

        assertThat(readEntries(templateArchiveService.createProjectArchive(projectId, 1, null)))
            .containsEntry(CONTRIBUTED_ENTRY_NAME, "{\"projectVersion\":1}");
        assertThat(readEntries(templateArchiveService.createProjectArchive(projectId, 2, null)))
            .containsEntry(CONTRIBUTED_ENTRY_NAME, "{\"projectVersion\":2}");
        assertThat(readEntries(templateArchiveService.createSharedProjectArchive(projectId, 1, null)))
            .containsEntry(CONTRIBUTED_ENTRY_NAME, "{\"projectVersion\":1}");
    }

    private static Map<String, String> readEntries(TemplateArchiveDTO templateArchiveDTO) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(
            new ByteArrayInputStream(templateArchiveDTO.data()))) {

            ZipEntry zipEntry;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                entries.put(zipEntry.getName(), new String(zipInputStream.readAllBytes(), StandardCharsets.UTF_8));
            }
        }

        return entries;
    }
}
