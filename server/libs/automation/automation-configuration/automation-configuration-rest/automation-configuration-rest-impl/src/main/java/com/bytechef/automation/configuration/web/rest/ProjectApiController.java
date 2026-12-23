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

package com.bytechef.automation.configuration.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.web.rest.model.ProjectModel;
import com.bytechef.automation.configuration.web.rest.model.ProjectStatusModel;
import com.bytechef.automation.configuration.web.rest.model.ProjectVersionModel;
import com.bytechef.automation.configuration.web.rest.model.PublishProjectRequestModel;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.apache.commons.lang3.Validate;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * @author Ivica Cardic
 */
@RestController("com.bytechef.automation.configuration.web.rest.ProjectApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/internal")
@ConditionalOnCoordinator
public class ProjectApiController implements ProjectApi {

    private final ConversionService conversionService;
    private final ProjectFacade projectFacade;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI2")
    public ProjectApiController(
        ConversionService conversionService, ProjectFacade projectFacade, ProjectService projectService) {

        this.conversionService = conversionService;
        this.projectFacade = projectFacade;
        this.projectService = projectService;
    }

    @Override
    public ResponseEntity<Long> createProject(ProjectModel projectModel) {
        return ResponseEntity.ok(
            projectFacade.createProject(
                Validate.notNull(conversionService.convert(projectModel, ProjectDTO.class), "projectDTO")));
    }

    @Override
    public ResponseEntity<Void> deleteProject(Long id) {
        projectFacade.deleteProject(id);

        return ResponseEntity.ok()
            .build();
    }

    @Override
    public ResponseEntity<Void> deleteProjectVersion(Long id, Integer projectVersion) {
        projectFacade.deleteProjectVersion(id, projectVersion);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<ProjectModel> duplicateProject(Long id) {
        return ResponseEntity.ok(conversionService.convert(projectFacade.duplicateProject(id), ProjectModel.class));
    }

    @Override
    @ResponseBody
    public ResponseEntity<Resource> exportProject(@PathVariable("id") Long id, Integer projectVersion) {
        byte[] projectData = projectFacade.exportProject(id, projectVersion);
        Project project = projectService.getProject(id);

        int exportedProjectVersion = projectVersion == null ? project.getLastProjectVersion() : projectVersion;

        return ResponseEntity.ok()
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + project.getName() + "_v" + exportedProjectVersion + ".zip" + "\"")
            .body(new org.springframework.core.io.ByteArrayResource(projectData));
    }

    @Override
    public ResponseEntity<ProjectModel> getProject(Long id) {
        return ResponseEntity.ok(conversionService.convert(projectFacade.getProject(id), ProjectModel.class));
    }

    @Override
    public ResponseEntity<List<ProjectVersionModel>> getProjectVersions(Long id) {
        return ResponseEntity.ok(
            projectFacade.getProjectVersions(id)
                .stream()
                .map(projectVersion -> conversionService.convert(projectVersion, ProjectVersionModel.class))
                .toList());
    }

    @Override
    public ResponseEntity<List<ProjectModel>> getWorkspaceProjects(
        Long id, Boolean apiCollections, Long categoryId, Boolean includeAllFields, Boolean projectDeployments,
        ProjectStatusModel status, Long tagId) {

        return ResponseEntity.ok(
            projectFacade
                .getWorkspaceProjects(
                    apiCollections, categoryId, includeAllFields == null || includeAllFields, projectDeployments,
                    status == null ? null : Status.valueOf(status.name()), tagId, id)
                .stream()
                .map(project -> conversionService.convert(project, ProjectModel.class))
                .toList());
    }

    @Override
    public ResponseEntity<Long> importProject(
        @PathVariable("workspaceId") Long workspaceId, @RequestParam("file") MultipartFile file) {

        byte[] projectData;

        try {
            projectData = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read the project file", e);
        }

        return ResponseEntity.ok(projectFacade.importProject(projectData, workspaceId));
    }

    @Override
    public ResponseEntity<Void> publishProject(Long id, PublishProjectRequestModel publishProjectRequestModel) {
        PublishProjectRequestModel requestModel = publishProjectRequestModel == null
            ? new PublishProjectRequestModel() : publishProjectRequestModel;

        projectFacade.publishProject(
            id, requestModel.getDescription(), true,
            ProjectPublishOptions.of(
                requestModel.getAcknowledgedContentKeys(), requestModel.getAcknowledgedUnreadKeys()));

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> restoreProjectVersion(Long id, Integer projectVersion) {
        projectFacade.restoreProjectVersion(id, projectVersion);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> updateProject(Long id, ProjectModel projectModel) {
        projectFacade.updateProject(
            Validate.notNull(conversionService.convert(projectModel.id(id), ProjectDTO.class), "projectDTO"));

        return ResponseEntity.noContent()
            .build();
    }
}
