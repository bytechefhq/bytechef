/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.agent;

import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AGENT_UUID_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AI_AGENT_NODE_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AI_AGENT_UTILS_COMPONENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_COMPONENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_TOOL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_TOOL_GATE_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.ASK_USER_QUESTION_TOOL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AUTO_MEMORY_TOOL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CALL_AI_AGENT_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_CHAT_MEMORY;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_MODEL;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_RAG;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_TOOLS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_VECTOR_STORE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.KNOWLEDGE_BASE_ID_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MODEL_PARAM_WEB_SEARCH;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILLS_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILLS_TOOL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILL_MANAGEMENT_ACTION_NAMES;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.WORKFLOW_COMPONENT;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Approval;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Block;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Kind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Tool;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermissions;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppAgentAbilitiesReader {

    private static final Logger log = LoggerFactory.getLogger(AppAgentAbilitiesReader.class);

    private static final String AGENT_LABEL = "Agent";
    private static final String ALWAYS = "true";
    private static final Set<String> CLUSTER_KEYS_WITHOUT_TOOLS = Set.of(
        "approvalChannels", "chatMemory", "checkForViolations", "dataSource", "documentJoiner", "embedding",
        "guardrails", "model", "processor", "queryAugmenter", "queryExpander", "rag", "sanitizeText",
        "typingIndicators", "vectorStore");
    private static final String KNOWLEDGE_BASE_LABEL = "Knowledge base";
    private static final String MODEL_WEB_SEARCH_LABEL = "Web search by the model";

    private final AiAgentService aiAgentService;
    private final AiSkillService aiSkillService;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentDefinitionService componentDefinitionService;
    private final ComponentRuleService componentRuleService;
    private final ComponentRuleSettingsService componentRuleSettingsService;
    private final ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public AppAgentAbilitiesReader(
        AiAgentService aiAgentService, AiSkillService aiSkillService,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService, ComponentRuleService componentRuleService,
        ComponentRuleSettingsService componentRuleSettingsService,
        ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.aiAgentService = aiAgentService;
        this.aiSkillService = aiSkillService;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentDefinitionService = componentDefinitionService;
        this.componentRuleService = componentRuleService;
        this.componentRuleSettingsService = componentRuleSettingsService;
        this.knowledgeBaseServiceProvider = knowledgeBaseServiceProvider;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    public Optional<String> fetchPublishedWorkflowId(Project project, String workflowUuid) {
        return isPublished(project, workflowUuid)
            ? Optional.of(projectWorkflowService.getLastPublishedWorkflowId(workflowUuid)) : Optional.empty();
    }

    public AppAgentAbilitiesDTO read(
        long workspaceId, String workflowId, Source source, Predicate<Project> agentVisible) {

        AgentDefinition agentDefinition = readDefinition(workflowId);

        ClusterElementMap clusterElementMap = agentDefinition.clusterElementMap();

        if (clusterElementMap == null) {
            return agentDefinition.failed()
                ? AppAgentAbilitiesDTO.unreadable(agentDefinition.label())
                : AppAgentAbilitiesDTO.unavailable(agentDefinition.label());
        }

        Reading reading = new Reading(workspaceId, agentVisible);

        projectWorkflowService.fetchWorkflowProjectWorkflow(workflowId)
            .map(ProjectWorkflow::getUuidAsString)
            .ifPresent(reading.visitedWorkflowUuids::add);

        addAgent(reading, clusterElementMap, Caller.NONE);

        return new AppAgentAbilitiesDTO(
            State.AVAILABLE, source, agentDefinition.label(), clusterElementMap.get(CLUSTER_KEY_CHAT_MEMORY) != null,
            reading.mayAskByItself, reading.notesAndSkillChangesOff, reading.rulesRead, reading.tools);
    }

    private void addAgent(Reading reading, ClusterElementMap clusterElementMap, Caller caller) {
        for (ClusterElement clusterElement : getClusterElements(clusterElementMap, CLUSTER_KEY_TOOLS)) {
            addTool(reading, clusterElement, false, caller);
        }

        for (ClusterElement clusterElement : getClusterElements(clusterElementMap, CLUSTER_KEY_MODEL)) {
            Map<String, ?> parameters = clusterElement.getParameters();

            if (Boolean.TRUE.equals(parameters.get(MODEL_PARAM_WEB_SEARCH))) {
                reading.add(
                    Kind.TOOL, MODEL_WEB_SEARCH_LABEL, clusterElement, Restriction.NONE, caller, State.AVAILABLE);
            }
        }

        for (ClusterElement clusterElement : getClusterElements(clusterElementMap, CLUSTER_KEY_RAG)) {
            addKnowledgeBase(reading, clusterElement, caller);
        }

        addUnknownElements(reading, clusterElementMap, false, caller);
    }

    private void addCalledAgent(
        Reading reading, ClusterElement clusterElement, Restriction restriction, Caller caller) {

        AiAgent aiAgent = fetchAgent(clusterElement).orElse(null);

        if (aiAgent == null) {
            reading.add(Kind.AGENT, AGENT_LABEL, clusterElement, restriction, caller, State.UNAVAILABLE);

            return;
        }

        Project project = projectService.fetchProject(aiAgentService.getProjectId(aiAgent))
            .orElse(null);

        if (project == null || !Objects.equals(project.getWorkspaceId(), reading.workspaceId)) {
            reading.add(Kind.AGENT, AGENT_LABEL, clusterElement, restriction, caller, State.UNAVAILABLE);

            return;
        }

        String title = aiAgent.getTitle();

        if (!reading.agentVisible.test(project)) {
            reading.add(Kind.AGENT, title, clusterElement, restriction, caller, State.HIDDEN);

            return;
        }

        String workflowUuid = String.valueOf(aiAgent.getProjectWorkflowUuid());

        if (reading.visitedWorkflowUuids.contains(workflowUuid)) {
            reading.add(Kind.AGENT, title, clusterElement, restriction, caller, State.AVAILABLE);

            return;
        }

        AgentDefinition agentDefinition = fetchPublishedWorkflowId(project, workflowUuid)
            .map(this::readDefinition)
            .orElse(AgentDefinition.MISSING);

        ClusterElementMap clusterElementMap = agentDefinition.clusterElementMap();

        if (clusterElementMap == null) {
            reading.add(
                Kind.AGENT, title, clusterElement, restriction, caller,
                agentDefinition.failed() ? State.UNREADABLE : State.UNAVAILABLE);

            return;
        }

        reading.visitedWorkflowUuids.add(workflowUuid);
        reading.add(Kind.AGENT, title, clusterElement, restriction, caller, State.AVAILABLE);

        addAgent(reading, clusterElementMap, new Caller(title, caller.depth() + 1));
    }

    private void addKnowledgeBase(Reading reading, ClusterElement clusterElement, Caller caller) {
        String label = KNOWLEDGE_BASE_LABEL;

        for (ClusterElement vectorStore : getClusterElements(
            ClusterElementMap.of(clusterElement.getExtensions()), CLUSTER_KEY_VECTOR_STORE)) {

            Map<String, ?> parameters = vectorStore.getParameters();

            label = toId(parameters.get(KNOWLEDGE_BASE_ID_PARAM))
                .map(this::getKnowledgeBaseName)
                .orElse(KNOWLEDGE_BASE_LABEL);
        }

        reading.add(Kind.KNOWLEDGE_BASE, label, clusterElement, Restriction.NONE, caller, State.AVAILABLE);
    }

    private void addSkills(Reading reading, ClusterElement clusterElement, Caller caller) {
        Map<String, ?> parameters = clusterElement.getParameters();

        if (!(parameters.get(SKILLS_PARAM) instanceof List<?> skillIds)) {
            return;
        }

        for (Object skillId : skillIds) {
            toId(skillId)
                .flatMap(aiSkillService::fetchAiSkill)
                .map(AiSkill::getName)
                .ifPresent(name -> reading.add(
                    Kind.SKILL, name, clusterElement, Restriction.NONE, caller, State.AVAILABLE));
        }
    }

    private void addTool(
        Reading reading, ClusterElement clusterElement, boolean gated, Caller caller) {

        String componentName = clusterElement.getComponentName();
        String name = clusterElement.getClusterElementName();
        ClusterElementMap nestedElementMap = ClusterElementMap.of(clusterElement.getExtensions());

        List<ClusterElement> nestedElements = getClusterElements(nestedElementMap, CLUSTER_KEY_TOOLS);

        if (AI_AGENT_UTILS_COMPONENT.equals(componentName)) {
            if (APPROVAL_TOOL_GATE_ELEMENT_NAME.equals(name)) {
                for (ClusterElement nestedElement : nestedElements) {
                    addTool(reading, nestedElement, true, caller);
                }

                addUnknownElements(reading, nestedElementMap, true, caller);

                return;
            }

            if (SKILLS_TOOL_ELEMENT_NAME.equals(name)) {
                addSkills(reading, clusterElement, caller);

                return;
            }

            if (ASK_USER_QUESTION_TOOL_ELEMENT_NAME.equals(name)) {
                return;
            }

            if (AUTO_MEMORY_TOOL_ELEMENT_NAME.equals(name) || SKILL_MANAGEMENT_ACTION_NAMES.contains(name)) {
                reading.notesAndSkillChangesOff = true;

                return;
            }
        }

        if (APPROVAL_COMPONENT.equals(componentName) && APPROVAL_TOOL_ELEMENT_NAME.equals(name)) {
            reading.mayAskByItself = true;

            return;
        }

        Restriction restriction = getRestriction(reading, clusterElement, gated);

        if (WORKFLOW_COMPONENT.equals(componentName) && CALL_AI_AGENT_ELEMENT_NAME.equals(name)) {
            addCalledAgent(reading, clusterElement, restriction, caller);

            return;
        }

        if (McpToolPermissions.isMcpClientElement(componentName, name)) {
            String label = clusterElement.getLabel();

            reading.add(
                Kind.MCP_SERVER, label == null ? clusterElement.getWorkflowNodeName() : label, clusterElement,
                restriction, caller, State.AVAILABLE);

            return;
        }

        reading.add(Kind.TOOL, getToolLabel(clusterElement), clusterElement, restriction, caller, State.AVAILABLE);

        for (ClusterElement nestedElement : nestedElements) {
            addTool(reading, nestedElement, gated, caller);
        }

        addUnknownElements(reading, nestedElementMap, gated, caller);
    }

    private void addUnknownElements(
        Reading reading, ClusterElementMap clusterElementMap, boolean gated, Caller caller) {

        for (String key : new TreeSet<>(clusterElementMap.keySet())) {
            if (CLUSTER_KEY_TOOLS.equals(key) || CLUSTER_KEYS_WITHOUT_TOOLS.contains(key)) {
                continue;
            }

            for (ClusterElement clusterElement : getClusterElements(clusterElementMap, key)) {
                addTool(reading, clusterElement, gated, caller);
            }
        }
    }

    private Optional<AiAgent> fetchAgent(ClusterElement clusterElement) {
        Map<String, ?> parameters = clusterElement.getParameters();

        try {
            return aiAgentService.fetchAgentByUuid(UUID.fromString(String.valueOf(parameters.get(AGENT_UUID_PARAM))));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ClusterElement> getClusterElements(ClusterElementMap clusterElementMap, String key) {
        Object value = clusterElementMap.get(key);

        if (value instanceof ClusterElement clusterElement) {
            return List.of(clusterElement);
        }

        return value instanceof List<?> ? (List<ClusterElement>) value : List.of();
    }

    private String getKnowledgeBaseName(long knowledgeBaseId) {
        KnowledgeBaseService knowledgeBaseService = knowledgeBaseServiceProvider.getIfAvailable();

        if (knowledgeBaseService == null) {
            return KNOWLEDGE_BASE_LABEL;
        }

        List<KnowledgeBase> knowledgeBases = knowledgeBaseService.getKnowledgeBases(List.of(knowledgeBaseId));

        return knowledgeBases.stream()
            .map(KnowledgeBase::getName)
            .findFirst()
            .orElse(KNOWLEDGE_BASE_LABEL);
    }

    private Restriction getRestriction(Reading reading, ClusterElement clusterElement, boolean gated) {
        String componentName = clusterElement.getComponentName();
        String name = clusterElement.getClusterElementName();
        Approval approval = Approval.NONE;
        Block block = Block.NEVER;

        if (gated) {
            boolean decidedPerTool = McpToolPermissions.isMcpClientElement(componentName, name) &&
                McpToolPermissions.isPermissionsMode(clusterElement.getParameters());

            approval = decidedPerTool ? Approval.MAY_ASK : Approval.ASKS;
        }

        for (ComponentRule componentRule : getRules(reading, componentName)) {
            if (componentRule.getPhase() != RulePhase.BEFORE || !componentRule.appliesToTool(name)) {
                continue;
            }

            String condition = componentRule.getCondition();

            boolean always = ALWAYS.equalsIgnoreCase(condition.trim());

            if (componentRule.getRuleAction() == RuleAction.REQUIRE_APPROVAL) {
                approval = max(approval, always ? Approval.ASKS : Approval.MAY_ASK);
            } else if (componentRule.getRuleAction() == RuleAction.BLOCK) {
                block = max(block, always ? Block.ALWAYS : Block.MAY);
            }
        }

        return new Restriction(approval, block);
    }

    private List<ComponentRule> getRules(Reading reading, String componentName) {
        List<ComponentRule> componentRules = reading.componentRules.get(componentName);

        if (componentRules == null) {
            componentRules = readRules(reading, componentName);

            reading.componentRules.put(componentName, componentRules);
        }

        return componentRules;
    }

    private String getToolLabel(ClusterElement clusterElement) {
        String componentName = clusterElement.getComponentName();
        String name = clusterElement.getClusterElementName();

        try {
            String componentTitle = componentDefinitionService
                .fetchComponentDefinition(componentName, clusterElement.getComponentVersion())
                .map(ComponentDefinition::getTitle)
                .orElse(componentName);

            ClusterElementDefinition clusterElementDefinition =
                clusterElementDefinitionService.getClusterElementDefinition(
                    componentName, clusterElement.getComponentVersion(), name);

            String title = clusterElementDefinition == null ? null : clusterElementDefinition.getTitle();

            return componentTitle + ": " + (title == null ? name : title);
        } catch (RuntimeException exception) {
            log.debug("Could not read the definition of the tool {}/{}", componentName, name, exception);

            return componentName + ": " + name;
        }
    }

    private boolean isPublished(Project project, String workflowUuid) {
        for (ProjectVersion projectVersion : project.getProjectVersions()) {
            if (projectVersion.getStatus() != Status.PUBLISHED) {
                continue;
            }

            Optional<ProjectWorkflow> projectWorkflowOptional = projectWorkflowService.fetchProjectWorkflow(
                project.getId(), projectVersion.getVersion(), workflowUuid);

            if (projectWorkflowOptional.isPresent()) {
                return true;
            }
        }

        return false;
    }

    private static <T extends Comparable<? super T>> T max(T first, T second) {
        return first.compareTo(second) >= 0 ? first : second;
    }

    private AgentDefinition readDefinition(String workflowId) {
        String label = null;

        try {
            Workflow workflow = workflowService.fetchWorkflow(workflowId)
                .orElse(null);

            if (workflow == null) {
                return AgentDefinition.MISSING;
            }

            label = workflow.getLabel();

            for (WorkflowTask workflowTask : workflow.getTasks()) {
                if (AI_AGENT_NODE_NAME.equals(workflowTask.getName())) {
                    return new AgentDefinition(
                        label, ClusterElementMap.of(workflowTask.getExtensions()), false);
                }
            }
        } catch (RuntimeException exception) {
            log.warn("Could not read the agent of the workflow {}", workflowId, exception);

            return new AgentDefinition(label, null, true);
        }

        return new AgentDefinition(label, null, false);
    }

    private List<ComponentRule> readRules(Reading reading, String componentName) {
        try {
            List<ComponentRule> componentRules = componentRuleService.getEnabledComponentRules(
                componentName, reading.workspaceId);

            if (componentRules.isEmpty()) {
                return List.of();
            }

            ComponentRuleSettings componentRuleSettings = componentRuleSettingsService.getSettings(
                reading.workspaceId);

            return componentRuleSettings.observeMode() ? List.of() : componentRules;
        } catch (RuntimeException exception) {
            log.warn("Could not read the agent rules of the component {}", componentName, exception);

            reading.rulesRead = false;

            return List.of();
        }
    }

    private static Optional<Long> toId(@Nullable Object value) {
        try {
            return value == null ? Optional.empty() : Optional.of(Long.valueOf(String.valueOf(value)));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    private record AgentDefinition(
        @Nullable String label, @Nullable ClusterElementMap clusterElementMap, boolean failed) {

        private static final AgentDefinition MISSING = new AgentDefinition(null, null, false);
    }

    private record Caller(@Nullable String agent, int depth) {

        private static final Caller NONE = new Caller(null, 0);
    }

    private static final class Reading {

        private final Predicate<Project> agentVisible;
        private final Map<String, List<ComponentRule>> componentRules = new HashMap<>();
        private boolean mayAskByItself;
        private boolean notesAndSkillChangesOff;
        private boolean rulesRead = true;
        private final List<Tool> tools = new ArrayList<>();
        private final Set<String> visitedWorkflowUuids = new HashSet<>();
        private final Long workspaceId;

        private Reading(long workspaceId, Predicate<Project> agentVisible) {
            this.agentVisible = agentVisible;
            this.workspaceId = workspaceId;
        }

        private void add(
            Kind kind, String label, ClusterElement clusterElement, Restriction restriction,
            Caller caller, State state) {

            tools.add(
                new Tool(
                    kind, label, clusterElement.getComponentName(), clusterElement.getClusterElementName(),
                    restriction.approval(), restriction.block(), caller.agent(), caller.depth(), state));
        }
    }

    private record Restriction(Approval approval, Block block) {

        private static final Restriction NONE = new Restriction(Approval.NONE, Block.NEVER);
    }
}
