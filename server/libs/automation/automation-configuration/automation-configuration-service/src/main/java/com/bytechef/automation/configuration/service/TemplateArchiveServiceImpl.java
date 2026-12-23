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

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.atlas.configuration.workflow.mapper.WorkflowReader;
import com.bytechef.atlas.configuration.workflow.mapper.WorkflowResource;
import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.TemplateArchiveDTO;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowSource;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.definition.WorkflowNodeType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
public class TemplateArchiveServiceImpl implements TemplateArchiveService {

    private static final String CODE_WORKFLOW_TYPE_PREFIX = "codeWorkflow/";

    private static final Logger log = LoggerFactory.getLogger(TemplateArchiveServiceImpl.class);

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

        return new TemplateArchiveDTO(toZip(entries), getComponentNames(List.of(workflow)), 1,
            containsCodeWorkflowOperation(workflow), false);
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

        Optional<CodeWorkflowSource> codeWorkflowSource = projectCodeWorkflowInfoSupplier == null
            ? Optional.empty()
            : projectCodeWorkflowInfoSupplier.fetchCodeWorkflowSource(projectId, projectVersion);

        codeWorkflowSource.ifPresent(source -> putCodeWorkflowEntry(entries, source));

        List<Workflow> workflows = new ArrayList<>();
        List<String> workflowUuids = new ArrayList<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            if (projectWorkflow.getType()
                .isGenerated()) {

                continue;
            }

            Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

            entries.put(getWorkflowEntryName(projectWorkflow), toJsonBytes(workflow.getDefinition()));

            workflows.add(workflow);
            workflowUuids.add(projectWorkflow.getUuidAsString());
        }

        Map<String, byte[]> contentEntries = new LinkedHashMap<>();

        for (ProjectContentContributor projectContentContributor : projectContentContributors) {
            contentEntries.putAll(projectContentContributor.exportProjectContent(projectId, projectVersion));
        }

        entries.putAll(contentEntries);

        boolean codeWorkflowSourceMissing = codeWorkflowSource.isEmpty() && workflows.stream()
            .anyMatch(TemplateArchiveServiceImpl::containsCodeWorkflowOperation);

        boolean contentOutsideCodeWorkflowSource = codeWorkflowSource.isPresent() &&
            (!contentEntries.isEmpty() ||
                projectCodeWorkflowInfoSupplier.containsWorkflowOutsideCodeWorkflowSource(
                    projectId, projectVersion, workflowUuids));

        return new TemplateArchiveDTO(
            toZip(entries), getComponentNames(workflows), workflows.size(), codeWorkflowSourceMissing,
            contentOutsideCodeWorkflowSource);
    }

    private static boolean containsCodeWorkflowOperation(Workflow workflow) {
        String definition = workflow.getDefinition();

        WorkflowResource workflowResource = new WorkflowResource(
            workflow.getId(), Map.of(), new ByteArrayResource(definition.getBytes(StandardCharsets.UTF_8)),
            workflow.getFormat());

        try {
            return containsCodeWorkflowOperation(WorkflowReader.readWorkflowMap(workflowResource));
        } catch (Exception e) {
            log.warn("Treating the unreadable workflow id={} as a code workflow", workflow.getId(), e);

            return true;
        }
    }

    private static boolean containsCodeWorkflowOperation(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            if (map.get(WorkflowConstants.TYPE) instanceof String type && type.startsWith(CODE_WORKFLOW_TYPE_PREFIX)) {
                return true;
            }

            return containsAnyCodeWorkflowOperation(map.values());
        }

        return value instanceof List<?> list && containsAnyCodeWorkflowOperation(list);
    }

    private static boolean containsAnyCodeWorkflowOperation(Collection<?> values) {
        for (Object value : values) {
            if (containsCodeWorkflowOperation(value)) {
                return true;
            }
        }

        return false;
    }

    private static List<String> getComponentNames(List<Workflow> workflows) {
        Set<String> componentNames = new TreeSet<>();

        for (Workflow workflow : workflows) {
            for (WorkflowTask workflowTask : workflow.getTasks()) {
                addComponentName(componentNames, workflowTask.getType());

                addNestedComponentNames(componentNames, workflowTask.getParameters());
            }

            for (String triggerType : getTriggerTypes(workflow)) {
                addComponentName(componentNames, triggerType);
            }
        }

        return List.copyOf(componentNames);
    }

    private static void addNestedComponentNames(Set<String> componentNames, Map<?, ?> parameters) {
        for (Object value : parameters.values()) {
            if (value instanceof List<?> list && !list.isEmpty()) {
                addNestedComponentNamesOfList(componentNames, list);
            } else if (value instanceof Map<?, ?> map && WorkflowTaskUtils.isWorkflowTaskMap(map)) {
                addNestedTaskComponentNames(componentNames, map);
            }
        }
    }

    private static void addNestedComponentNamesOfList(Set<String> componentNames, List<?> list) {
        Object firstItem = list.getFirst();

        if (firstItem instanceof Map<?, ?> map && WorkflowTaskUtils.isWorkflowTaskMap(map)) {
            list.forEach(item -> addNestedTaskComponentNames(componentNames, item));
        } else if (firstItem instanceof Map<?, ?> map && map.containsKey(WorkflowConstants.TASKS)) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> caseMap &&
                    caseMap.get(WorkflowConstants.TASKS) instanceof List<?> caseTasks) {

                    caseTasks.forEach(caseTask -> addNestedTaskComponentNames(componentNames, caseTask));
                }
            }
        } else if (firstItem instanceof List<?> firstBranch && !firstBranch.isEmpty() &&
            firstBranch.getFirst() instanceof Map<?, ?> map && WorkflowTaskUtils.isWorkflowTaskMap(map)) {

            for (Object item : list) {
                if (item instanceof List<?> branch) {
                    branch.forEach(branchTask -> addNestedTaskComponentNames(componentNames, branchTask));
                }
            }
        }
    }

    private static void addNestedTaskComponentNames(Set<String> componentNames, @Nullable Object task) {
        if (task instanceof Map<?, ?> taskMap && taskMap.get(WorkflowConstants.NAME) != null &&
            taskMap.get(WorkflowConstants.TYPE) instanceof String type) {

            addComponentName(componentNames, type);

            if (taskMap.get(WorkflowConstants.PARAMETERS) instanceof Map<?, ?> parameters) {
                addNestedComponentNames(componentNames, parameters);
            }
        }
    }

    private static List<String> getTriggerTypes(Workflow workflow) {
        Map<String, Object> extensions = workflow.getExtensions();

        List<String> triggerTypes = new ArrayList<>();

        if (extensions.get(WorkflowExtConstants.TRIGGERS) instanceof List<?> triggers) {
            for (Object trigger : triggers) {
                if (trigger instanceof Map<?, ?> triggerMap &&
                    triggerMap.get(WorkflowConstants.TYPE) instanceof String triggerType) {

                    triggerTypes.add(triggerType);
                }
            }
        }

        return triggerTypes;
    }

    private static void addComponentName(Set<String> componentNames, String type) {
        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

            if (workflowNodeType.operation() != null) {
                componentNames.add(workflowNodeType.name());
            }
        } catch (IllegalArgumentException e) {
            log.warn("Skipping the malformed component type '{}'", type, e);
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
