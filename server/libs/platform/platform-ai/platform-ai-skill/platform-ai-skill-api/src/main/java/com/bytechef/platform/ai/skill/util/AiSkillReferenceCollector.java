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

package com.bytechef.platform.ai.skill.util;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.atlas.configuration.workflow.mapper.WorkflowReader;
import com.bytechef.atlas.configuration.workflow.mapper.WorkflowResource;
import com.bytechef.platform.ai.skill.domain.AiSkillReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ByteArrayResource;

/**
 * @author Ivica Cardic
 */
public final class AiSkillReferenceCollector {

    private static final String CLAUDE_CODE = "claudeCode";
    private static final String SKILLS_TOOL = "skillsTool";

    private AiSkillReferenceCollector() {
    }

    public static List<AiSkillReference> collect(Map<String, ?> definition) {
        List<AiSkillReference> aiSkillReferences = new ArrayList<>();

        collectFromValue(definition, false, aiSkillReferences);

        return aiSkillReferences;
    }

    public static List<AiSkillReference> collect(String definition, Workflow.Format format) {
        byte[] definitionBytes = definition.getBytes(StandardCharsets.UTF_8);

        WorkflowResource workflowResource = new WorkflowResource(
            "definition", Map.of(), new ByteArrayResource(definitionBytes), format);

        try {
            return collect(WorkflowReader.readWorkflowMap(workflowResource));
        } catch (RuntimeException runtimeException) {
            throw runtimeException;
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to read the workflow definition", exception);
        }
    }

    public static boolean mayContainReferences(String definition) {
        return definition.contains(SKILLS_TOOL) || definition.contains(CLAUDE_CODE);
    }

    private static void collectFromValue(
        Object value, boolean ancestorDisabled, List<AiSkillReference> aiSkillReferences) {

        if (value instanceof List<?> list) {
            for (Object item : list) {
                collectFromValue(item, ancestorDisabled, aiSkillReferences);
            }
        } else if (value instanceof Map<?, ?> map) {
            collectFromMap(map, ancestorDisabled, aiSkillReferences);
        }
    }

    private static void collectFromMap(
        Map<?, ?> map, boolean ancestorDisabled, List<AiSkillReference> aiSkillReferences) {

        boolean disabled = ancestorDisabled ||
            (WorkflowTaskUtils.isWorkflowTaskMap(map) && Boolean.TRUE.equals(map.get(WorkflowConstants.DISABLED)));

        if (map.get(WorkflowConstants.NAME) instanceof String name && isSkillUser(map.get(WorkflowConstants.TYPE))) {
            collectFromSkillUser(map, name, disabled, aiSkillReferences);
        }

        for (Object value : map.values()) {
            collectFromValue(value, disabled, aiSkillReferences);
        }
    }

    private static boolean isSkillUser(Object type) {
        if (!(type instanceof String typeName)) {
            return false;
        }

        String[] typeParts = typeName.split("/", -1);

        if (typeParts.length != 3) {
            return false;
        }

        String componentName = typeParts[0];
        String operationName = typeParts[2];

        return (componentName.equals("aiAgentUtils") && operationName.equals(SKILLS_TOOL)) ||
            (componentName.equals(CLAUDE_CODE) && operationName.equals("chat"));
    }

    private static void collectFromSkillUser(
        Map<?, ?> map, String workflowNodeName, boolean disabled, List<AiSkillReference> aiSkillReferences) {

        if (!(map.get(WorkflowConstants.PARAMETERS) instanceof Map<?, ?> parameters) ||
            !(parameters.get("skills") instanceof List<?> skills)) {

            return;
        }

        Map<Long, Integer> pinnedVersions = getPinnedVersions(parameters);

        for (Object skill : skills) {
            Long aiSkillId = toLong(skill);

            if (aiSkillId != null) {
                aiSkillReferences.add(
                    new AiSkillReference(aiSkillId, pinnedVersions.get(aiSkillId), workflowNodeName, disabled));
            }
        }
    }

    private static Map<Long, Integer> getPinnedVersions(Map<?, ?> parameters) {
        Map<Long, Integer> pinnedVersions = new HashMap<>();

        if (parameters.get("skillVersions") instanceof List<?> skillVersions) {
            for (Object skillVersion : skillVersions) {
                if (skillVersion instanceof Map<?, ?> skillVersionMap) {
                    Long aiSkillId = toLong(skillVersionMap.get("skillId"));
                    Long version = toLong(skillVersionMap.get("version"));

                    if (aiSkillId != null && version != null) {
                        pinnedVersions.put(aiSkillId, Math.toIntExact(version));
                    }
                }
            }
        }

        return pinnedVersions;
    }

    private static @Nullable Long toLong(@Nullable Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }

        if (value instanceof String string) {
            try {
                return Long.valueOf(string.strip());
            } catch (NumberFormatException numberFormatException) {
                return null;
            }
        }

        return null;
    }
}
