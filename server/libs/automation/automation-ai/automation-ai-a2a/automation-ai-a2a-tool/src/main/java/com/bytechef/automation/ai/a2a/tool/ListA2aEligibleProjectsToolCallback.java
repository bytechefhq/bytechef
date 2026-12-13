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

package com.bytechef.automation.ai.a2a.tool;

import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class ListA2aEligibleProjectsToolCallback extends AbstractA2aServerToolCallback {

    static final String TOOL_NAME = "listA2aEligibleProjects";

    private static final String DESCRIPTION = """
        List the projects of the current workspace that can be attached to an A2A server: only projects with at
        least one published version qualify. Returns a JSON array of {projectId, name, description,
        publishedVersions}. Pick a published version, then call listA2aEligibleWorkflows to see which of its
        workflows can become skills.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {}
        }""";

    public ListA2aEligibleProjectsToolCallback(A2aServerToolSupport a2aServerToolSupport) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, a2aServerToolSupport);
    }

    @Override
    protected List<EligibleProject> execute(String toolInput, long workspaceId) {
        List<ProjectDTO> projectDTOs = a2aServerToolSupport.getWorkspaceProjects(workspaceId);

        List<EligibleProject> eligibleProjects = new ArrayList<>();

        for (ProjectDTO projectDTO : projectDTOs) {
            List<Integer> publishedVersions = getPublishedVersions(projectDTO);

            if (!publishedVersions.isEmpty()) {
                eligibleProjects.add(
                    new EligibleProject(
                        projectDTO.id(), projectDTO.name(), projectDTO.description(), publishedVersions));
            }
        }

        return eligibleProjects;
    }

    private static List<Integer> getPublishedVersions(ProjectDTO projectDTO) {
        List<ProjectVersion> projectVersions = projectDTO.projectVersions();

        if (projectVersions == null) {
            return List.of();
        }

        return projectVersions.stream()
            .filter(projectVersion -> projectVersion.getStatus() == ProjectVersion.Status.PUBLISHED)
            .map(ProjectVersion::getVersion)
            .toList();
    }

    @SuppressFBWarnings("EI")
    public record EligibleProject(
        Long projectId, String name, @Nullable String description, List<Integer> publishedVersions) {
    }
}
