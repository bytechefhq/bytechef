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

package com.bytechef.automation.configuration.tool.util;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class WorkflowPersistCaptureUtils {

    private static final String PERSISTED_WORKFLOW_CAPTURE_KEY = "bytechef.workflowEditor.persistedWorkflows";
    private static final String TARGET_WORKFLOW_ID_KEY = "bytechef.workflowEditor.targetWorkflowId";
    private static final Pattern WORKFLOW_ID_PATTERN = Pattern.compile(
        "\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b");
    private static final Pattern LEADING_WORKFLOW_ID_PATTERN = Pattern.compile(
        "^\\s*(?:target\\s+)?workflow(?:\\s*id)?\\s*[:=]?\\s*" +
            "([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\\b",
        Pattern.CASE_INSENSITIVE);

    private WorkflowPersistCaptureUtils() {
    }

    public static Map<String, Object> withCaptureHolder(Map<String, Object> forwardedContext) {
        Map<String, Object> context = new HashMap<>(forwardedContext);

        context.putIfAbsent(
            PERSISTED_WORKFLOW_CAPTURE_KEY, Collections.synchronizedList(new ArrayList<Map<String, Object>>()));

        return context;
    }

    public static Map<String, Object> withTargetWorkflowId(Map<String, Object> context, String request) {
        Set<String> workflowIds = new LinkedHashSet<>();
        Matcher matcher = WORKFLOW_ID_PATTERN.matcher(request);

        while (matcher.find()) {
            workflowIds.add(matcher.group());
        }

        Matcher leadingWorkflowIdMatcher = LEADING_WORKFLOW_ID_PATTERN.matcher(request);

        if (workflowIds.size() == 1 && leadingWorkflowIdMatcher.find()) {
            context.put(TARGET_WORKFLOW_ID_KEY, leadingWorkflowIdMatcher.group(1));
        }

        return context;
    }

    public static @Nullable String fetchTargetWorkflowId(Map<String, Object> context) {
        return context.get(TARGET_WORKFLOW_ID_KEY) instanceof String workflowId ? workflowId : null;
    }

    public static @Nullable String fetchLastWorkflowId(Map<String, Object> context) {
        Object holder = context.get(PERSISTED_WORKFLOW_CAPTURE_KEY);

        if (!(holder instanceof List<?> captures)) {
            return null;
        }

        synchronized (captures) {
            if (captures.isEmpty() || !(captures.getLast() instanceof Map<?, ?> entry)) {
                return null;
            }

            return entry.get("workflowId") instanceof String workflowId ? workflowId : null;
        }
    }

    public static boolean isUpdated(Map<String, Object> context, String workflowId) {
        Object holder = context.get(PERSISTED_WORKFLOW_CAPTURE_KEY);

        if (!(holder instanceof List<?> captures)) {
            return false;
        }

        synchronized (captures) {
            for (Object capture : captures) {
                if (capture instanceof Map<?, ?> entry && workflowId.equals(entry.get("workflowId")) &&
                    Boolean.FALSE.equals(entry.get("created"))) {

                    return true;
                }
            }
        }

        return false;
    }

    public static List<String> getCapturedWorkflowIds(Map<String, Object> context) {
        Object holder = context.get(PERSISTED_WORKFLOW_CAPTURE_KEY);

        if (!(holder instanceof List<?> captures)) {
            return List.of();
        }

        Set<String> workflowIds = new LinkedHashSet<>();

        synchronized (captures) {
            for (Object capture : captures) {
                if (capture instanceof Map<?, ?> entry && entry.get("workflowId") instanceof String workflowId) {
                    workflowIds.add(workflowId);
                }
            }
        }

        return List.copyOf(workflowIds);
    }

    @SuppressFBWarnings(
        value = "VA_FORMAT_STRING_USES_NEWLINE",
        justification = "The trailer is LLM-facing content that must use a literal \\n, not the platform-dependent %n line separator.")
    public static @Nullable String renderTrailer(Map<String, Object> context) {
        Object holder = context.get(PERSISTED_WORKFLOW_CAPTURE_KEY);

        if (!(holder instanceof List<?> captures) || captures.isEmpty()) {
            return null;
        }

        Object last = captures.get(captures.size() - 1);

        if (!(last instanceof Map<?, ?> entry)) {
            return null;
        }

        Object workflowId = entry.get("workflowId");
        Object projectId = entry.get("projectId");
        Object projectWorkflowId = entry.get("projectWorkflowId");
        Object name = entry.get("name");

        if (workflowId == null || projectId == null || projectWorkflowId == null) {
            return null;
        }

        return """

            ---
            [WORKFLOW PERSISTED — authoritative identifiers. Use these EXACT values; do NOT infer, reformat, or \
            transpose them.] The workflow was saved. Use these exact ids: type="WORKFLOW", workflowId="%s", \
            projectId=%s, projectWorkflowId=%s, name="%s".""".formatted(
            workflowId, projectId, projectWorkflowId, name == null ? "" : name);
    }
}
