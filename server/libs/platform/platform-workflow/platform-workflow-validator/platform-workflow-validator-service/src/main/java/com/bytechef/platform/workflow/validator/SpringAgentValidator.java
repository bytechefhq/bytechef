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

package com.bytechef.platform.workflow.validator;

import static com.bytechef.platform.workflow.validator.WorkflowValidator.getChildClusterElementJsonNodes;
import static com.bytechef.platform.workflow.validator.WorkflowValidator.isClusterElementType;

import com.bytechef.commons.util.StringUtils;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

/**
 * Checks what the groups of a Spring Agent say about their own agents. The Spring Agent refuses the same mistakes, but
 * only when it runs.
 *
 * @author Ivica Cardic
 */
class SpringAgentValidator {

    private static final String AGENTS = "agents";
    private static final String BRANCHES = "branches";
    private static final String FROM = "from";
    private static final String PARAMETERS = "parameters";
    private static final String SPRING_AGENT = "springAgent";
    private static final String START_NODE = "startNode";
    private static final String TO = "to";
    private static final String TOOLS = "tools";
    private static final String TRANSITIONS = "transitions";

    private SpringAgentValidator() {
    }

    static void validate(List<JsonNode> taskJsonNodes, StringBuilder errors, StringBuilder warnings) {
        Set<String> groupErrors = new LinkedHashSet<>();
        Set<String> groupWarnings = new LinkedHashSet<>();

        for (JsonNode taskJsonNode : taskJsonNodes) {
            String type = getText(taskJsonNode, "type");

            if (type.startsWith(SPRING_AGENT + "/")) {
                validateGroup(taskJsonNode, true, groupErrors, groupWarnings);
            }

            validateTools(taskJsonNode, true, groupErrors, groupWarnings);
        }

        for (String groupError : groupErrors) {
            StringUtils.appendWithNewline(groupError, errors);
        }

        for (String groupWarning : groupWarnings) {
            StringUtils.appendWithNewline(groupWarning, warnings);
        }
    }

    /**
     * A Spring Agent can be a tool of an agent, at any depth. Its agents can pause the run when the agent that calls it
     * can.
     */
    private static void validateTools(
        JsonNode jsonNode, boolean suspendable, Set<String> errors, Set<String> warnings) {

        boolean elementsSuspendable = suspendable && !isFirstResultUsed(jsonNode) &&
            !isClusterElementType(jsonNode, "aiAgentUtils", "taskTool") &&
            !isClusterElementType(jsonNode, "aiAgent", "aiAgent");

        for (JsonNode slotJsonNode : jsonNode.path("clusterElements")) {
            for (JsonNode elementJsonNode : slotJsonNode.isArray() ? slotJsonNode : List.of(slotJsonNode)) {
                if (isClusterElementType(elementJsonNode, SPRING_AGENT, SPRING_AGENT)) {
                    validateGroup(elementJsonNode, elementsSuspendable, errors, warnings);
                }

                validateTools(elementJsonNode, elementsSuspendable, errors, warnings);
            }
        }
    }

    private static boolean isFirstResultUsed(JsonNode jsonNode) {
        return isClusterElementType(jsonNode, SPRING_AGENT, "parallel") &&
            "FIRST".equals(getText(jsonNode.path(PARAMETERS), "selection"));
    }

    private static void validateGroup(
        JsonNode groupJsonNode, boolean suspendable, Set<String> errors, Set<String> warnings) {

        String prefix = "[" + getText(groupJsonNode, "name") + "] ";

        List<JsonNode> agentJsonNodes = getChildClusterElementJsonNodes(groupJsonNode, AGENTS);

        if (agentJsonNodes.isEmpty()) {
            warnings.add(prefix + "It holds no agents, so the run fails. Add an agent.");

            return;
        }

        Set<String> agentNames = agentJsonNodes.stream()
            .map(agentJsonNode -> getText(agentJsonNode, "name"))
            .collect(Collectors.toCollection(LinkedHashSet::new));

        if (isClusterElementType(groupJsonNode, SPRING_AGENT, "conditional")) {
            validateConditional(groupJsonNode, agentNames, prefix, errors, warnings);
        } else if (isClusterElementType(groupJsonNode, SPRING_AGENT, "graph")) {
            validateGraph(groupJsonNode, agentNames, prefix, errors, warnings);
        }

        boolean agentsSuspendable = suspendable && !isFirstResultUsed(groupJsonNode);

        for (JsonNode agentJsonNode : agentJsonNodes) {
            if (isClusterElementType(agentJsonNode, SPRING_AGENT, "guardrail")) {
                warnWithoutGuardrails(agentJsonNode, warnings);
            } else if (!isClusterElementType(agentJsonNode, SPRING_AGENT, "agent")) {
                validateGroup(agentJsonNode, agentsSuspendable, errors, warnings);
            } else if (!agentsSuspendable) {
                validateAgentWithoutApproval(agentJsonNode, errors);
            }
        }
    }

    private static void validateConditional(
        JsonNode groupJsonNode, Set<String> agentNames, String prefix, Set<String> errors, Set<String> warnings) {

        JsonNode branchesJsonNode = groupJsonNode.path(PARAMETERS)
            .path(BRANCHES);

        for (int index = 0; index < branchesJsonNode.size(); index++) {
            validateAgentName(
                branchesJsonNode.path(index), TO, BRANCHES + "[" + index + "].", agentNames, prefix, errors);
        }

        warnUnreachable(branchesJsonNode, agentNames, prefix, "no branch leads to '%s', so it never runs", warnings);
    }

    private static void validateGraph(
        JsonNode groupJsonNode, Set<String> agentNames, String prefix, Set<String> errors, Set<String> warnings) {

        JsonNode parametersJsonNode = groupJsonNode.path(PARAMETERS);

        JsonNode transitionsJsonNode = parametersJsonNode.path(TRANSITIONS);

        validateAgentName(parametersJsonNode, START_NODE, "", agentNames, prefix, errors);

        for (int index = 0; index < transitionsJsonNode.size(); index++) {
            JsonNode transitionJsonNode = transitionsJsonNode.path(index);
            String path = TRANSITIONS + "[" + index + "].";

            validateAgentName(transitionJsonNode, FROM, path, agentNames, prefix, errors);
            validateAgentName(transitionJsonNode, TO, path, agentNames, prefix, errors);
        }

        String startNodeName = getText(parametersJsonNode, START_NODE);

        if (isExpression(startNodeName)) {
            return;
        }

        Set<String> otherAgentNames = new LinkedHashSet<>(agentNames);

        if (startNodeName.isBlank()) {
            List<String> names = List.copyOf(agentNames);

            startNodeName = names.getFirst();
        }

        otherAgentNames.remove(startNodeName);

        warnUnreachable(
            transitionsJsonNode, otherAgentNames, prefix, "no transition leads to '%s', so it never runs", warnings);
    }

    private static void validateAgentName(
        JsonNode jsonNode, String fieldName, String path, Set<String> agentNames, String prefix, Set<String> errors) {

        String agentName = getText(jsonNode, fieldName);

        if (agentName.isBlank() || isExpression(agentName) || agentNames.contains(agentName)) {
            return;
        }

        errors.add(
            prefix + "'" + path + fieldName + "' names '" + agentName + "', which is not one of its own agents: " +
                String.join(", ", agentNames));
    }

    private static void validateAgentWithoutApproval(JsonNode agentJsonNode, Set<String> errors) {
        for (JsonNode toolJsonNode : getChildClusterElementJsonNodes(agentJsonNode, TOOLS)) {
            if (isClusterElementType(toolJsonNode, "aiAgentUtils", "approvalToolGate") ||
                isClusterElementType(toolJsonNode, "aiAgentUtils", "askUserQuestionTool") ||
                isClusterElementType(toolJsonNode, "approval", "requestApproval")) {

                errors.add(
                    "[" + getText(toolJsonNode, "name") + "] An agent cannot pause for an approval or a question " +
                        "when it is part of a parallel group that waits for the first result, or of a tool of a subagent or of an "
                        +
                        "AI Agent that is a tool itself. Move the agent or let the group wait for all results.");
            }
        }
    }

    private static void warnWithoutGuardrails(JsonNode guardrailJsonNode, Set<String> warnings) {
        if (getChildClusterElementJsonNodes(guardrailJsonNode, "guardrails").isEmpty()) {
            warnings.add(
                "[" + getText(guardrailJsonNode, "name") + "] It holds no guardrails, so the run fails. Add a " +
                    "guardrail.");
        }
    }

    private static void warnUnreachable(
        JsonNode routesJsonNode, Set<String> agentNames, String prefix, String message, Set<String> warnings) {

        Set<String> targetNames = new LinkedHashSet<>();

        for (JsonNode routeJsonNode : routesJsonNode) {
            String targetName = getText(routeJsonNode, TO);

            if (isExpression(targetName)) {
                return;
            }

            targetNames.add(targetName);
        }

        for (String agentName : agentNames) {
            if (!targetNames.contains(agentName)) {
                warnings.add(prefix + message.formatted(agentName));
            }
        }
    }

    private static boolean isExpression(String value) {
        return value.startsWith("=") || value.contains("${");
    }

    private static String getText(JsonNode jsonNode, String fieldName) {
        JsonNode fieldJsonNode = jsonNode.path(fieldName);

        return fieldJsonNode.isString() ? fieldJsonNode.asString() : "";
    }
}
