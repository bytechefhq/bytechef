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

import com.bytechef.automation.configuration.dto.TemplateArchiveDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface TemplateArchiveService {

    String CODE_WORKFLOW_ENTRY_PREFIX = "code-workflow.";

    TemplateArchiveDTO createProjectArchive(long projectId, int projectVersion, @Nullable String description);

    TemplateArchiveDTO createSharedProjectArchive(long projectId, int projectVersion, @Nullable String description);

    TemplateArchiveDTO createWorkflowArchive(
        long projectId, int projectVersion, String workflowUuid, @Nullable String description);

    record ProjectFile(String name, String description) {
    }

    /**
     * The template.json entry of a project template zip. {@code featured} marks a template the gallery highlights;
     * templates written before it existed leave it out, which reads as not featured.
     */
    @SuppressFBWarnings("EI")
    record ProjectTemplateFile(
        String authorName, String authorRole, String authorEmail, String authorSocialLinks, List<String> categories,
        String description, Boolean featured, Instant lastModifiedDate, Integer projectVersion) {

        public ProjectTemplateFile(String description, int projectVersion) {
            this(null, null, null, null, Collections.emptyList(), description, false, Instant.now(), projectVersion);
        }
    }

    @SuppressFBWarnings("EI")
    record WorkflowTemplateFile(
        String authorName, String authorRole, String authorEmail, String authorSocialLinks, List<String> categories,
        String description, Instant lastModifiedDate, Integer projectVersion) {

        public WorkflowTemplateFile(String description, int projectVersion) {
            this(null, null, null, null, Collections.emptyList(), description, Instant.now(), projectVersion);
        }
    }
}
