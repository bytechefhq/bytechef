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

package com.bytechef.automation.configuration.util;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AgentApprovalUtils {

    private static final String APPROVAL_TOOL_GATE = "aiAgentUtils/v1/approvalToolGate";
    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final List<String> MCP_PERMISSION_KEYS = List.of(
        "knownReadOnlyTools", "readOnlyToolsPermission", "toolFilterType", "toolPermissions", "writeToolsPermission");
    private static final String MCP_TOOLS = "mcpClient/v1/mcpTools";
    private static final String NAME = "name";
    private static final String PARAMETERS = "parameters";
    private static final String REQUEST_APPROVAL = "approval/v1/requestApproval";
    private static final String TYPE = "type";

    private AgentApprovalUtils() {
    }

    public static boolean isLoosened(String definition, String newDefinition) {
        AgentApprovals approvals = readApprovals(definition);
        AgentApprovals newApprovals = readApprovals(newDefinition);

        if (!hasRespondents(approvals)) {
            return false;
        }

        return !hasRespondents(newApprovals) || hasMoreRespondents(approvals, newApprovals)
            || hasFewerApprovals(approvals, newApprovals);
    }

    private static boolean hasRespondents(AgentApprovals approvals) {
        List<Map<?, ?>> approvalParameters = approvals.approvalParameters;

        return approvalParameters.stream()
            .anyMatch(parameters -> parameters.containsKey(Respondents.RESPONDENTS));
    }

    private static boolean hasMoreRespondents(AgentApprovals approvals, AgentApprovals newApprovals) {
        List<Respondent> respondents = new ArrayList<>();

        for (Map<?, ?> parameters : approvals.approvalParameters) {
            Optional<List<Respondent>> respondentsOptional = fetchRespondents(parameters);

            if (respondentsOptional.isEmpty()) {
                return true;
            }

            respondents.addAll(respondentsOptional.get());
        }

        for (Map<?, ?> parameters : newApprovals.approvalParameters) {
            Optional<List<Respondent>> respondentsOptional = fetchRespondents(parameters);

            if (respondentsOptional.isEmpty()) {
                return true;
            }

            for (Respondent respondent : respondentsOptional.get()) {
                if (!Respondents.matches(respondents, respondent.place(), respondent.id())) {
                    return true;
                }
            }
        }

        return false;
    }

    private static Optional<List<Respondent>> fetchRespondents(Map<?, ?> parameters) {
        try {
            return Respondents.fromContinueParameters(parameters);
        } catch (IllegalArgumentException illegalArgumentException) {
            return Optional.empty();
        }
    }

    private static boolean hasFewerApprovals(AgentApprovals approvals, AgentApprovals newApprovals) {
        if (approvals.requestApproval && !newApprovals.requestApproval) {
            return true;
        }

        for (Map.Entry<String, String> entry : approvals.gatedTools.entrySet()) {
            String type = entry.getValue();

            if (newApprovals.openTools.containsKey(entry.getKey())) {
                return true;
            }

            if (countTools(newApprovals.gatedTools, type) < countTools(approvals.gatedTools, type) &&
                countTools(newApprovals.openTools, type) > countTools(approvals.openTools, type)) {

                return true;
            }
        }

        for (Map.Entry<String, Map<String, Object>> entry : approvals.mcpPermissions.entrySet()) {
            Map<String, Object> newPermissions = newApprovals.mcpPermissions.get(entry.getKey());

            if (newPermissions != null && !newPermissions.equals(entry.getValue())) {
                return true;
            }
        }

        return false;
    }

    private static long countTools(Map<String, String> tools, String type) {
        return tools.values()
            .stream()
            .filter(type::equals)
            .count();
    }

    private static AgentApprovals readApprovals(String definition) {
        AgentApprovals approvals = new AgentApprovals();

        readElements(JsonUtils.readMap(definition), false, approvals);

        return approvals;
    }

    private static void readElements(@Nullable Object node, boolean gated, AgentApprovals approvals) {
        if (node instanceof Collection<?> nodes) {
            for (Object childNode : nodes) {
                readElements(childNode, gated, approvals);
            }

            return;
        }

        if (!(node instanceof Map<?, ?> element)) {
            return;
        }

        if (!(element.get(TYPE) instanceof String type) || !(element.get(NAME) instanceof String name)) {
            for (Object childNode : element.values()) {
                readElements(childNode, gated, approvals);
            }

            return;
        }

        Map<?, ?> parameters = element.get(PARAMETERS) instanceof Map<?, ?> parameterMap ? parameterMap : Map.of();

        if (APPROVAL_TOOL_GATE.equals(type) || REQUEST_APPROVAL.equals(type)) {
            approvals.approvalParameters.add(parameters);

            approvals.requestApproval |= REQUEST_APPROVAL.equals(type);
        } else if (gated) {
            approvals.gatedTools.put(name, type);
        } else {
            approvals.openTools.put(name, type);
        }

        if (MCP_TOOLS.equals(type)) {
            approvals.mcpPermissions.put(name, getMcpPermissions(parameters));
        }

        readElements(element.get(CLUSTER_ELEMENTS), gated || APPROVAL_TOOL_GATE.equals(type), approvals);
    }

    private static Map<String, Object> getMcpPermissions(Map<?, ?> parameters) {
        Map<String, Object> permissions = new HashMap<>();

        for (String key : MCP_PERMISSION_KEYS) {
            Object permission = parameters.get(key);

            if (permission instanceof Collection<?> entries) {
                Set<Object> entrySet = new HashSet<>(entries);

                permissions.put(key, entrySet);
            } else if (permission != null) {
                permissions.put(key, permission);
            }
        }

        return permissions;
    }

    private static final class AgentApprovals {

        private final List<Map<?, ?>> approvalParameters = new ArrayList<>();
        private final Map<String, String> gatedTools = new HashMap<>();
        private final Map<String, Map<String, Object>> mcpPermissions = new HashMap<>();
        private final Map<String, String> openTools = new HashMap<>();
        private boolean requestApproval;
    }
}
