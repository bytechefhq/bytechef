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

import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
public class WorkflowViewerShaper {

    private static final Logger log = LoggerFactory.getLogger(WorkflowViewerShaper.class);

    private static final String DEFINITION = "definition";

    private final ObjectProvider<ProjectWorkflowFacade> projectWorkflowFacadeProvider;

    @SuppressFBWarnings("EI")
    public WorkflowViewerShaper(ObjectProvider<ProjectWorkflowFacade> projectWorkflowFacadeProvider) {
        this.projectWorkflowFacadeProvider = projectWorkflowFacadeProvider;
    }

    public @Nullable Map<String, Object> shape(String resultText) {
        Map<String, ?> result = JsonUtils.readMap(resultText);

        Object definitionValue = result.get(DEFINITION);

        if (definitionValue == null && result.get("id") instanceof String workflowId) {
            definitionValue = loadDefinition(workflowId);
        }

        Map<String, ?> definition = toDefinition(definitionValue);

        if (definition == null) {
            return null;
        }

        return Map.of(DEFINITION, definition);
    }

    private @Nullable String loadDefinition(String workflowId) {
        ProjectWorkflowFacade projectWorkflowFacade = projectWorkflowFacadeProvider.getIfAvailable();

        if (projectWorkflowFacade == null) {
            return null;
        }

        try {
            ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(workflowId);

            return AgentWorkflowDefinitionUtils.getDefinitionWithoutRespondents(projectWorkflowDTO);
        } catch (RuntimeException exception) {
            log.warn("Could not load the definition of workflow {} for the workflow viewer", workflowId, exception);

            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> toDefinition(@Nullable Object definition) {
        if (definition instanceof String string && StringUtils.isNotBlank(string)) {
            return JsonUtils.readMap(string);
        }

        if (definition instanceof Map<?, ?> map) {
            return (Map<String, ?>) map;
        }

        return null;
    }
}
