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

package com.bytechef.automation.ai.agent.config;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.agentChannel;
import static com.bytechef.component.definition.ComponentDsl.agentChannelRequest;
import static com.bytechef.component.definition.ComponentDsl.agentReply;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.number;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.tool;
import static com.bytechef.component.definition.ComponentDsl.trigger;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableComponentDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.domain.AgentChannelDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.mockito.Mockito;

/**
 * @author Ivica Cardic
 */
public final class TestComponentDefinitions {

    private TestComponentDefinitions() {
    }

    public static ComponentDefinitionService componentDefinitionService() {
        Map<String, ComponentDefinition> componentDefinitions = new LinkedHashMap<>();

        for (ModifiableComponentDefinition modifiableComponentDefinition : List.of(
            chatComponentDefinition(), workflowComponentDefinition(), slackComponentDefinition(),
            telegramComponentDefinition(), twilioComponentDefinition(), scheduleComponentDefinition(),
            mathHelperComponentDefinition(), gmailComponentDefinition(), emailComponentDefinition(),
            a2aComponentDefinition(), mcpClientComponentDefinition(), weatherComponentDefinition(),
            modelComponentDefinition("anthropic"),
            modelComponentDefinition("liteLlm"), modelComponentDefinitionWithoutOptions("groq"),
            modelComponentDefinitionWithoutOptions("openAi"), modelComponentDefinitionWithoutOptions("openRouter"))) {

            componentDefinitions.put(
                modifiableComponentDefinition.getName(), new ComponentDefinition(modifiableComponentDefinition));
        }

        Map<String, AgentChannelDefinition> agentChannelDefinitions = new LinkedHashMap<>();

        for (ComponentDefinition componentDefinition : componentDefinitions.values()) {
            for (AgentChannelDefinition agentChannelDefinition : componentDefinition.getAgentChannels()) {
                agentChannelDefinitions.put(agentChannelDefinition.getName(), agentChannelDefinition);
            }
        }

        ComponentDefinitionService componentDefinitionService = Mockito.mock(ComponentDefinitionService.class);

        Mockito.when(componentDefinitionService.fetchAgentChannelDefinition(Mockito.anyString()))
            .thenAnswer(invocation -> Optional.ofNullable(agentChannelDefinitions.get(invocation.getArgument(0))));
        Mockito.when(componentDefinitionService.getAgentChannelDefinitions())
            .thenReturn(List.copyOf(agentChannelDefinitions.values()));
        Mockito.when(componentDefinitionService.fetchComponentDefinition(Mockito.anyString(), Mockito.any()))
            .thenAnswer(invocation -> {
                ComponentDefinition componentDefinition = componentDefinitions.get(invocation.getArgument(0));
                Integer version = invocation.getArgument(1);

                return Optional.ofNullable(componentDefinition)
                    .filter(definition -> version == null || version.equals(definition.getVersion()));
            });
        Mockito.when(componentDefinitionService.getComponentDefinition(Mockito.anyString(), Mockito.any()))
            .thenAnswer(invocation -> {
                String name = invocation.getArgument(0);

                ComponentDefinition componentDefinition = componentDefinitions.get(name);

                if (componentDefinition == null) {
                    throw new IllegalArgumentException("No test component definition " + name);
                }

                return componentDefinition;
            });

        return componentDefinitionService;
    }

    private static ModifiableComponentDefinition chatComponentDefinition() {
        ModifiableTriggerDefinition triggerDefinition = trigger("newChatRequest")
            .type(TriggerType.STATIC_WEBHOOK)
            .properties(integer("mode").defaultValue(1))
            .output(outputSchema(agentChannelRequest()))
            .agentRequest(agentRequest().attachments("attachments"));
        ModifiableActionDefinition actionDefinition = action("responseToRequest")
            .properties(string("message"), array("attachments"))
            .agentReply(agentReply().attachments("attachments"));

        return component("chat")
            .title("Chat")
            .triggers(triggerDefinition)
            .actions(actionDefinition)
            .clusterElements(approvalChannel("chat"))
            .agentChannels(
                agentChannel("chat", triggerDefinition, actionDefinition).title("Chat")
                    .approvalChannel("chat"));
    }

    private static ModifiableComponentDefinition workflowComponentDefinition() {
        ModifiableTriggerDefinition triggerDefinition = trigger("newWorkflowCall")
            .type(TriggerType.STATIC_WEBHOOK)
            .properties(string("inputSchema"))
            .output(outputSchema(agentChannelRequest()))
            .agentRequest(agentRequest().attachments("attachments"));
        ModifiableActionDefinition actionDefinition = action("responseToWorkflowCall")
            .properties(string("outputSchema"), string("response"))
            .agentReply(
                agentReply().message("response.message")
                    .fixedParameter("outputSchema", "{\"type\":\"object\"}"));

        return component("workflow")
            .title("Workflow")
            .triggers(triggerDefinition)
            .actions(actionDefinition)
            .agentChannels(
                agentChannel("workflowCall", triggerDefinition, actionDefinition).title("Workflow Call")
                    .triggerParameters(Map.of("inputSchema", "{\"type\":\"object\"}")));
    }

    private static ModifiableComponentDefinition slackComponentDefinition() {
        ModifiableTriggerDefinition triggerDefinition = trigger("newMessage")
            .type(TriggerType.STATIC_WEBHOOK)
            .output(outputSchema(agentChannelRequest(string("threadId"), string("userId"))))
            .agentRequest(
                agentRequest().attachments("attachments")
                    .threadId("threadId")
                    .personId("userId"));
        ModifiableActionDefinition actionDefinition = action("sendChannelMessage")
            .properties(string("channel"), string("text"))
            .agentReply(
                agentReply().conversationId("channel")
                    .message("text"));

        ModifiableActionDefinition sendMessageActionDefinition = action("sendMessage")
            .properties(string("channel"), string("text"));

        return component("slack")
            .title("Slack")
            .connection(connection())
            .triggers(triggerDefinition)
            .actions(actionDefinition, sendMessageActionDefinition)
            .clusterElements(
                tool(actionDefinition), tool(sendMessageActionDefinition), approvalChannel(
                    "slack", string("channel").required(true),
                    string("threadTs").displayCondition("inThread == true")
                        .required(true),
                    string("questionThreadId").hidden(true), string("questionPersonId").hidden(true)))
            .agentChannels(
                agentChannel("slack", triggerDefinition, actionDefinition).title("Slack")
                    .approvalChannel("slack"));
    }

    private static ModifiableComponentDefinition gmailComponentDefinition() {
        ModifiableActionDefinition actionDefinition = action("sendEmail")
            .properties(string("to"), string("subject"), string("body"));

        return component("gmail")
            .title("Gmail")
            .connection(connection())
            .actions(actionDefinition)
            .clusterElements(tool(actionDefinition));
    }

    private static ModifiableComponentDefinition emailComponentDefinition() {
        return component("email")
            .title("Email")
            .connection(connection())
            .clusterElements(approvalChannel(
                "email", integer("port").defaultValue(25)
                    .required(true),
                string("to").required(true), string("subject")));
    }

    private static ModifiableClusterElementDefinition<ApprovalChannelFunction> approvalChannel(
        String name, Property... properties) {

        return ComponentDsl.<ApprovalChannelFunction>clusterElement(name)
            .type(ApprovalChannelFunction.APPROVAL_CHANNELS)
            .properties(properties)
            .object(() -> (inputParameters, connectionParameters, formUrl, context) -> null);
    }

    private static ModifiableComponentDefinition a2aComponentDefinition() {
        return component("a2a")
            .title("A2A")
            .clusterElements(
                ComponentDsl.<ToolCallbackProviderFunction>clusterElement("agentTool")
                    .type(BaseToolFunction.TOOLS)
                    .properties(string("agentUrl").required(true), string("note"))
                    .object(() -> (inputParameters, connectionParameters, context) -> null));
    }

    private static ModifiableComponentDefinition mcpClientComponentDefinition() {
        return component("mcpClient")
            .title("MCP Client")
            .connection(connection())
            .clusterElements(
                ComponentDsl.<McpToolsProviderFunction>clusterElement("mcpTools")
                    .type(BaseToolFunction.TOOLS)
                    .properties(
                        string("toolFilterType").defaultValue("all")
                            .required(true),
                        array("toolsToInclude").items(string()), array("toolsToExclude").items(string()),
                        string("readOnlyToolsPermission"), string("writeToolsPermission"),
                        object("toolPermissions"), array("knownReadOnlyTools").items(string()))
                    .object(() -> (inputParameters, connectionParameters, context) -> null));
    }

    private static ModifiableComponentDefinition weatherComponentDefinition() {
        ModifiableActionDefinition actionDefinition = action("getForecast")
            .properties(
                string("city").required(true), string("unit").defaultValue("C")
                    .required(true),
                string("hour").displayCondition("hourly == true")
                    .required(true),
                string("station").expressionEnabled(false))
            .perform(TestComponentDefinitions::perform);

        return component("weather")
            .title("Weather")
            .actions(actionDefinition)
            .clusterElements(tool(actionDefinition));
    }

    private static ModifiableComponentDefinition telegramComponentDefinition() {
        ModifiableTriggerDefinition triggerDefinition = trigger("newMessage")
            .type(TriggerType.STATIC_WEBHOOK)
            .output(outputSchema(agentChannelRequest()))
            .agentRequest(agentRequest().attachments("attachments"));
        ModifiableActionDefinition actionDefinition = action("sendMessage")
            .properties(string("chat_id"), string("text"))
            .agentReply(
                agentReply().conversationId("chat_id")
                    .message("text"));

        return component("telegram")
            .title("Telegram")
            .connection(connection().properties(string("token").required(true)))
            .triggers(triggerDefinition)
            .actions(actionDefinition)
            .agentChannels(
                agentChannel("telegram", triggerDefinition, actionDefinition).title("Telegram")
                    .approvalChannel("telegram"));
    }

    private static ModifiableComponentDefinition twilioComponentDefinition() {
        ModifiableTriggerDefinition triggerDefinition = trigger("newWhatsappMessage")
            .type(TriggerType.STATIC_WEBHOOK)
            .properties(string("number"))
            .output(outputSchema(agentChannelRequest()))
            .agentRequest(agentRequest());
        ModifiableActionDefinition actionDefinition = action("sendWhatsAppMessage")
            .properties(
                string("From").required(true), string("To").required(true), string("Body").required(true))
            .agentReply(
                agentReply().conversationId("To")
                    .message("Body")
                    .channelParameter("number", "From"));

        return component("twilio")
            .title("Twilio")
            .triggers(triggerDefinition)
            .actions(actionDefinition)
            .agentChannels(
                agentChannel("twilio", triggerDefinition, actionDefinition).title("Twilio"));
    }

    private static ModifiableComponentDefinition mathHelperComponentDefinition() {
        ModifiableActionDefinition actionDefinition = action("multiplication")
            .properties(number("firstNumber").required(true), number("secondNumber").required(true))
            .perform(TestComponentDefinitions::perform);

        return component("mathHelper")
            .title("Math Helper")
            .actions(actionDefinition)
            .clusterElements(tool(actionDefinition));
    }

    private static ModifiableComponentDefinition modelComponentDefinition(String componentName) {
        return component(componentName)
            .title(componentName)
            .clusterElements(
                ComponentDsl.<ModelFunction>clusterElement("model")
                    .title("Model")
                    .type(ModelFunction.MODEL)
                    .properties(
                        string("model").options(
                            option("claude-sonnet-4-5", "claude-sonnet-4-5"),
                            option("claude-sonnet-5-5", "claude-sonnet-5-5"))));
    }

    private static ModifiableComponentDefinition modelComponentDefinitionWithoutOptions(String componentName) {
        return component(componentName)
            .title(componentName)
            .clusterElements(
                ComponentDsl.<ModelFunction>clusterElement("model")
                    .title("Model")
                    .type(ModelFunction.MODEL)
                    .properties(string("model")));
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        return inputParameters.toMap();
    }

    private static ModifiableComponentDefinition scheduleComponentDefinition() {
        return component("schedule")
            .title("Schedule")
            .triggers(
                trigger("cron").type(TriggerType.LISTENER)
                    .properties(string("expression"), string("timezone")));
    }
}
