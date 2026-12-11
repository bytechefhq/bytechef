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

package com.bytechef.automation.configuration.tool;

import com.bytechef.automation.configuration.tool.model.ProjectWorkflowInfo;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ProjectWorkflowMcpTools {

    private final ProjectWorkflowLifecycleTools projectWorkflowLifecycleTools;

    @SuppressFBWarnings("EI")
    public ProjectWorkflowMcpTools(ProjectWorkflowLifecycleTools projectWorkflowLifecycleTools) {
        this.projectWorkflowLifecycleTools = projectWorkflowLifecycleTools;
    }

    @Tool(
        description = "Create a new workflow in a ByteChef project. Without a definition the workflow is empty (a manual trigger and no tasks) and named by name and description. With a definition it is saved as given, named by the definition's own label and description, and validated first: if it has errors, nothing is saved and the errors are returned, so fix them and call this again with the complete definition. Returns the created workflow information including id, project id, workflow id, reference code and the validation warnings of the saved definition; fix every warning with updateWorkflow before you tell the user the workflow is ready.")
    public ProjectWorkflowInfo createProjectWorkflow(
        @ToolParam(description = "The ID of the project to add the workflow to") long projectId,
        @ToolParam(description = "The name of the workflow, used when no definition is given") String name,
        @ToolParam(
            required = false,
            description = "A short description of the workflow, used when no definition is given") @Nullable String description,
        @ToolParam(
            required = false,
            description = "The complete workflow definition in JSON format similar to " +
                ProjectWorkflowTools.DEFAULT_DEFINITION
                + ". Omit it to create an empty workflow.") @Nullable String definition,
        ToolContext toolContext) {

        if (StringUtils.isBlank(definition)) {
            return projectWorkflowLifecycleTools.createProjectWorkflow(projectId, name, description, toolContext);
        }

        return projectWorkflowLifecycleTools.createProjectWorkflowFromDefinition(projectId, definition, toolContext);
    }
}
