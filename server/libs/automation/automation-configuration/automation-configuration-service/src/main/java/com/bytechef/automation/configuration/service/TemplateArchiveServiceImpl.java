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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.TemplateArchiveDTO;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowSource;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.definition.WorkflowNodeType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
public class TemplateArchiveServiceImpl implements TemplateArchiveService {

    private final ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider;
    private final List<ProjectContentContributor> projectContentContributors;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public TemplateArchiveServiceImpl(
        ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider,
        List<ProjectContentContributor> projectContentContributors, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService, WorkflowService workflowService) {

        this.projectCodeWorkflowInfoSupplierProvider = projectCodeWorkflowInfoSupplierProvider;
        this.projectContentContributors = projectContentContributors;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    @Override
    public TemplateArchiveDTO createProjectArchive(
        long projectId, int projectVersion, @Nullable String description) {

        return createProjectArchive(projectId, projectVersion, description, description != null);
    }

    @Override
    public TemplateArchiveDTO createSharedProjectArchive(
        long projectId, int projectVersion, @Nullable String description) {

        return createProjectArchive(projectId, projectVersion, description, true);
    }

    @Override
    public TemplateArchiveDTO createWorkflowArchive(
        long projectId, int projectVersion, String workflowUuid, @Nullable String description) {

        ProjectWorkflow projectWorkflow = projectWorkflowService
            .fetchProjectWorkflow(projectId, projectVersion, workflowUuid)
            .orElseThrow(() -> new ConfigurationException(
                "Workflow uuid=%s not found in project version v=%s".formatted(workflowUuid, projectVersion),
                ProjectErrorType.PROJECT_VERSION_WORKFLOW_NOT_FOUND));

        Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

        Map<String, byte[]> entries = new LinkedHashMap<>();

        String definition = workflow.getDefinition();

        entries.put(
            getWorkflowEntryName(projectWorkflow), definition.getBytes(StandardCharsets.UTF_8));
        entries.put(
            "template.json", toJsonBytes(new WorkflowTemplateFile(description, projectVersion)));

        return new TemplateArchiveDTO(toZip(entries), getComponentNames(List.of(workflow)), 1);
    }

    private TemplateArchiveDTO createProjectArchive(
        long projectId, int projectVersion, @Nullable String description, boolean includeTemplateEntry) {

        Project project = projectService.getProject(projectId);

        project.fetchProjectVersion(projectVersion)
            .orElseThrow(() -> new ConfigurationException(
                "Project version v=%s not found".formatted(projectVersion),
                ProjectErrorType.PROJECT_VERSION_NOT_FOUND));

        Map<String, byte[]> entries = new LinkedHashMap<>();

        if (includeTemplateEntry) {
            entries.put("template.json", toJsonBytes(new ProjectTemplateFile(description, projectVersion)));
        }

        entries.put("project.json", toJsonBytes(new ProjectFile(project.getName(), project.getDescription())));

        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
            projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

        if (projectCodeWorkflowInfoSupplier != null) {
            projectCodeWorkflowInfoSupplier.fetchCodeWorkflowSource(projectId)
                .ifPresent(source -> putCodeWorkflowEntry(entries, source));
        }

        List<Workflow> workflows = new ArrayList<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            if (projectWorkflow.getType()
                .isGenerated()) {

                continue;
            }

            Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

            entries.put(getWorkflowEntryName(projectWorkflow), toJsonBytes(workflow.getDefinition()));

            workflows.add(workflow);
        }

        for (ProjectContentContributor projectContentContributor : projectContentContributors) {
            entries.putAll(projectContentContributor.exportProjectContent(projectId, projectVersion));
        }

        return new TemplateArchiveDTO(toZip(entries), getComponentNames(workflows), workflows.size());
    }

    private static List<String> getComponentNames(List<Workflow> workflows) {
        Set<String> componentNames = new TreeSet<>();

        for (Workflow workflow : workflows) {
            for (WorkflowTask workflowTask : workflow.getTasks(true)) {
                addComponentName(componentNames, workflowTask.getType());
            }

            for (WorkflowTrigger workflowTrigger : WorkflowTrigger.of(workflow)) {
                addComponentName(componentNames, workflowTrigger.getType());
            }
        }

        return List.copyOf(componentNames);
    }

    private static void addComponentName(Set<String> componentNames, String type) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

        if (workflowNodeType.operation() != null) {
            componentNames.add(workflowNodeType.name());
        }
    }

    private static String getWorkflowEntryName(ProjectWorkflow projectWorkflow) {
        return "workflow-%s.json".formatted(projectWorkflow.getUuid());
    }

    private static void putCodeWorkflowEntry(Map<String, byte[]> entries, CodeWorkflowSource source) {
        String code = source.source();

        entries.put(CODE_WORKFLOW_ENTRY_PREFIX + source.language(), code.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] toJsonBytes(Object value) {
        String json = JsonUtils.write(value);

        return json.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] toZip(Map<String, byte[]> entries) {
        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));

                zipOutputStream.write(entry.getValue());

                zipOutputStream.closeEntry();
            }

            zipOutputStream.finish();

            return byteArrayOutputStream.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Failed to build the template archive", e);
        }
    }
}
