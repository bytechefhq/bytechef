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

package com.bytechef.automation.datasync.contributor;

import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.datasync.service.DataSyncService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class DataSyncProjectContentContributor implements ProjectContentContributor {

    static final String CONTENT_DIRECTORY = "data-syncs/";

    private static final String FILE_EXTENSION = ".json";

    private final DataSyncFacade dataSyncFacade;
    private final DataSyncService dataSyncService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public DataSyncProjectContentContributor(
        @Lazy DataSyncFacade dataSyncFacade, @Lazy DataSyncService dataSyncService,
        @Lazy ProjectService projectService, @Lazy ProjectWorkflowService projectWorkflowService) {

        this.dataSyncFacade = dataSyncFacade;
        this.dataSyncService = dataSyncService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public String getContentDirectory() {
        return CONTENT_DIRECTORY;
    }

    @Override
    public Set<String> getImportWorkspaceScopes() {
        return Set.of("DATA_SYNC_CREATE", "WORKFLOW_CREATE");
    }

    @Override
    public void onProjectDuplicated(long sourceProjectId, long duplicateProjectId) {
        List<DataSync> sourceDataSyncs = dataSyncService.getProjectDataSyncs(sourceProjectId);

        if (sourceDataSyncs.isEmpty()) {
            return;
        }

        dataSyncFacade.copyProjectDataSyncs(sourceProjectId, duplicateProjectId, getWorkspaceId(duplicateProjectId));
    }

    @Override
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public Map<String, byte[]> exportProjectContent(long projectId, int projectVersion) {
        Map<String, byte[]> files = new LinkedHashMap<>();

        for (DataSync dataSync : dataSyncService.getProjectDataSyncs(projectId)) {
            String json = dataSyncFacade.exportDataSync(dataSync.getId());

            files.put(CONTENT_DIRECTORY + dataSync.getName() + FILE_EXTENSION, json.getBytes(StandardCharsets.UTF_8));
        }

        return files;
    }

    @Override
    public void importProjectContent(long projectId, long workspaceId, Map<String, byte[]> files) {
        Map<String, String> dataSyncFiles = getDataSyncFiles(files);

        for (String json : dataSyncFiles.values()) {
            dataSyncFacade.importDataSync(workspaceId, json, projectId);
        }
    }

    @Override
    public boolean isProjectContentPublishable(long projectId) {
        return dataSyncFacade.isProjectPublishable(projectId);
    }

    @Override
    public void pullProjectContent(long projectId, Map<String, byte[]> files) {
        Map<String, String> dataSyncFiles = getDataSyncFiles(files);

        if (dataSyncFiles.isEmpty()) {
            return;
        }

        List<DataSync> unmatchedDataSyncs = new ArrayList<>(dataSyncService.getProjectDataSyncs(projectId));

        for (Map.Entry<String, String> entry : dataSyncFiles.entrySet()) {
            String json = entry.getValue();

            Optional<DataSync> matchedDataSync = findDataSync(unmatchedDataSyncs, entry.getKey(), json);

            if (matchedDataSync.isPresent()) {
                DataSync dataSync = matchedDataSync.get();

                unmatchedDataSyncs.remove(dataSync);

                dataSyncFacade.updateDataSyncFromExport(dataSync.getId(), json);
            } else {
                dataSyncFacade.importDataSync(getWorkspaceId(projectId), json, projectId);
            }
        }
    }

    @Override
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public void restoreProjectContent(long projectId, int projectVersion) {
    }

    @Override
    public void restoreProjectWorkflowContent(long projectId, int projectVersion, String workflowUuid) {
        Optional<ProjectWorkflow> projectWorkflowOptional = projectWorkflowService.fetchProjectWorkflow(
            projectId, projectVersion, workflowUuid);

        ProjectWorkflowType projectWorkflowType = projectWorkflowOptional.map(ProjectWorkflow::getType)
            .orElse(null);

        if (projectWorkflowType == ProjectWorkflowType.DATA_SYNC) {
            throw new ConfigurationException(
                "Data Sync workflow %s keeps no saved versions and cannot be restored to project version %s".formatted(
                    workflowUuid, projectVersion),
                DataSyncErrorType.VERSION_NOT_RESTORABLE);
        }
    }

    private static Optional<DataSync> findDataSync(List<DataSync> dataSyncs, String dataSyncName, String json) {
        Optional<DataSync> namedDataSync = dataSyncs.stream()
            .filter(dataSync -> Objects.equals(dataSync.getName(), dataSyncName))
            .findFirst();

        if (namedDataSync.isPresent()) {
            return namedDataSync;
        }

        Object title = readTitle(json);

        List<DataSync> titledDataSyncs = dataSyncs.stream()
            .filter(dataSync -> Objects.equals(dataSync.getTitle(), title))
            .toList();

        return titledDataSyncs.size() == 1 ? Optional.of(titledDataSyncs.getFirst()) : Optional.empty();
    }

    private static Object readTitle(String json) {
        try {
            return JsonUtils.readMap(json)
                .get("title");
        } catch (RuntimeException runtimeException) {
            return null;
        }
    }

    private static Map<String, String> getDataSyncFiles(Map<String, byte[]> files) {
        Map<String, String> dataSyncFiles = new TreeMap<>();

        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            String path = entry.getKey();

            if (!path.startsWith(CONTENT_DIRECTORY) || !path.endsWith(FILE_EXTENSION)) {
                continue;
            }

            String dataSyncName = path.substring(
                CONTENT_DIRECTORY.length(), path.length() - FILE_EXTENSION.length());

            if (dataSyncName.isEmpty() || dataSyncName.contains("/")) {
                continue;
            }

            dataSyncFiles.put(dataSyncName, new String(entry.getValue(), StandardCharsets.UTF_8));
        }

        return dataSyncFiles;
    }

    private long getWorkspaceId(long projectId) {
        Project project = projectService.getProject(projectId);

        return Objects.requireNonNull(project.getWorkspaceId(), "workspaceId");
    }
}
