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

package com.bytechef.automation.configuration.contributor;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface ProjectContentContributor {

    String getContentDirectory();

    void onProjectDuplicated(long sourceProjectId, long duplicateProjectId);

    Map<String, byte[]> exportProjectContent(long projectId, int projectVersion);

    void importProjectContent(long projectId, long workspaceId, Map<String, byte[]> files);

    default Set<Long> getProjectIdsWithDeployableContent(@Nullable Long workspaceId) {
        return Set.of();
    }

    default Set<Long> getProjectIdsWithPublishableContent(Collection<Long> projectIds) {
        return Set.of();
    }

    default boolean hasProjectVersionContent(long projectId, int projectVersion) {
        return false;
    }

    default List<String> getProjectContentPublishBlockers(long projectId) {
        return List.of();
    }

    default boolean isCodeProjectSupported() {
        return false;
    }

    boolean isProjectContentPublishable(long projectId);

    void pullProjectContent(long projectId, Map<String, byte[]> files);

    void restoreProjectContent(long projectId, int projectVersion);

    void restoreProjectWorkflowContent(long projectId, int projectVersion, String workflowUuid);
}
