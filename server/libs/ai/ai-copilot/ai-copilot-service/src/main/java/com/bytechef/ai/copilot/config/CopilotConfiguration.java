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

package com.bytechef.ai.copilot.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.advisor.EnvironmentAwareQuestionAnswerAdvisor;
import com.bytechef.ai.copilot.agent.ClusterElementSpringAIAgent;
import com.bytechef.ai.copilot.agent.CodeEditorSpringAIAgent;
import com.bytechef.ai.copilot.agent.ConverterSpringAIAgent;
import com.bytechef.ai.copilot.agent.McpServerSpringAIAgent;
import com.bytechef.ai.copilot.agent.SkillsSpringAIAgent;
import com.bytechef.ai.copilot.agent.WorkflowEditorSpringAIAgent;
import com.bytechef.ai.copilot.tool.AskUserQuestionToolCallback;
import com.bytechef.ai.copilot.tool.ToolStateVisibilityMetrics;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.copilot.util.SourceRegistry;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.mcp.tool.ConfigureMcpServerToolCallback;
import com.bytechef.automation.ai.mcp.tool.McpServerCopilotSource;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.tool.AutomationConfigurationCopilotSource;
import com.bytechef.automation.configuration.tool.ClusterElementTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.ReadProjectTools;
import com.bytechef.automation.configuration.tool.ReadProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.ScriptTools;
import com.bytechef.automation.connection.tool.WorkspaceAgentConnectionLister;
import com.bytechef.automation.workflow.execution.tool.WorkflowExecutionTools;
import com.bytechef.platform.ai.skill.tool.ReadSkillsTools;
import com.bytechef.platform.ai.skill.tool.SkillCopilotSource;
import com.bytechef.platform.ai.skill.tool.SkillsTools;
import com.bytechef.platform.ai.tool.BraveWebSearchTools;
import com.bytechef.platform.ai.tool.FirecrawlTools;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.CreateConnectionToolCallback;
import com.bytechef.platform.component.tool.ListConnectionsForComponentToolCallback;
import com.bytechef.platform.component.tool.LookupActionPropertyOptionsToolCallback;
import com.bytechef.platform.component.tool.LookupComponentPropertyOptionsToolCallback;
import com.bytechef.platform.component.tool.LookupTriggerPropertyOptionsToolCallback;
import com.bytechef.platform.component.tool.PlatformComponentCopilotSource;
import com.bytechef.platform.component.tool.PropertyOptionsResolver;
import com.bytechef.platform.component.tool.ScopedConnectionGuard;
import com.bytechef.platform.component.tool.SelectConnectionToolCallback;
import com.bytechef.platform.component.tool.SelectPropertyOptionToolCallback;
import com.bytechef.platform.component.tool.SelectTriggerPropertyOptionToolCallback;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.workflow.tool.PlatformWorkflowCopilotSource;
import com.bytechef.platform.workflow.tool.WorkflowInstructionTools;
import com.bytechef.platform.workflow.tool.WorkflowValidatorTools;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Marko Kriskovic
 */
@Configuration
@ConditionalOnProperty(prefix = "bytechef.ai.copilot", name = "enabled", havingValue = "true")
public class CopilotConfiguration {

    private static final String BUILD_WORKFLOW_SUBAGENT_ADDENDUM = """

        ## Brand-new workflows (overrides step 7's "you always author into an EXISTING workflow" note)

        You are a one-shot subagent. Your caller gives you EITHER a `workflowId` (the workflow already exists) OR a
        `projectId` (the workflow does not exist yet). Build the COMPLETE definition first, exactly as step 7
        requires, then persist it with ONE call:

        - Given a `workflowId` — `updateWorkflow(workflowId, workflow)`.
        - Given only a `projectId` — `createProjectWorkflow(projectId, workflow)` carrying the COMPLETE definition.
          Never create an empty or default "Manual" placeholder workflow and fill it in afterwards; the single
          create call must carry the whole workflow.

        If you are given both, the `workflowId` wins — update it. Never create a second workflow for a project you
        were already pointed at.

        You still cannot create a PROJECT (`createProject` is not among your tools). Given neither a `workflowId`
        nor a `projectId`, say so plainly and tell the caller to create or choose the project first, then re-invoke
        you with its `projectId`.

        After persisting, call `getWorkflow(workflowId)` to confirm, then continue with step 8 as written. The
        `workflowId | projectId | projectWorkflowId` line is REQUIRED on both branches — `createProjectWorkflow`
        returns all three ids.
        """;

    private final Resource promptWorkflowEditorAskResource;
    private final Resource promptWorkflowEditorBuildResource;
    private final Resource promptCodeEditorAskResource;
    private final Resource promptCodeEditorBuildResource;
    private final Resource promptConverterBuildResource;
    private final Resource promptClusterElementAskResource;
    private final Resource promptClusterElementBuildResource;
    private final Resource promptSkillsAskResource;
    private final Resource promptSkillsBuildResource;
    private final WorkflowValidatorTools workflowValidatorTools;
    private final WorkflowInstructionTools workflowInstructionTools;
    private final State state = new State();

    private final String workflowEditorAskSystemPrompt;
    private final String workflowEditorBuildSystemPrompt;
    private final String workflowEditorBuildSubAgentSystemPrompt;
    private final String codeEditorAskSystemPrompt;
    private final String codeEditorBuildSystemPrompt;
    private final String converterBuildSystemPrompt;
    private final String clusterElementAskSystemPrompt;
    private final String clusterElementBuildSystemPrompt;
    private final String skillsAskSystemPrompt;
    private final String skillsBuildSystemPrompt;
    private final String workflowExecutionBuildSystemPrompt;

    private final ConnectionDefinitionService connectionDefinitionService;
    private final WorkspaceConnectionFacade workspaceConnectionFacade;
    private final ComponentDefinitionService componentDefinitionService;
    private final ActionDefinitionService actionDefinitionService;
    private final ActionDefinitionFacade actionDefinitionFacade;
    private final TriggerDefinitionService triggerDefinitionService;
    private final TriggerDefinitionFacade triggerDefinitionFacade;
    private final PropertyOptionsResolver propertyOptionsResolver;
    private final ObjectProvider<AgentConnectionLister> connectionListerProvider;
    private final ScopedConnectionGuard scopedConnectionGuard;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings({
        "EI", "CT_CONSTRUCTOR_THROW"
    })
    public CopilotConfiguration(
        @Value("classpath:prompt_workflow_editor_ask.txt") Resource promptWorkflowEditorAskResource,
        @Value("classpath:prompt_workflow_editor_build.txt") Resource promptWorkflowEditorBuildResource,
        @Value("classpath:prompt_workflow_editor_build_sub_agent.txt") Resource promptWorkflowEditorBuildSubAgentResource,
        @Value("classpath:prompt_code_editor_ask.txt") Resource promptCodeEditorAskResource,
        @Value("classpath:prompt_code_editor_build.txt") Resource promptCodeEditorBuildResource,
        @Value("classpath:prompt_converter_build.txt") Resource promptConverterBuildResource,
        @Value("classpath:prompt_cluster_element_ask.txt") Resource promptClusterElementAskResource,
        @Value("classpath:prompt_cluster_element_build.txt") Resource promptClusterElementBuildResource,
        @Value("classpath:prompt_skills_ask.txt") Resource promptSkillsAskResource,
        @Value("classpath:prompt_skills_build.txt") Resource promptSkillsBuildResource,
        @Value("classpath:prompt_workflow_execution_build.txt") Resource promptWorkflowExecutionBuildResource,
        WorkflowValidatorTools workflowValidatorTools, WorkflowInstructionTools workflowInstructionTools,
        ConnectionDefinitionService connectionDefinitionService, WorkspaceConnectionFacade workspaceConnectionFacade,
        ComponentDefinitionService componentDefinitionService, ActionDefinitionService actionDefinitionService,
        ActionDefinitionFacade actionDefinitionFacade, TriggerDefinitionService triggerDefinitionService,
        TriggerDefinitionFacade triggerDefinitionFacade, PropertyOptionsResolver propertyOptionsResolver,
        ObjectProvider<AgentConnectionLister> connectionListerProvider,
        ScopedConnectionGuard scopedConnectionGuard) {

        this.connectionListerProvider = connectionListerProvider;
        this.scopedConnectionGuard = scopedConnectionGuard;
        this.connectionDefinitionService = connectionDefinitionService;
        this.workspaceConnectionFacade = workspaceConnectionFacade;
        this.componentDefinitionService = componentDefinitionService;
        this.actionDefinitionService = actionDefinitionService;
        this.actionDefinitionFacade = actionDefinitionFacade;
        this.triggerDefinitionService = triggerDefinitionService;
        this.triggerDefinitionFacade = triggerDefinitionFacade;
        this.propertyOptionsResolver = propertyOptionsResolver;
        this.workflowValidatorTools = workflowValidatorTools;
        this.workflowInstructionTools = workflowInstructionTools;
        this.promptWorkflowEditorAskResource = promptWorkflowEditorAskResource;
        this.promptWorkflowEditorBuildResource = promptWorkflowEditorBuildResource;
        this.promptCodeEditorAskResource = promptCodeEditorAskResource;
        this.promptCodeEditorBuildResource = promptCodeEditorBuildResource;
        this.promptConverterBuildResource = promptConverterBuildResource;
        this.promptClusterElementAskResource = promptClusterElementAskResource;
        this.promptClusterElementBuildResource = promptClusterElementBuildResource;
        this.promptSkillsAskResource = promptSkillsAskResource;
        this.promptSkillsBuildResource = promptSkillsBuildResource;

        this.workflowEditorAskSystemPrompt = getSystemPrompt(promptWorkflowEditorAskResource);
        this.workflowEditorBuildSystemPrompt = getSystemPrompt(promptWorkflowEditorBuildResource);
        this.workflowEditorBuildSubAgentSystemPrompt = getSystemPrompt(promptWorkflowEditorBuildSubAgentResource);
        this.codeEditorAskSystemPrompt = getSystemPrompt(promptCodeEditorAskResource);
        this.codeEditorBuildSystemPrompt = getSystemPrompt(promptCodeEditorBuildResource);
        this.converterBuildSystemPrompt = getSystemPrompt(promptConverterBuildResource);
        this.clusterElementAskSystemPrompt = getSystemPrompt(promptClusterElementAskResource);
        this.clusterElementBuildSystemPrompt = getSystemPrompt(promptClusterElementBuildResource);
        this.skillsAskSystemPrompt = getSystemPrompt(promptSkillsAskResource);
        this.skillsBuildSystemPrompt = getSystemPrompt(promptSkillsBuildResource);
        this.workflowExecutionBuildSystemPrompt = getSystemPrompt(promptWorkflowExecutionBuildResource);
    }

    @Bean
    CodeEditorSpringAIAgent codeEditorAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ReadProjectWorkflowTools readProjectWorkflowTools,
        ComponentTools componentTools, Optional<FirecrawlTools> firecrawlTools,
        Optional<BraveWebSearchTools> braveWebSearchTools, SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider) throws AGUIException {
        String name = PlatformWorkflowCopilotSource.SCRIPT_CODE_EDITOR.name() + "_" + Mode.ASK.name();

        List<Object> tools = new ArrayList<>(
            List.of(readProjectWorkflowTools, componentTools, workflowValidatorTools, workflowInstructionTools));

        firecrawlTools.ifPresent(tools::add);
        braveWebSearchTools.ifPresent(tools::add);

        return CodeEditorSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptCodeEditorAskResource))
            .toolCallbacks(wrapTools(securityContextRehydrator, tools))
            .state(state)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    CodeEditorSpringAIAgent codeEditorBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ScriptTools scriptTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        String name = PlatformWorkflowCopilotSource.SCRIPT_CODE_EDITOR.name() + "_" + Mode.BUILD.name();

        return CodeEditorSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptCodeEditorBuildResource))
            .toolCallbacks(
                wrapTools(
                    securityContextRehydrator,
                    List.of(
                        readProjectWorkflowTools, scriptTools, componentTools, workflowValidatorTools,
                        workflowInstructionTools)))
            .state(state)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    ClusterElementSpringAIAgent clusterElementAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ReadProjectWorkflowTools readProjectWorkflowTools,
        ComponentTools componentTools, TaskTools taskTools, Optional<FirecrawlTools> firecrawlTools,
        Optional<BraveWebSearchTools> braveWebSearchTools, SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider) throws AGUIException {

        String name = PlatformComponentCopilotSource.CLUSTER_ELEMENT.name() + "_" + Mode.ASK.name();

        List<Object> tools = new ArrayList<>(
            List.of(
                readProjectWorkflowTools, componentTools, taskTools, workflowValidatorTools,
                workflowInstructionTools));

        firecrawlTools.ifPresent(tools::add);
        braveWebSearchTools.ifPresent(tools::add);

        return ClusterElementSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptClusterElementAskResource))
            .toolCallbacks(wrapTools(securityContextRehydrator, tools))
            .state(state)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    ClusterElementSpringAIAgent clusterElementBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ClusterElementTools clusterElementTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools, TaskTools taskTools,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        String name = PlatformComponentCopilotSource.CLUSTER_ELEMENT.name() + "_" + Mode.BUILD.name();

        return ClusterElementSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptClusterElementBuildResource))
            .toolCallbacks(
                wrapTools(
                    securityContextRehydrator,
                    List.of(
                        readProjectWorkflowTools, clusterElementTools, componentTools, taskTools,
                        workflowValidatorTools, workflowInstructionTools)))
            .state(state)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    private List<ToolCallback> wrapTools(SecurityContextRehydrator securityContextRehydrator, List<Object> tools) {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (Object tool : tools) {
            if (tool instanceof ToolCallback toolCallback) {
                toolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
            } else {
                for (ToolCallback toolCallback : ToolCallbacks.from(tool)) {
                    toolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
                }
            }
        }

        return toolCallbacks;
    }

    @Bean
    Advisor questionAnswerAdvisor(
        VectorStore copilotPgVectorStore, EmbeddingProviderStatusProvider embeddingProviderStatusProvider) {

        return new EnvironmentAwareQuestionAnswerAdvisor(
            copilotPgVectorStore, embeddingProviderStatusProvider, AgentStateConstants.STATE_ENVIRONMENT_ID);
    }

    @Bean
    SourceRegistry copilotSourceRegistry() {
        return SourceRegistry.load();
    }

    private List<ToolCallback> interactivePickerToolCallbacks() {
        List<AgentConnectionLister> connectionListers = new ArrayList<>();

        connectionListers.add(new WorkspaceAgentConnectionLister(workspaceConnectionFacade, propertyOptionsResolver));

        AgentConnectionLister embeddedConnectionLister = connectionListerProvider.getIfAvailable();

        if (embeddedConnectionLister != null) {
            connectionListers.add(embeddedConnectionLister);
        }

        return List.of(
            new ListConnectionsForComponentToolCallback(
                componentDefinitionService, connectionDefinitionService, ToolStateVisibilityMetrics.NOOP,
                connectionListers),
            new SelectConnectionToolCallback(componentDefinitionService),
            new LookupActionPropertyOptionsToolCallback(
                actionDefinitionService, actionDefinitionFacade, propertyOptionsResolver,
                ToolStateVisibilityMetrics.NOOP, scopedConnectionGuard),
            new LookupTriggerPropertyOptionsToolCallback(
                triggerDefinitionService, triggerDefinitionFacade, propertyOptionsResolver,
                ToolStateVisibilityMetrics.NOOP, scopedConnectionGuard),
            new SelectPropertyOptionToolCallback(
                actionDefinitionService, actionDefinitionFacade, propertyOptionsResolver,
                ToolStateVisibilityMetrics.NOOP, scopedConnectionGuard),
            new SelectTriggerPropertyOptionToolCallback(
                triggerDefinitionService, triggerDefinitionFacade, propertyOptionsResolver,
                ToolStateVisibilityMetrics.NOOP, scopedConnectionGuard),
            new AskUserQuestionToolCallback(ToolStateVisibilityMetrics.NOOP),
            new CreateConnectionToolCallback(componentDefinitionService));
    }

    @Bean
    WorkflowEditorSpringAIAgent workflowEditorAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ReadProjectTools readProjectTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools, TaskTools taskTools,
        Optional<FirecrawlTools> firecrawlTools, Optional<BraveWebSearchTools> braveWebSearchTools,
        WorkflowService workflowService, WorkflowNodeOutputFacade workflowNodeOutputFacade,
        Advisor questionAnswerAdvisor, PermissionService permissionService,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        String name = AutomationConfigurationCopilotSource.WORKFLOW_EDITOR.name() + "_" + Mode.ASK.name();

        List<Object> tools = new ArrayList<>(
            List.of(
                readProjectTools, readProjectWorkflowTools, componentTools, taskTools, workflowValidatorTools,
                workflowInstructionTools));

        firecrawlTools.ifPresent(tools::add);
        braveWebSearchTools.ifPresent(tools::add);

        tools.addAll(interactivePickerToolCallbacks());

        return WorkflowEditorSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptWorkflowEditorAskResource))
            .state(state)
            .toolCallbacks(wrapTools(securityContextRehydrator, tools))
            .advisor(questionAnswerAdvisor)
            .workflowService(workflowService)
            .workflowNodeOutputFacade(workflowNodeOutputFacade)
            .permissionService(permissionService)
            .securityContextRehydrator(securityContextRehydrator)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    WorkflowEditorSpringAIAgent workflowEditorBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ProjectWorkflowTools projectWorkflowTools,
        ComponentTools componentTools, TaskTools taskTools, ScriptTools scriptTools, WorkflowService workflowService,
        WorkflowNodeOutputFacade workflowNodeOutputFacade, PermissionService permissionService,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        String name = AutomationConfigurationCopilotSource.WORKFLOW_EDITOR.name() + "_" + Mode.BUILD.name();

        List<Object> tools = new ArrayList<>(
            List.of(
                projectWorkflowTools, componentTools, taskTools, scriptTools, workflowValidatorTools,
                workflowInstructionTools));

        tools.addAll(interactivePickerToolCallbacks());

        return WorkflowEditorSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptWorkflowEditorBuildResource))
            .state(state)
            .toolCallbacks(wrapTools(securityContextRehydrator, tools))
            .workflowService(workflowService)
            .workflowNodeOutputFacade(workflowNodeOutputFacade)
            .permissionService(permissionService)
            .securityContextRehydrator(securityContextRehydrator)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    ConverterSpringAIAgent converterBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ProjectWorkflowTools projectWorkflowTools, TaskTools taskTools,
        ScriptTools scriptTools, SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        String name = AutomationConfigurationCopilotSource.CONVERTER.name() + "_" + Mode.BUILD.name();

        return ConverterSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptConverterBuildResource))
            .state(state)
            .toolCallbacks(
                wrapTools(
                    securityContextRehydrator,
                    List.of(
                        projectWorkflowTools, taskTools, scriptTools, workflowValidatorTools,
                        workflowInstructionTools)))
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    SkillsSpringAIAgent skillsAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ReadProjectTools readProjectTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ReadSkillsTools readSkillsTools,
        Optional<FirecrawlTools> firecrawlTools, Optional<BraveWebSearchTools> braveWebSearchTools,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        String name = SkillCopilotSource.SKILLS.name() + "_" + Mode.ASK.name();

        List<Object> tools = new ArrayList<>(
            List.of(
                readSkillsTools, readProjectTools, readProjectWorkflowTools, workflowValidatorTools,
                workflowInstructionTools));

        firecrawlTools.ifPresent(tools::add);
        braveWebSearchTools.ifPresent(tools::add);

        return SkillsSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptSkillsAskResource))
            .state(state)
            .toolCallbacks(wrapTools(securityContextRehydrator, tools))
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    SkillsSpringAIAgent skillsBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ReadProjectTools readProjectTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, SkillsTools skillsTools,
        ComponentTools componentTools, SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        String name = SkillCopilotSource.SKILLS.name() + "_" + Mode.BUILD.name();

        return SkillsSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptSkillsBuildResource))
            .state(state)
            .toolCallbacks(
                wrapTools(
                    securityContextRehydrator,
                    List.of(
                        skillsTools, readProjectTools, readProjectWorkflowTools, componentTools,
                        workflowValidatorTools, workflowInstructionTools)))
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    McpServerSpringAIAgent mcpServerBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        @Qualifier("mcpServerBuildSubAgentChatClientFactory") ObjectProvider<AgentToolChatClientFactory> mcpServerBuildSubAgentChatClientFactoryProvider,
        @Value("classpath:prompt_mcp_server_build.txt") Resource promptMcpServerBuildResource,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider)
        throws AGUIException {

        String name = McpServerCopilotSource.MCP_SERVER.name() + "_" + Mode.BUILD.name();

        AgentToolChatClientFactory mcpServerChatClientFactory =
            candidateChatModel -> mcpServerBuildSubAgentChatClientFactoryProvider.getObject()
                .get(candidateChatModel);

        return McpServerSpringAIAgent.builder()
            .agentId(name.toLowerCase())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptMcpServerBuildResource))
            .state(state)
            .toolCallbacks(
                wrapTools(
                    securityContextRehydrator,
                    List.of(
                        new ConfigureMcpServerToolCallback(
                            mcpServerChatClientFactory, chatModelResolverProvider.getIfAvailable()))))
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    ChatClient codeEditorAskSubAgentChatClient(
        ChatModel chatModel, ReadProjectWorkflowTools readProjectWorkflowTools,
        ComponentTools componentTools, Optional<FirecrawlTools> firecrawlTools,
        Optional<BraveWebSearchTools> braveWebSearchTools) {

        return buildCodeEditorAskSubAgentChatClient(
            chatModel, readProjectWorkflowTools, componentTools, firecrawlTools, braveWebSearchTools);
    }

    @Bean
    AgentToolChatClientFactory codeEditorAskSubAgentChatClientFactory(
        @Qualifier("codeEditorAskSubAgentChatClient") ChatClient codeEditorAskSubAgentChatClient,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools,
        Optional<FirecrawlTools> firecrawlTools, Optional<BraveWebSearchTools> braveWebSearchTools) {

        return candidateChatModel -> candidateChatModel == null
            ? codeEditorAskSubAgentChatClient
            : buildCodeEditorAskSubAgentChatClient(
                candidateChatModel, readProjectWorkflowTools, componentTools, firecrawlTools, braveWebSearchTools);
    }

    private ChatClient buildCodeEditorAskSubAgentChatClient(
        ChatModel chatModel, ReadProjectWorkflowTools readProjectWorkflowTools,
        ComponentTools componentTools, Optional<FirecrawlTools> firecrawlTools,
        Optional<BraveWebSearchTools> braveWebSearchTools) {

        ChatClient.Builder builder = ChatClient.builder(chatModel)
            .defaultSystem(codeEditorAskSystemPrompt);

        List<Object> tools = new ArrayList<>(
            List.of(readProjectWorkflowTools, componentTools, workflowValidatorTools, workflowInstructionTools));

        firecrawlTools.ifPresent(tools::add);
        braveWebSearchTools.ifPresent(tools::add);

        builder.defaultTools(tools.toArray());

        return builder.build();
    }

    @Bean
    ChatClient codeEditorBuildSubAgentChatClient(
        ChatModel chatModel, ScriptTools scriptTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools) {

        return buildCodeEditorBuildSubAgentChatClient(chatModel, scriptTools, readProjectWorkflowTools, componentTools);
    }

    @Bean
    AgentToolChatClientFactory codeEditorBuildSubAgentChatClientFactory(
        @Qualifier("codeEditorBuildSubAgentChatClient") ChatClient codeEditorBuildSubAgentChatClient,
        ScriptTools scriptTools, ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools) {

        return candidateChatModel -> candidateChatModel == null
            ? codeEditorBuildSubAgentChatClient
            : buildCodeEditorBuildSubAgentChatClient(
                candidateChatModel, scriptTools, readProjectWorkflowTools, componentTools);
    }

    private ChatClient buildCodeEditorBuildSubAgentChatClient(
        ChatModel chatModel, ScriptTools scriptTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools) {

        return ChatClient.builder(chatModel)
            .defaultSystem(codeEditorBuildSystemPrompt)
            .defaultTools(
                readProjectWorkflowTools, scriptTools, componentTools, workflowValidatorTools,
                workflowInstructionTools)
            .build();
    }

    @Bean
    ChatClient workflowEditorAskSubAgentChatClient(
        ChatModel chatModel, ReadProjectTools readProjectTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools, TaskTools taskTools,
        Optional<FirecrawlTools> firecrawlTools, Optional<BraveWebSearchTools> braveWebSearchTools,
        Advisor questionAnswerAdvisor) {

        return buildWorkflowEditorAskSubAgentChatClient(
            chatModel, readProjectTools, readProjectWorkflowTools, componentTools, taskTools, firecrawlTools,
            braveWebSearchTools, questionAnswerAdvisor);
    }

    @Bean
    AgentToolChatClientFactory workflowEditorAskSubAgentChatClientFactory(
        @Qualifier("workflowEditorAskSubAgentChatClient") ChatClient workflowEditorAskSubAgentChatClient,
        ReadProjectTools readProjectTools, ReadProjectWorkflowTools readProjectWorkflowTools,
        ComponentTools componentTools, TaskTools taskTools, Optional<FirecrawlTools> firecrawlTools,
        Optional<BraveWebSearchTools> braveWebSearchTools, Advisor questionAnswerAdvisor) {

        return candidateChatModel -> candidateChatModel == null
            ? workflowEditorAskSubAgentChatClient
            : buildWorkflowEditorAskSubAgentChatClient(
                candidateChatModel, readProjectTools, readProjectWorkflowTools, componentTools, taskTools,
                firecrawlTools, braveWebSearchTools, questionAnswerAdvisor);
    }

    private ChatClient buildWorkflowEditorAskSubAgentChatClient(
        ChatModel chatModel, ReadProjectTools readProjectTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools, TaskTools taskTools,
        Optional<FirecrawlTools> firecrawlTools, Optional<BraveWebSearchTools> braveWebSearchTools,
        Advisor questionAnswerAdvisor) {

        ChatClient.Builder builder = ChatClient.builder(chatModel)
            .defaultSystem(workflowEditorAskSystemPrompt)
            .defaultAdvisors(questionAnswerAdvisor);

        List<Object> tools = new ArrayList<>(
            List.of(
                readProjectTools, readProjectWorkflowTools, componentTools, taskTools, workflowValidatorTools,
                workflowInstructionTools));

        firecrawlTools.ifPresent(tools::add);
        braveWebSearchTools.ifPresent(tools::add);

        builder.defaultTools(tools.toArray());

        return builder.build();
    }

    @Bean
    ChatClient workflowEditorBuildSubAgentChatClient(
        ChatModel chatModel, ProjectWorkflowTools projectWorkflowTools, TaskTools taskTools, ScriptTools scriptTools) {

        return buildWorkflowEditorBuildSubAgentChatClient(
            chatModel, projectWorkflowTools, taskTools, scriptTools);
    }

    @Bean
    AgentToolChatClientFactory workflowEditorBuildSubAgentChatClientFactory(
        @Qualifier("workflowEditorBuildSubAgentChatClient") ChatClient workflowEditorBuildSubAgentChatClient,
        ProjectWorkflowTools projectWorkflowTools, TaskTools taskTools, ScriptTools scriptTools) {

        return candidateChatModel -> candidateChatModel == null
            ? workflowEditorBuildSubAgentChatClient
            : buildWorkflowEditorBuildSubAgentChatClient(
                candidateChatModel, projectWorkflowTools, taskTools, scriptTools);
    }

    private ChatClient buildWorkflowEditorBuildSubAgentChatClient(
        ChatModel chatModel, ProjectWorkflowTools projectWorkflowTools, TaskTools taskTools, ScriptTools scriptTools) {

        return ChatClient.builder(chatModel)
            .defaultSystem(
                workflowEditorBuildSystemPrompt + "\n\n" + workflowEditorBuildSubAgentSystemPrompt +
                    BUILD_WORKFLOW_SUBAGENT_ADDENDUM)
            .defaultTools(
                projectWorkflowTools, taskTools, scriptTools, workflowValidatorTools,
                workflowInstructionTools)
            .defaultToolCallbacks(
                new LookupComponentPropertyOptionsToolCallback(
                    actionDefinitionService, actionDefinitionFacade, triggerDefinitionService, triggerDefinitionFacade,
                    propertyOptionsResolver, ToolStateVisibilityMetrics.NOOP, scopedConnectionGuard))
            .build();
    }

    @Bean
    ChatClient converterBuildSubAgentChatClient(
        ChatModel chatModel, ProjectWorkflowTools projectWorkflowTools, TaskTools taskTools,
        ScriptTools scriptTools) {

        return buildConverterBuildSubAgentChatClient(chatModel, projectWorkflowTools, taskTools, scriptTools);
    }

    @Bean
    AgentToolChatClientFactory converterBuildSubAgentChatClientFactory(
        @Qualifier("converterBuildSubAgentChatClient") ChatClient converterBuildSubAgentChatClient,
        ProjectWorkflowTools projectWorkflowTools, TaskTools taskTools, ScriptTools scriptTools) {

        return candidateChatModel -> candidateChatModel == null
            ? converterBuildSubAgentChatClient
            : buildConverterBuildSubAgentChatClient(candidateChatModel, projectWorkflowTools, taskTools, scriptTools);
    }

    private ChatClient buildConverterBuildSubAgentChatClient(
        ChatModel chatModel, ProjectWorkflowTools projectWorkflowTools, TaskTools taskTools,
        ScriptTools scriptTools) {

        return ChatClient.builder(chatModel)
            .defaultSystem(converterBuildSystemPrompt)
            .defaultTools(
                projectWorkflowTools, taskTools, scriptTools, workflowValidatorTools, workflowInstructionTools)
            .build();
    }

    @Bean
    ChatClient clusterElementAskSubAgentChatClient(
        ChatModel chatModel, ReadProjectWorkflowTools readProjectWorkflowTools,
        ComponentTools componentTools, TaskTools taskTools, Optional<FirecrawlTools> firecrawlTools,
        Optional<BraveWebSearchTools> braveWebSearchTools) {

        return buildClusterElementAskSubAgentChatClient(
            chatModel, readProjectWorkflowTools, componentTools, taskTools, firecrawlTools, braveWebSearchTools);
    }

    @Bean
    AgentToolChatClientFactory clusterElementAskSubAgentChatClientFactory(
        @Qualifier("clusterElementAskSubAgentChatClient") ChatClient clusterElementAskSubAgentChatClient,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools, TaskTools taskTools,
        Optional<FirecrawlTools> firecrawlTools, Optional<BraveWebSearchTools> braveWebSearchTools) {

        return candidateChatModel -> candidateChatModel == null
            ? clusterElementAskSubAgentChatClient
            : buildClusterElementAskSubAgentChatClient(
                candidateChatModel, readProjectWorkflowTools, componentTools, taskTools, firecrawlTools,
                braveWebSearchTools);
    }

    private ChatClient buildClusterElementAskSubAgentChatClient(
        ChatModel chatModel, ReadProjectWorkflowTools readProjectWorkflowTools,
        ComponentTools componentTools, TaskTools taskTools, Optional<FirecrawlTools> firecrawlTools,
        Optional<BraveWebSearchTools> braveWebSearchTools) {

        ChatClient.Builder builder = ChatClient.builder(chatModel)
            .defaultSystem(clusterElementAskSystemPrompt);

        List<Object> tools = new ArrayList<>(
            List.of(
                readProjectWorkflowTools, componentTools, taskTools, workflowValidatorTools,
                workflowInstructionTools));

        firecrawlTools.ifPresent(tools::add);
        braveWebSearchTools.ifPresent(tools::add);

        builder.defaultTools(tools.toArray());

        return builder.build();
    }

    @Bean
    ChatClient clusterElementBuildSubAgentChatClient(
        ChatModel chatModel, ClusterElementTools clusterElementTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools, TaskTools taskTools) {

        return buildClusterElementBuildSubAgentChatClient(
            chatModel, clusterElementTools, readProjectWorkflowTools, componentTools, taskTools);
    }

    @Bean
    AgentToolChatClientFactory clusterElementBuildSubAgentChatClientFactory(
        @Qualifier("clusterElementBuildSubAgentChatClient") ChatClient clusterElementBuildSubAgentChatClient,
        ClusterElementTools clusterElementTools, ReadProjectWorkflowTools readProjectWorkflowTools,
        ComponentTools componentTools, TaskTools taskTools) {

        return candidateChatModel -> candidateChatModel == null
            ? clusterElementBuildSubAgentChatClient
            : buildClusterElementBuildSubAgentChatClient(
                candidateChatModel, clusterElementTools, readProjectWorkflowTools, componentTools, taskTools);
    }

    private ChatClient buildClusterElementBuildSubAgentChatClient(
        ChatModel chatModel, ClusterElementTools clusterElementTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ComponentTools componentTools, TaskTools taskTools) {

        return ChatClient.builder(chatModel)
            .defaultSystem(clusterElementBuildSystemPrompt)
            .defaultTools(
                readProjectWorkflowTools, clusterElementTools, componentTools, taskTools, workflowValidatorTools,
                workflowInstructionTools)
            .build();
    }

    @Bean
    ChatClient skillsAskSubAgentChatClient(
        ChatModel chatModel, ReadProjectTools readProjectTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ReadSkillsTools readSkillsTools,
        Optional<FirecrawlTools> firecrawlTools, Optional<BraveWebSearchTools> braveWebSearchTools) {

        return buildSkillsAskSubAgentChatClient(
            chatModel, readProjectTools, readProjectWorkflowTools, readSkillsTools, firecrawlTools,
            braveWebSearchTools);
    }

    @Bean
    AgentToolChatClientFactory skillsAskSubAgentChatClientFactory(
        @Qualifier("skillsAskSubAgentChatClient") ChatClient skillsAskSubAgentChatClient,
        ReadProjectTools readProjectTools, ReadProjectWorkflowTools readProjectWorkflowTools,
        ReadSkillsTools readSkillsTools, Optional<FirecrawlTools> firecrawlTools,
        Optional<BraveWebSearchTools> braveWebSearchTools) {

        return candidateChatModel -> candidateChatModel == null
            ? skillsAskSubAgentChatClient
            : buildSkillsAskSubAgentChatClient(
                candidateChatModel, readProjectTools, readProjectWorkflowTools, readSkillsTools, firecrawlTools,
                braveWebSearchTools);
    }

    private ChatClient buildSkillsAskSubAgentChatClient(
        ChatModel chatModel, ReadProjectTools readProjectTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, ReadSkillsTools readSkillsTools,
        Optional<FirecrawlTools> firecrawlTools, Optional<BraveWebSearchTools> braveWebSearchTools) {

        ChatClient.Builder builder = ChatClient.builder(chatModel)
            .defaultSystem(skillsAskSystemPrompt);

        List<Object> tools = new ArrayList<>(
            List.of(
                readSkillsTools, readProjectTools, readProjectWorkflowTools, workflowValidatorTools,
                workflowInstructionTools));

        firecrawlTools.ifPresent(tools::add);
        braveWebSearchTools.ifPresent(tools::add);

        builder.defaultTools(tools.toArray());

        return builder.build();
    }

    @Bean
    ChatClient skillsBuildSubAgentChatClient(
        ChatModel chatModel, ReadProjectTools readProjectTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, SkillsTools skillsTools,
        ComponentTools componentTools) {

        return buildSkillsBuildSubAgentChatClient(
            chatModel, readProjectTools, readProjectWorkflowTools, skillsTools, componentTools);
    }

    @Bean
    AgentToolChatClientFactory skillsBuildSubAgentChatClientFactory(
        @Qualifier("skillsBuildSubAgentChatClient") ChatClient skillsBuildSubAgentChatClient,
        ReadProjectTools readProjectTools, ReadProjectWorkflowTools readProjectWorkflowTools,
        SkillsTools skillsTools, ComponentTools componentTools) {

        return candidateChatModel -> candidateChatModel == null
            ? skillsBuildSubAgentChatClient
            : buildSkillsBuildSubAgentChatClient(
                candidateChatModel, readProjectTools, readProjectWorkflowTools, skillsTools, componentTools);
    }

    private ChatClient buildSkillsBuildSubAgentChatClient(
        ChatModel chatModel, ReadProjectTools readProjectTools,
        ReadProjectWorkflowTools readProjectWorkflowTools, SkillsTools skillsTools,
        ComponentTools componentTools) {

        return ChatClient.builder(chatModel)
            .defaultSystem(skillsBuildSystemPrompt)
            .defaultTools(
                skillsTools, readProjectTools, readProjectWorkflowTools, componentTools, workflowValidatorTools,
                workflowInstructionTools)
            .build();
    }

    @Bean
    ChatClient workflowExecutionBuildSubAgentChatClient(
        ChatModel chatModel, WorkflowExecutionTools workflowExecutionTools, ProjectWorkflowTools projectWorkflowTools,
        ScriptTools scriptTools, TaskTools taskTools) {

        return buildWorkflowExecutionBuildSubAgentChatClient(
            chatModel, workflowExecutionTools, projectWorkflowTools, scriptTools, taskTools);
    }

    @Bean
    AgentToolChatClientFactory workflowExecutionBuildSubAgentChatClientFactory(
        @Qualifier("workflowExecutionBuildSubAgentChatClient") ChatClient workflowExecutionBuildSubAgentChatClient,
        WorkflowExecutionTools workflowExecutionTools, ProjectWorkflowTools projectWorkflowTools,
        ScriptTools scriptTools, TaskTools taskTools) {

        return candidateChatModel -> candidateChatModel == null
            ? workflowExecutionBuildSubAgentChatClient
            : buildWorkflowExecutionBuildSubAgentChatClient(
                candidateChatModel, workflowExecutionTools, projectWorkflowTools, scriptTools, taskTools);
    }

    private ChatClient buildWorkflowExecutionBuildSubAgentChatClient(
        ChatModel chatModel, WorkflowExecutionTools workflowExecutionTools, ProjectWorkflowTools projectWorkflowTools,
        ScriptTools scriptTools, TaskTools taskTools) {

        return ChatClient.builder(chatModel)
            .defaultSystem(workflowExecutionBuildSystemPrompt)
            .defaultTools(
                workflowExecutionTools, projectWorkflowTools, scriptTools, taskTools, workflowValidatorTools,
                workflowInstructionTools)
            .build();
    }

    private String getSystemPrompt(Resource systemPromptResource) {
        try {
            InputStream inputStream = systemPromptResource.getInputStream();

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read system prompt resource: " + systemPromptResource.getDescription(), exception);
        }
    }
}
