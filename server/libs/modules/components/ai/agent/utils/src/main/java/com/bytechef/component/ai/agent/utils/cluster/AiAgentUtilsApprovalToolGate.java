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

package com.bytechef.component.ai.agent.utils.cluster;

import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;

import com.bytechef.component.ai.llm.tool.AttributedToolCallback;
import com.bytechef.component.ai.llm.tool.ClusterElementConnections;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.ai.tool.constant.ToolConstants;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.ai.agent.McpToolMetadata;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermission;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;

/**
 * @author Ivica Cardic
 */
public class AiAgentUtilsApprovalToolGate {

    static final String APPROVAL = "approval";
    static final String APPROVAL_TOOL_GATE = "approvalToolGate";
    static final String ASK_USER_QUESTION_TOOL = "askUserQuestionTool";
    static final String REQUEST_APPROVAL = "requestApproval";

    private static final String DAYS = "DAYS";
    private static final String NAME = "name";

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ClusterElementToolCallbacks clusterElementToolCallbacks;

    public final ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> clusterElementDefinition;

    @SuppressFBWarnings("EI")
    public AiAgentUtilsApprovalToolGate(
        ClusterElementToolCallbacks clusterElementToolCallbacks,
        ClusterElementDefinitionService clusterElementDefinitionService) {

        this.clusterElementToolCallbacks = clusterElementToolCallbacks;
        this.clusterElementDefinitionService = clusterElementDefinitionService;

        this.clusterElementDefinition =
            ComponentDsl.<MultipleConnectionsToolCallbackProviderFunction>clusterElement(APPROVAL_TOOL_GATE)
                .title("Approval Tool Gate")
                .description("Require human approval before the agent may call any tool attached to this gate.")
                .type(TOOLS)
                .properties(
                    string(NAME)
                        .label("Name")
                        .description(
                            "Identifies this gate in the title of its approval requests and in the tools list.")
                        .required(true),
                    integer(ToolConstants.APPROVAL_EXPIRES_IN)
                        .label("Expires In")
                        .description("How long an approval request stays valid. Defaults to 60 days when blank.")
                        .minValue(1)
                        .required(false),
                    string(ToolConstants.APPROVAL_EXPIRES_IN_UNIT)
                        .label("Expires In Unit")
                        .options(
                            option("Hours", ToolConstants.APPROVAL_EXPIRES_IN_UNIT_HOURS),
                            option("Days", DAYS))
                        .defaultValue(DAYS)
                        .required(false),
                    Respondents.property())
                .object(() -> this::apply);
    }

    static void checkGatableChild(String componentName, String clusterElementName) {
        if (APPROVAL.equals(componentName) && REQUEST_APPROVAL.equals(clusterElementName)) {
            throw new IllegalStateException(
                "'requestApproval' cannot be attached to an approval gate — it already raises an approval of its " +
                    "own. Attach it directly to the agent instead.");
        }

        if (ASK_USER_QUESTION_TOOL.equals(clusterElementName)) {
            throw new IllegalStateException(
                "'askUserQuestionTool' cannot be attached to an approval gate: an approved call runs when the " +
                    "approval resolves, outside the turn its questions are asked in. Attach it directly to " +
                    "the agent instead.");
        }

        if (APPROVAL_TOOL_GATE.equals(clusterElementName)) {
            throw new IllegalStateException(
                "An approval gate cannot be attached to another approval gate. Attach the tools to one gate.");
        }
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private ToolCallbackProvider apply(
        Parameters inputParameters, Parameters connectionParameters, Parameters extensions,
        Map<String, ComponentConnection> componentConnections, Context context) {

        if (!(context instanceof ActionContextAware actionContextAware)) {
            throw new IllegalStateException(
                "An approval gate cannot be used by an agent that another agent calls, because that agent cannot " +
                    "pause for an approval. Attach the gate to the main agent instead.");
        }

        return ToolCallbackProvider.from(
            buildGatedToolCallbacks(
                inputParameters.getString(NAME), ClusterElementMap.of(extensions), componentConnections,
                actionContextAware, getApprovalExpiry(inputParameters),
                Respondents.read(inputParameters)
                    .orElse(null)));
    }

    List<ToolCallback> buildGatedToolCallbacks(
        @Nullable String gateName, ClusterElementMap clusterElementMap,
        Map<String, ComponentConnection> componentConnections,
        ActionContextAware context, @Nullable Duration approvalExpiry) {

        return buildGatedToolCallbacks(
            gateName, clusterElementMap, componentConnections, context, approvalExpiry, null);
    }

    private List<ToolCallback> buildGatedToolCallbacks(
        @Nullable String gateName, ClusterElementMap clusterElementMap,
        Map<String, ComponentConnection> componentConnections,
        ActionContextAware context, @Nullable Duration approvalExpiry, @Nullable List<Respondent> respondents) {

        List<ClusterElement> approvalChannelClusterElements = clusterElementMap.getClusterElements(APPROVAL_CHANNELS);

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (ClusterElement toolClusterElement : clusterElementMap.getClusterElements(TOOLS)) {
            checkGatableChild(toolClusterElement.getComponentName(), toolClusterElement.getClusterElementName());

            List<ToolCallback> elementToolCallbacks = clusterElementToolCallbacks.buildForApprovalGate(
                toolClusterElement,
                ClusterElementConnections.of(clusterElementMap, toolClusterElement, componentConnections), context);

            for (ToolCallback toolCallback : elementToolCallbacks) {
                if (McpToolMetadata.getPermission(toolCallback.getToolMetadata()) == McpToolPermission.ALLOW) {
                    toolCallbacks.add(new AttributedToolCallback(toolCallback, toolClusterElement));

                    continue;
                }

                toolCallbacks.add(
                    new ApprovalGateToolCallback(
                        toolCallback, toolClusterElement, gateName, approvalChannelClusterElements,
                        componentConnections,
                        clusterElementDefinitionService, context, approvalExpiry, respondents));
            }
        }

        return toolCallbacks;
    }

    @Nullable
    private static Duration getApprovalExpiry(Parameters inputParameters) {
        Object approvalExpiresIn = inputParameters.get(ToolConstants.APPROVAL_EXPIRES_IN);

        if (!(approvalExpiresIn instanceof Number approvalExpiresInNumber) || approvalExpiresInNumber.longValue() < 1) {
            return null;
        }

        Object approvalExpiresInUnit = inputParameters.get(ToolConstants.APPROVAL_EXPIRES_IN_UNIT);

        if (ToolConstants.APPROVAL_EXPIRES_IN_UNIT_HOURS.equals(approvalExpiresInUnit)) {
            return Duration.ofHours(approvalExpiresInNumber.longValue());
        }

        return Duration.ofDays(approvalExpiresInNumber.longValue());
    }
}
