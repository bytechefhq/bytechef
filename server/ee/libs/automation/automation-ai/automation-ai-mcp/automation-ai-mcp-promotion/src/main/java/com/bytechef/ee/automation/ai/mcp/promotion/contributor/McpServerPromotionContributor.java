/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.promotion.contributor;

import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.service.McpComponentRoleService;
import com.bytechef.ee.automation.configuration.promotion.connection.PromotionConnectionScope;
import com.bytechef.ee.automation.configuration.promotion.connection.WorkspaceConnectionEnvironmentMapper;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter.AiServerProjectStore;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter.SourceProjectView;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter.TargetProject;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SourceBinding;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SyncResult;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectWorkflowMappingReconciler.Mapping;
import com.bytechef.ee.automation.configuration.promotion.deployment.PromotionPreviews;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.ExistingTargetConnectionMap;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.ee.automation.promotion.util.PromotionEnvironmentUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.facade.McpServerFacade;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.tag.domain.Tag;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class McpServerPromotionContributor implements EnvironmentPromotionContributor {

    public static final String RESOURCE_TYPE = "MCP_SERVER";

    private static final String COMPONENT_ASSET_TYPE = "MCP_COMPONENT";
    private static final String PROJECT_ASSET_TYPE = "MCP_PROJECT";
    private static final String SERVER_KIND = "MCP server";
    private static final String TOOL_ASSET_TYPE = "MCP_TOOL";
    private static final String WORKSPACE_MEMBER_MANAGE = "WORKSPACE_MEMBER_MANAGE";

    private final WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper;
    private final ConnectionService connectionService;
    private final McpComponentRoleService mcpComponentRoleService;
    private final McpComponentService mcpComponentService;
    private final McpProjectFacade mcpProjectFacade;
    private final McpProjectService mcpProjectService;
    private final McpProjectWorkflowService mcpProjectWorkflowService;
    private final McpServerFacade mcpServerFacade;
    private final McpServerService mcpServerService;
    private final McpToolService mcpToolService;
    private final PermissionService permissionService;
    private final ProjectDeploymentPromoter projectDeploymentPromoter;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectService projectService;
    private final AiServerProjectPromoter aiServerProjectPromoter;
    private final String publicUrl;
    private final WorkspaceMcpServerFacade workspaceMcpServerFacade;
    private final WorkspaceMcpServerService workspaceMcpServerService;

    @SuppressFBWarnings("EI")
    public McpServerPromotionContributor(
        ApplicationProperties applicationProperties,
        WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper,
        ConnectionService connectionService, McpComponentRoleService mcpComponentRoleService,
        McpComponentService mcpComponentService, McpProjectFacade mcpProjectFacade,
        McpProjectService mcpProjectService, McpProjectWorkflowService mcpProjectWorkflowService,
        McpServerFacade mcpServerFacade, McpServerService mcpServerService, McpToolService mcpToolService,
        PermissionService permissionService, ProjectDeploymentPromoter projectDeploymentPromoter,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectService projectService,
        AiServerProjectPromoter aiServerProjectPromoter,
        WorkspaceMcpServerFacade workspaceMcpServerFacade, WorkspaceMcpServerService workspaceMcpServerService) {

        this.workspaceConnectionEnvironmentMapper = workspaceConnectionEnvironmentMapper;
        this.connectionService = connectionService;
        this.mcpComponentRoleService = mcpComponentRoleService;
        this.mcpComponentService = mcpComponentService;
        this.mcpProjectFacade = mcpProjectFacade;
        this.mcpProjectService = mcpProjectService;
        this.mcpProjectWorkflowService = mcpProjectWorkflowService;
        this.mcpServerFacade = mcpServerFacade;
        this.mcpServerService = mcpServerService;
        this.mcpToolService = mcpToolService;
        this.permissionService = permissionService;
        this.projectDeploymentPromoter = projectDeploymentPromoter;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectService = projectService;
        this.aiServerProjectPromoter = aiServerProjectPromoter;
        this.publicUrl = applicationProperties.getPublicUrl();
        this.workspaceMcpServerFacade = workspaceMcpServerFacade;
        this.workspaceMcpServerService = workspaceMcpServerService;
    }

    @Override
    public String getResourceType() {
        return RESOURCE_TYPE;
    }

    @Override
    public PlatformType getPlatformType() {
        return PlatformType.AUTOMATION;
    }

    @Override
    @PreAuthorize("hasPermission(@mcpServerPromotionAuthorizer.workspaceIdOfMcpServer(#sourceId), 'Workspace', 'MCP_CREATE')")
    @Transactional(readOnly = true)
    public EnvironmentPromotionPreview preview(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        McpServer source = loadSource(sourceId, sourceEnvironment, targetEnvironment);

        long workspaceId = getWorkspaceId(sourceId);

        List<SourceProject> sourceProjects = sourceProjects(source);

        validatePromotable(sourceProjects);

        Optional<McpServer> existingMcpServer = findTarget(source, workspaceId, targetEnvironment);
        List<String> warnings = new ArrayList<>();

        AiServerProjectPromoter.addAmbiguousSourceProjectWarnings(
            warnings, sourceProjectDeployments(sourceProjects), SERVER_KIND);

        Map<Long, Deque<TargetProject>> targetProjectsByProjectId;

        if (existingMcpServer.isPresent()) {
            targetProjectsByProjectId = targetProjects(existingMcpServer.get());

            AiServerProjectPromoter.addAmbiguousTargetProjectWarnings(
                warnings, targetProjectsByProjectId, SERVER_KIND);
        } else {
            targetProjectsByProjectId = new LinkedHashMap<>();

            if (mcpServerService.existsByNameAndEnvironment(source.getName(), targetEnvironment, source.getUuid())) {
                warnings.add(
                    "An MCP server named \"%s\" already exists in %s; rename one of them before promoting.".formatted(
                        source.getName(), PromotionEnvironmentUtils.displayName(targetEnvironment)));
            }

            warnings.add("The promoted server is created disabled; enable it after reviewing its connections.");
            warnings.add("A new server URL and secret key will be generated for the promoted server.");
        }

        List<SourceBinding> sourceBindings = sourceBindings(sourceProjects);

        List<McpComponent> sourceMcpComponents = mcpComponentService.getMcpServerMcpComponents(sourceId);
        Map<Long, Long> suggestedMappings = workspaceConnectionEnvironmentMapper.suggest(
            workspaceId, sourceConnectionIds(sourceBindings, sourceMcpComponents), targetEnvironment);
        ComponentMatching componentMatching = matchComponents(
            sourceMcpComponents, existingMcpServer.orElse(null), suggestedMappings);
        ExistingTargetConnectionMap existingTargetConnectionMap = existingTargetConnectionMap(
            sourceProjects, targetProjectsByProjectId, componentMatching);
        List<PromotionChange> changes =
            predictChanges(sourceProjects, componentMatching, existingMcpServer.orElse(null));

        Map<Long, List<String>> componentUsages = new LinkedHashMap<>();

        for (ComponentMatch componentMatch : componentMatching.componentMatches()) {
            Long sourceConnectionId = componentMatch.sourceMcpComponent()
                .getConnectionId();

            if (sourceConnectionId != null) {
                componentUsages.putIfAbsent(sourceConnectionId, List.of());
            }
        }

        warnings.addAll(
            aiServerProjectPromoter.predictMissingConnectionWarnings(
                sourceProjectViews(sourceProjects), targetProjectsByProjectId, existingTargetConnectionMap,
                suggestedMappings));

        Map<ComponentMatch, Long> componentConnectionIds = resolveComponentConnectionIds(
            componentMatching, Map.of(), existingTargetConnectionMap, suggestedMappings);

        for (ComponentMatch componentMatch : unconnectedComponentMatches(componentMatching, componentConnectionIds)) {
            McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();

            warnings.add(
                "Component %s will be saved without a connection unless one is chosen".formatted(
                    sourceMcpComponent.getComponentName()));
        }

        RolePromotion rolePromotion = createRolePromotion(componentMatching, workspaceId, targetEnvironment);

        for (ComponentMatch componentMatch : componentMatching.componentMatches()) {
            rolePromotion.warning(componentMatch, componentConnectionIds.get(componentMatch))
                .ifPresent(warnings::add);
        }

        return new EnvironmentPromotionPreview(
            RESOURCE_TYPE, sourceId, source.getEnvironment(), targetEnvironment,
            existingMcpServer.map(McpServer::getId)
                .orElse(null),
            existingMcpServer.map(McpServer::getName)
                .orElse(null),
            PromotionPreviews.connectionMappings(
                sourceBindings, existingTargetConnectionMap, componentUsages, connectionService,
                workspaceConnectionEnvironmentMapper.candidatesLookup(workspaceId, targetEnvironment)),
            warnings, changes, PromotionChangeHashes.destructiveChangesHash(changes));
    }

    @Override
    @PreAuthorize("hasPermission(@mcpServerPromotionAuthorizer.workspaceIdOfMcpServer(#sourceId), 'Workspace', 'MCP_CREATE')")
    @Transactional
    public EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

        McpServer source = loadSource(sourceId, sourceEnvironment, targetEnvironment);

        long workspaceId = getWorkspaceId(sourceId);

        List<SourceProject> sourceProjects = sourceProjects(source);

        validatePromotable(sourceProjects);

        List<SourceBinding> sourceBindings = sourceBindings(sourceProjects);

        List<McpComponent> sourceMcpComponents = mcpComponentService.getMcpServerMcpComponents(sourceId);
        Set<Long> sourceConnectionIds = sourceConnectionIds(sourceBindings, sourceMcpComponents);

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(sourceConnectionIds, connectionMappings);

        Map<Long, Long> requestedMappings = workspaceConnectionEnvironmentMapper.validate(
            workspaceId, targetEnvironment, connectionMappings);
        Map<Long, Long> suggestedMappings = workspaceConnectionEnvironmentMapper.suggest(
            workspaceId, sourceConnectionIds, targetEnvironment);

        Optional<McpServer> existingMcpServer = findTarget(source, workspaceId, targetEnvironment);
        ComponentMatching componentMatching =
            matchComponents(sourceMcpComponents, existingMcpServer.orElse(null), suggestedMappings);
        List<PromotionChange> changes =
            predictChanges(sourceProjects, componentMatching, existingMcpServer.orElse(null));

        PromotionChangeHashes.checkNotStale(
            expectedDestructiveChangesHash, PromotionChangeHashes.destructiveChangesHash(changes));

        boolean created = existingMcpServer.isEmpty();
        McpServer target =
            existingMcpServer.orElseGet(() -> createTargetServer(source, workspaceId, targetEnvironment));

        long targetId = Objects.requireNonNull(target.getId(), "id");

        Map<Long, Deque<TargetProject>> targetProjectsByProjectId =
            created ? new LinkedHashMap<>() : targetProjects(target);
        ExistingTargetConnectionMap existingTargetConnectionMap = existingTargetConnectionMap(
            sourceProjects, targetProjectsByProjectId, componentMatching);
        Set<Long> unresolvedConnectionIds = new LinkedHashSet<>();
        List<String> warnings = new ArrayList<>();

        for (SourceProject sourceProject : sourceProjects) {
            SyncResult syncResult = aiServerProjectPromoter.promoteProject(
                sourceProjectView(sourceProject), targetId, targetProjectsByProjectId, requestedMappings,
                existingTargetConnectionMap, suggestedMappings, aiServerProjectStore());

            unresolvedConnectionIds.addAll(syncResult.unresolvedConnectionIds());
            warnings.addAll(syncResult.warnings());
        }

        for (Deque<TargetProject> staleTargetProjects : targetProjectsByProjectId.values()) {
            for (TargetProject staleTargetProject : staleTargetProjects) {
                mcpProjectFacade.deleteMcpProject(staleTargetProject.id());
            }
        }

        Map<ComponentMatch, Long> componentConnectionIds = resolveComponentConnectionIds(
            componentMatching, requestedMappings, existingTargetConnectionMap, suggestedMappings);

        RolePromotion rolePromotion = createRolePromotion(componentMatching, workspaceId, targetEnvironment);

        warnings.addAll(reconcileComponents(componentMatching, targetId, componentConnectionIds, rolePromotion));

        for (ComponentMatch componentMatch : unconnectedComponentMatches(componentMatching, componentConnectionIds)) {
            McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();

            unresolvedConnectionIds.add(Objects.requireNonNull(sourceMcpComponent.getConnectionId(), "connectionId"));
            warnings.add(
                "Component %s needs a connection in the target and was saved without one".formatted(
                    sourceMcpComponent.getComponentName()));
        }

        return new EnvironmentPromotionResult(
            targetId, created, getTargetUrl(targetId), List.copyOf(unresolvedConnectionIds), warnings);
    }

    private List<PromotionChange> predictChanges(
        List<SourceProject> sourceProjects, ComponentMatching componentMatching, @Nullable McpServer targetMcpServer) {

        Map<Long, Deque<TargetProject>> targetProjectsByProjectId =
            targetMcpServer == null ? new LinkedHashMap<>() : targetProjects(targetMcpServer);

        List<PromotionChange> changes = new ArrayList<>(
            aiServerProjectPromoter.predictProjectChanges(
                sourceProjectViews(sourceProjects), targetProjectsByProjectId, PROJECT_ASSET_TYPE, this::getProjectName,
                aiServerProjectStore()));

        for (ComponentMatch componentMatch : componentMatching.componentMatches()) {
            McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();
            McpComponent targetMcpComponent = componentMatch.targetMcpComponent();
            String changeKey = componentMatch.changeKey();

            List<McpTool> sourceMcpTools = mcpToolService.getMcpComponentMcpTools(
                Objects.requireNonNull(sourceMcpComponent.getId(), "id"));

            if (targetMcpComponent == null) {
                changes.add(componentChange(Kind.CREATE, sourceMcpComponent, changeKey));

                for (McpTool sourceMcpTool : sourceMcpTools) {
                    changes.add(toolChange(Kind.CREATE, sourceMcpTool, changeKey));
                }

                continue;
            }

            List<McpTool> targetMcpTools = mcpToolService.getMcpComponentMcpTools(
                Objects.requireNonNull(targetMcpComponent.getId(), "id"));

            changes.addAll(predictToolChanges(sourceMcpTools, targetMcpTools, changeKey));
        }

        for (StaleComponent staleComponent : componentMatching.staleComponents()) {
            changes.add(componentChange(Kind.DELETE, staleComponent.mcpComponent(), staleComponent.changeKey()));
        }

        return changes;
    }

    private static List<PromotionChange> predictToolChanges(
        List<McpTool> sourceMcpTools, List<McpTool> targetMcpTools, String componentChangeKey) {

        Map<String, McpTool> targetMcpToolsByName = new LinkedHashMap<>();

        for (McpTool targetMcpTool : targetMcpTools) {
            targetMcpToolsByName.putIfAbsent(targetMcpTool.getName(), targetMcpTool);
        }

        List<PromotionChange> changes = new ArrayList<>();

        for (McpTool sourceMcpTool : sourceMcpTools) {
            McpTool targetMcpTool = targetMcpToolsByName.remove(sourceMcpTool.getName());

            if (targetMcpTool == null) {
                changes.add(toolChange(Kind.CREATE, sourceMcpTool, componentChangeKey));
            } else if (!Objects.equals(targetMcpTool.getParameters(), sourceMcpTool.getParameters())) {
                changes.add(toolChange(Kind.UPDATE, sourceMcpTool, componentChangeKey));
            }
        }

        for (McpTool staleMcpTool : targetMcpToolsByName.values()) {
            changes.add(toolChange(Kind.DELETE, staleMcpTool, componentChangeKey));
        }

        return changes;
    }

    private static PromotionChange componentChange(Kind kind, McpComponent mcpComponent, String changeKey) {
        return new PromotionChange(
            kind, COMPONENT_ASSET_TYPE, changeKey, null, mcpComponent.getComponentName(), null, kind == Kind.DELETE);
    }

    private static String componentChangeKey(ComponentKey componentKey, int ordinal) {
        String changeKey = componentKey.componentName() + "@" + componentKey.componentVersion();

        return ordinal == 1 ? changeKey : changeKey + "#" + ordinal;
    }

    private static PromotionChange toolChange(Kind kind, McpTool mcpTool, String componentChangeKey) {
        return new PromotionChange(
            kind, TOOL_ASSET_TYPE, mcpTool.getName(), componentChangeKey, mcpTool.getName(), null, kind == Kind.DELETE);
    }

    private String getProjectName(long projectId) {
        Project project = projectService.getProject(projectId);

        return project.getName();
    }

    private void validatePromotable(List<SourceProject> sourceProjects) {
        for (SourceProject sourceProject : sourceProjects) {
            ProjectDeployment sourceProjectDeployment = sourceProject.projectDeployment();

            projectDeploymentPromoter.validatePromotable(
                AiServerProjectPromoter.getProjectId(sourceProjectDeployment),
                sourceProjectDeployment.getProjectVersion());
        }
    }

    @Nullable
    private String getTargetUrl(long targetId) {
        try {
            return publicUrl + "/api/automation/" + mcpServerFacade.getMcpServerSecretKey(targetId) + "/mcp";
        } catch (AccessDeniedException accessDeniedException) {
            return null;
        }
    }

    private ExistingTargetConnectionMap existingTargetConnectionMap(
        List<SourceProject> sourceProjects, Map<Long, Deque<TargetProject>> targetProjectsByProjectId,
        ComponentMatching componentMatching) {

        ExistingTargetConnectionMap existingTargetConnectionMap = aiServerProjectPromoter.existingTargetConnectionMap(
            sourceProjectViews(sourceProjects), targetProjectsByProjectId);

        for (ComponentMatch componentMatch : componentMatching.componentMatches()) {
            McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();
            McpComponent targetMcpComponent = componentMatch.targetMcpComponent();

            Long sourceConnectionId = sourceMcpComponent.getConnectionId();
            Long targetConnectionId = targetMcpComponent == null ? null : targetMcpComponent.getConnectionId();

            if (sourceConnectionId != null && targetConnectionId != null) {
                existingTargetConnectionMap.add(sourceConnectionId, targetConnectionId);
            }
        }

        return existingTargetConnectionMap;
    }

    private static Map<ComponentMatch, Long> resolveComponentConnectionIds(
        ComponentMatching componentMatching, Map<Long, Long> requestedMappings,
        ExistingTargetConnectionMap existingTargetConnectionMap, Map<Long, Long> suggestedMappings) {

        Map<ComponentMatch, Long> componentConnectionIds = new HashMap<>();
        Map<ComponentKey, Set<Long>> usedConnectionIdsByKey = new HashMap<>();
        List<ComponentMatch> unconnectedComponentMatches = new ArrayList<>();

        for (ComponentMatch componentMatch : componentMatching.componentMatches()) {
            McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();
            McpComponent targetMcpComponent = componentMatch.targetMcpComponent();

            Long sourceConnectionId = sourceMcpComponent.getConnectionId();
            Long connectionId = sourceConnectionId == null ? null : requestedMappings.get(sourceConnectionId);

            if (connectionId == null && targetMcpComponent != null) {
                connectionId = targetMcpComponent.getConnectionId();
            }

            if (connectionId != null) {
                Set<Long> usedConnectionIds = usedConnectionIdsByKey.computeIfAbsent(
                    componentKey(sourceMcpComponent), componentKey -> new HashSet<>());

                usedConnectionIds.add(connectionId);

                componentConnectionIds.put(componentMatch, connectionId);
            } else if (sourceConnectionId != null) {
                unconnectedComponentMatches.add(componentMatch);
            }
        }

        for (ComponentMatch componentMatch : unconnectedComponentMatches) {
            McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();

            long sourceConnectionId = Objects.requireNonNull(sourceMcpComponent.getConnectionId(), "connectionId");

            Long connectionId = existingTargetConnectionMap.findTargetConnectionId(
                sourceConnectionId, suggestedMappings.get(sourceConnectionId));
            Set<Long> usedConnectionIds = usedConnectionIdsByKey.computeIfAbsent(
                componentKey(sourceMcpComponent), componentKey -> new HashSet<>());

            if (connectionId != null && usedConnectionIds.add(connectionId)) {
                componentConnectionIds.put(componentMatch, connectionId);
            }
        }

        return componentConnectionIds;
    }

    private static List<ComponentMatch> unconnectedComponentMatches(
        ComponentMatching componentMatching, Map<ComponentMatch, Long> componentConnectionIds) {

        List<ComponentMatch> componentMatches = componentMatching.componentMatches();

        return componentMatches.stream()
            .filter(componentMatch -> !componentConnectionIds.containsKey(componentMatch))
            .filter(componentMatch -> {
                McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();

                return sourceMcpComponent.getConnectionId() != null;
            })
            .toList();
    }

    private RolePromotion createRolePromotion(
        ComponentMatching componentMatching, long workspaceId, Environment targetEnvironment) {

        List<Long> mcpComponentIds = new ArrayList<>();

        for (ComponentMatch componentMatch : componentMatching.componentMatches()) {
            McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();
            McpComponent targetMcpComponent = componentMatch.targetMcpComponent();

            mcpComponentIds.add(sourceMcpComponent.getId());

            if (targetMcpComponent != null) {
                mcpComponentIds.add(targetMcpComponent.getId());
            }
        }

        return new RolePromotion(
            mcpComponentRoleService.getRequiredRoles(mcpComponentIds),
            permissionService.hasWorkspaceScope(workspaceId, WORKSPACE_MEMBER_MANAGE, targetEnvironment),
            PromotionEnvironmentUtils.displayName(targetEnvironment));
    }

    private List<String> reconcileComponents(
        ComponentMatching componentMatching, long targetId, Map<ComponentMatch, Long> componentConnectionIds,
        RolePromotion rolePromotion) {

        for (StaleComponent staleComponent : componentMatching.staleComponents()) {
            McpComponent staleMcpComponent = staleComponent.mcpComponent();

            mcpServerFacade.deleteMcpComponent(Objects.requireNonNull(staleMcpComponent.getId(), "id"));
        }

        Map<ComponentKey, Map<Long, @Nullable Long>> heldConnectionIdsByKey = new HashMap<>();
        List<PlannedComponent> pendingComponents = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (ComponentMatch componentMatch : componentMatching.componentMatches()) {
            McpComponent targetMcpComponent = componentMatch.targetMcpComponent();
            Long targetConnectionId = componentConnectionIds.get(componentMatch);
            Map<String, Boolean> previousEnabledByName = Map.of();

            if (targetMcpComponent != null) {
                long targetMcpComponentId = Objects.requireNonNull(targetMcpComponent.getId(), "id");

                previousEnabledByName = enabledByName(mcpToolService.getMcpComponentMcpTools(targetMcpComponentId));

                Map<Long, @Nullable Long> heldConnectionIds = heldConnectionIdsByKey.computeIfAbsent(
                    componentKey(targetMcpComponent), componentKey -> new HashMap<>());

                heldConnectionIds.put(targetMcpComponentId, targetMcpComponent.getConnectionId());
            }

            pendingComponents.add(new PlannedComponent(componentMatch, targetConnectionId, previousEnabledByName));
        }

        while (!pendingComponents.isEmpty()) {
            PlannedComponent plannedComponent = nextApplicableComponent(pendingComponents, heldConnectionIdsByKey);

            if (plannedComponent == null) {
                plannedComponent = nextCycleComponent(pendingComponents);

                if (plannedComponent == null) {
                    plannedComponent = pendingComponents.getFirst();
                } else {
                    releaseConnection(plannedComponent, targetId, heldConnectionIdsByKey);

                    continue;
                }
            }

            pendingComponents.remove(plannedComponent);

            long targetMcpComponentId = applyComponent(plannedComponent, targetId, heldConnectionIdsByKey);

            applyRequiredRoles(plannedComponent, targetMcpComponentId, rolePromotion)
                .ifPresent(warnings::add);
        }

        return warnings;
    }

    @Nullable
    private static PlannedComponent nextApplicableComponent(
        List<PlannedComponent> pendingComponents, Map<ComponentKey, Map<Long, @Nullable Long>> heldConnectionIdsByKey) {

        for (PlannedComponent plannedComponent : pendingComponents) {
            ComponentMatch componentMatch = plannedComponent.componentMatch();
            McpComponent targetMcpComponent = componentMatch.targetMcpComponent();

            Long ownMcpComponentId = targetMcpComponent == null ? null : targetMcpComponent.getId();
            Map<Long, @Nullable Long> heldConnectionIds = heldConnectionIdsByKey.getOrDefault(
                componentKey(componentMatch.sourceMcpComponent()), Map.of());

            boolean heldBySibling = false;

            for (Map.Entry<Long, @Nullable Long> entry : heldConnectionIds.entrySet()) {
                if (!Objects.equals(entry.getKey(), ownMcpComponentId) &&
                    Objects.equals(entry.getValue(), plannedComponent.targetConnectionId())) {

                    heldBySibling = true;

                    break;
                }
            }

            if (!heldBySibling) {
                return plannedComponent;
            }
        }

        return null;
    }

    @Nullable
    private static PlannedComponent nextCycleComponent(List<PlannedComponent> pendingComponents) {
        for (PlannedComponent plannedComponent : pendingComponents) {
            if (plannedComponent.heldConnectionId() != null) {
                return plannedComponent;
            }
        }

        return null;
    }

    private void releaseConnection(
        PlannedComponent plannedComponent, long targetId,
        Map<ComponentKey, Map<Long, @Nullable Long>> heldConnectionIdsByKey) {

        McpComponent targetMcpComponent = Objects.requireNonNull(
            plannedComponent.currentTargetMcpComponent(), "targetMcpComponent");

        long targetMcpComponentId = Objects.requireNonNull(targetMcpComponent.getId(), "id");

        McpComponent releasedMcpComponent = new McpComponent(
            targetMcpComponent.getComponentName(), targetMcpComponent.getComponentVersion(), targetId, null,
            targetMcpComponent.getVersion());

        releasedMcpComponent.setId(targetMcpComponentId);

        McpComponent updatedMcpComponent = mcpServerFacade.update(
            releasedMcpComponent, null, mcpToolService.getMcpComponentMcpTools(targetMcpComponentId));

        plannedComponent.releaseHeldConnection(updatedMcpComponent);

        Map<Long, @Nullable Long> heldConnectionIds = heldConnectionIdsByKey.computeIfAbsent(
            componentKey(targetMcpComponent), componentKey -> new HashMap<>());

        heldConnectionIds.put(targetMcpComponentId, null);
    }

    private long applyComponent(
        PlannedComponent plannedComponent, long targetId,
        Map<ComponentKey, Map<Long, @Nullable Long>> heldConnectionIdsByKey) {

        ComponentMatch componentMatch = plannedComponent.componentMatch();
        McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();
        McpComponent targetMcpComponent = plannedComponent.currentTargetMcpComponent();

        Long targetConnectionId = plannedComponent.targetConnectionId();

        List<McpTool> sourceMcpTools = mcpToolService.getMcpComponentMcpTools(
            Objects.requireNonNull(sourceMcpComponent.getId(), "id"));

        Map<Long, @Nullable Long> heldConnectionIds = heldConnectionIdsByKey.computeIfAbsent(
            componentKey(sourceMcpComponent), componentKey -> new HashMap<>());

        if (targetMcpComponent == null) {
            McpComponent createdMcpComponent = mcpServerFacade.create(
                new McpComponent(
                    sourceMcpComponent.getComponentName(), sourceMcpComponent.getComponentVersion(), targetId,
                    targetConnectionId),
                toMcpTools(sourceMcpTools));

            applyToolEnabled(createdMcpComponent, enabledByName(sourceMcpTools));

            long createdMcpComponentId = Objects.requireNonNull(createdMcpComponent.getId(), "id");

            heldConnectionIds.put(createdMcpComponentId, targetConnectionId);

            return createdMcpComponentId;
        } else {
            long targetMcpComponentId = Objects.requireNonNull(targetMcpComponent.getId(), "id");

            McpComponent updatedMcpComponent = new McpComponent(
                sourceMcpComponent.getComponentName(), sourceMcpComponent.getComponentVersion(), targetId,
                targetConnectionId, targetMcpComponent.getVersion());

            updatedMcpComponent.setId(targetMcpComponentId);

            applyToolEnabled(
                mcpServerFacade.update(updatedMcpComponent, null, toMcpTools(sourceMcpTools)),
                plannedComponent.previousEnabledByName());

            heldConnectionIds.put(targetMcpComponentId, targetConnectionId);

            return targetMcpComponentId;
        }
    }

    private Optional<String> applyRequiredRoles(
        PlannedComponent plannedComponent, long targetMcpComponentId, RolePromotion rolePromotion) {

        ComponentMatch componentMatch = plannedComponent.componentMatch();
        Long targetConnectionId = plannedComponent.targetConnectionId();

        if (rolePromotion.keepsRoles(componentMatch, targetConnectionId)) {
            return Optional.empty();
        }

        List<RequiredRoleDTO> requiredRoles = rolePromotion.promotedRoles(componentMatch);

        if (!requiredRoles.equals(rolePromotion.previousRoles(componentMatch))) {
            mcpComponentRoleService.updateRequiredRoles(targetMcpComponentId, requiredRoles);
        }

        return rolePromotion.warning(componentMatch, targetConnectionId);
    }

    private void applyToolEnabled(McpComponent mcpComponent, Map<String, Boolean> enabledByName) {
        List<McpTool> mcpTools = mcpToolService.getMcpComponentMcpTools(
            Objects.requireNonNull(mcpComponent.getId(), "id"));

        for (McpTool mcpTool : mcpTools) {
            mcpToolService.updateEnabled(
                Objects.requireNonNull(mcpTool.getId(), "id"), enabledByName.getOrDefault(mcpTool.getName(), true));
        }
    }

    private McpServer createTargetServer(McpServer source, long workspaceId, Environment targetEnvironment) {
        if (mcpServerService.existsByNameAndEnvironment(source.getName(), targetEnvironment, source.getUuid())) {
            throw new ConfigurationException(
                "An MCP server named '%s' already exists in %s".formatted(
                    source.getName(), PromotionEnvironmentUtils.displayName(targetEnvironment)),
                EnvironmentPromotionErrorType.TARGET_NAME_CONFLICT);
        }

        McpServer target = workspaceMcpServerFacade.createWorkspaceMcpServer(
            source.getName(), PlatformType.AUTOMATION, targetEnvironment, false, source.isAuthenticationRequired(),
            source.isEnforceToolAuthorization(), workspaceId, source.getUuid());

        Map<McpServer, List<Tag>> tagsByMcpServer = mcpServerFacade.getMcpServerTags(List.of(source));

        List<Tag> tags = tagsByMcpServer.getOrDefault(source, List.of());

        if (!tags.isEmpty()) {
            mcpServerFacade.updateMcpServerTags(Objects.requireNonNull(target.getId(), "id"), tags);
        }

        return target;
    }

    private Optional<McpServer> findTarget(McpServer source, long workspaceId, Environment targetEnvironment) {
        Optional<McpServer> candidate = mcpServerService.fetchMcpServer(
            Objects.requireNonNull(source.getUuid(), "uuid"), targetEnvironment);

        if (candidate.isEmpty()) {
            return candidate;
        }

        McpServer candidateMcpServer = candidate.get();

        Optional<Long> candidateWorkspaceId =
            workspaceMcpServerService.fetchMcpServerWorkspaceId(candidateMcpServer.getId());

        if (candidateWorkspaceId.isEmpty() || !Objects.equals(candidateWorkspaceId.get(), workspaceId)) {
            throw new ConfigurationException(
                "The counterpart of MCP server '%s' in %s belongs to another workspace".formatted(
                    source.getName(), targetEnvironment),
                EnvironmentPromotionErrorType.TARGET_LINEAGE_CONFLICT);
        }

        return candidate;
    }

    private static void checkSourceEnvironment(
        long sourceId, Environment rowEnvironment, Environment sourceEnvironment) {

        if (rowEnvironment != sourceEnvironment) {
            throw new ConfigurationException(
                "MCP server id=%s is in %s, not in %s".formatted(sourceId, rowEnvironment, sourceEnvironment),
                EnvironmentPromotionErrorType.SOURCE_ENVIRONMENT_MISMATCH);
        }
    }

    private McpServer loadSource(long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {
        McpServer source = mcpServerService.getMcpServer(sourceId);

        checkSourceEnvironment(sourceId, source.getEnvironment(), sourceEnvironment);

        if (source.getEnvironment() == targetEnvironment) {
            throw new ConfigurationException(
                "MCP server id=%s is already in %s".formatted(sourceId, targetEnvironment),
                EnvironmentPromotionErrorType.SAME_ENVIRONMENT);
        }

        return source;
    }

    private long getWorkspaceId(long mcpServerId) {
        return workspaceMcpServerService.fetchMcpServerWorkspaceId(mcpServerId)
            .orElseThrow(
                () -> new ConfigurationException(
                    "MCP server id=%s is not assigned to a workspace".formatted(mcpServerId),
                    EnvironmentPromotionErrorType.SOURCE_NOT_FOUND));
    }

    private List<SourceBinding> sourceBindings(List<SourceProject> sourceProjects) {
        List<SourceBinding> sourceBindings = new ArrayList<>();

        for (SourceProject sourceProject : sourceProjects) {
            sourceBindings.addAll(projectDeploymentPromoter.collectSourceBindings(sourceProject.projectDeployment()));
        }

        return sourceBindings;
    }

    private List<SourceProjectView> sourceProjectViews(List<SourceProject> sourceProjects) {
        List<SourceProjectView> sourceProjectViews = new ArrayList<>();

        for (SourceProject sourceProject : sourceProjects) {
            sourceProjectViews.add(sourceProjectView(sourceProject));
        }

        return sourceProjectViews;
    }

    private SourceProjectView sourceProjectView(SourceProject sourceProject) {
        return new SourceProjectView(
            sourceProject.projectDeployment(), sourceParameters(sourceProject));
    }

    private AiServerProjectStore aiServerProjectStore() {
        return new AiServerProjectStore() {

            @Override
            public TargetProject createTargetProject(long targetServerId, long projectId, int projectVersion) {

                McpProject createdMcpProject =
                    mcpProjectFacade.createMcpProject(targetServerId, projectId, projectVersion, List.of());

                return new TargetProject(
                    Objects.requireNonNull(createdMcpProject.getId(), "id"),
                    getProjectDeployment(createdMcpProject));
            }

            @Override
            public List<Mapping> mappings(long aiServerProjectId) {
                return McpServerPromotionContributor.this.mappings(aiServerProjectId);
            }

            @Override
            public long createMapping(long aiServerProjectId, long projectDeploymentWorkflowId) {
                return McpServerPromotionContributor.this.createMapping(aiServerProjectId, projectDeploymentWorkflowId);
            }

            @Override
            public void deleteMapping(long mappingId) {
                mcpProjectWorkflowService.delete(mappingId);
            }

            @Override
            public void updateMappingParameters(long mappingId, Map<String, ?> parameters) {
                mcpProjectWorkflowService.updateParameters(mappingId, parameters);
            }
        };
    }

    private static List<ProjectDeployment> sourceProjectDeployments(List<SourceProject> sourceProjects) {
        List<ProjectDeployment> sourceProjectDeployments = new ArrayList<>();

        for (SourceProject sourceProject : sourceProjects) {
            sourceProjectDeployments.add(sourceProject.projectDeployment());
        }

        return sourceProjectDeployments;
    }

    private Map<Long, Deque<TargetProject>> targetProjects(McpServer target) {
        List<TargetProject> targetProjects = new ArrayList<>();

        for (McpProject mcpProject : sortedMcpProjects(Objects.requireNonNull(target.getId(), "id"))) {
            targetProjects.add(
                new TargetProject(
                    Objects.requireNonNull(mcpProject.getId(), "id"), getProjectDeployment(mcpProject)));
        }

        return AiServerProjectPromoter.groupByProjectId(targetProjects);
    }

    private List<SourceProject> sourceProjects(McpServer source) {
        List<SourceProject> sourceProjects = new ArrayList<>();

        for (McpProject mcpProject : sortedMcpProjects(Objects.requireNonNull(source.getId(), "id"))) {
            long mcpProjectId = Objects.requireNonNull(mcpProject.getId(), "id");

            sourceProjects.add(
                new SourceProject(
                    getProjectDeployment(mcpProject),
                    mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(mcpProjectId)));
        }

        return sourceProjects;
    }

    private List<McpProject> sortedMcpProjects(long mcpServerId) {
        List<McpProject> mcpProjects = new ArrayList<>(mcpProjectService.getMcpServerMcpProjects(mcpServerId));

        mcpProjects.sort(Comparator.comparing(McpProject::getId));

        return mcpProjects;
    }

    private long createMapping(long mcpProjectId, long projectDeploymentWorkflowId) {
        McpProjectWorkflow mcpProjectWorkflow =
            mcpProjectWorkflowService.create(mcpProjectId, projectDeploymentWorkflowId);

        return Objects.requireNonNull(mcpProjectWorkflow.getId(), "id");
    }

    private List<Mapping> mappings(long mcpProjectId) {
        List<Mapping> mappings = new ArrayList<>();

        for (McpProjectWorkflow mcpProjectWorkflow : mcpProjectWorkflowService
            .getMcpProjectMcpProjectWorkflows(mcpProjectId)) {

            Long projectDeploymentWorkflowId = mcpProjectWorkflow.getProjectDeploymentWorkflowId();

            if (projectDeploymentWorkflowId != null) {
                mappings.add(
                    new Mapping(
                        Objects.requireNonNull(mcpProjectWorkflow.getId(), "id"), projectDeploymentWorkflowId,
                        mcpProjectWorkflow.getParameters()));
            }
        }

        return mappings;
    }

    private ComponentMatching matchComponents(
        List<McpComponent> sourceMcpComponents, @Nullable McpServer targetMcpServer,
        Map<Long, Long> suggestedMappings) {

        Map<ComponentKey, List<McpComponent>> remainingTargetMcpComponentsByKey = new LinkedHashMap<>();

        if (targetMcpServer != null) {
            List<McpComponent> targetMcpComponents = mcpComponentService.getMcpServerMcpComponents(
                Objects.requireNonNull(targetMcpServer.getId(), "id"));

            for (McpComponent targetMcpComponent : sortById(targetMcpComponents)) {
                remainingTargetMcpComponentsByKey
                    .computeIfAbsent(componentKey(targetMcpComponent), componentKey -> new ArrayList<>())
                    .add(targetMcpComponent);
            }
        }

        List<McpComponent> sortedSourceMcpComponents = sortById(sourceMcpComponents);
        Map<Long, McpComponent> targetMcpComponentsBySourceId = new LinkedHashMap<>();

        for (McpComponent sourceMcpComponent : sortedSourceMcpComponents) {
            Long sourceConnectionId = sourceMcpComponent.getConnectionId();
            Long suggestedConnectionId = sourceConnectionId == null ? null : suggestedMappings.get(sourceConnectionId);
            List<McpComponent> candidateMcpComponents =
                remainingTargetMcpComponentsByKey.get(componentKey(sourceMcpComponent));

            if (suggestedConnectionId == null || candidateMcpComponents == null) {
                continue;
            }

            for (McpComponent candidateMcpComponent : candidateMcpComponents) {
                if (suggestedConnectionId.equals(candidateMcpComponent.getConnectionId())) {
                    targetMcpComponentsBySourceId.put(
                        Objects.requireNonNull(sourceMcpComponent.getId(), "id"), candidateMcpComponent);

                    candidateMcpComponents.remove(candidateMcpComponent);

                    break;
                }
            }
        }

        Map<ComponentKey, Integer> ordinalsByKey = new LinkedHashMap<>();
        List<ComponentMatch> componentMatches = new ArrayList<>();

        for (McpComponent sourceMcpComponent : sortedSourceMcpComponents) {
            ComponentKey componentKey = componentKey(sourceMcpComponent);
            McpComponent targetMcpComponent = targetMcpComponentsBySourceId.get(
                Objects.requireNonNull(sourceMcpComponent.getId(), "id"));
            List<McpComponent> candidateMcpComponents = remainingTargetMcpComponentsByKey.get(componentKey);

            if (targetMcpComponent == null && candidateMcpComponents != null && !candidateMcpComponents.isEmpty()) {
                targetMcpComponent = candidateMcpComponents.removeFirst();
            }

            int ordinal = ordinalsByKey.merge(componentKey, 1, Integer::sum);

            componentMatches.add(
                new ComponentMatch(sourceMcpComponent, targetMcpComponent, componentChangeKey(componentKey, ordinal)));
        }

        List<StaleComponent> staleComponents = new ArrayList<>();

        for (Map.Entry<ComponentKey, List<McpComponent>> entry : remainingTargetMcpComponentsByKey.entrySet()) {
            ComponentKey componentKey = entry.getKey();

            for (McpComponent staleMcpComponent : entry.getValue()) {
                int ordinal = ordinalsByKey.merge(componentKey, 1, Integer::sum);

                staleComponents.add(new StaleComponent(staleMcpComponent, componentChangeKey(componentKey, ordinal)));
            }
        }

        return new ComponentMatching(componentMatches, staleComponents);
    }

    private static List<McpComponent> sortById(List<McpComponent> mcpComponents) {
        return mcpComponents.stream()
            .sorted(Comparator.comparing(McpComponent::getId, Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();
    }

    private ProjectDeployment getProjectDeployment(McpProject mcpProject) {
        return projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(mcpProject.getProjectDeploymentId(), "projectDeploymentId"));
    }

    private static ComponentKey componentKey(McpComponent mcpComponent) {
        return new ComponentKey(mcpComponent.getComponentName(), mcpComponent.getComponentVersion());
    }

    private static Map<String, Boolean> enabledByName(List<McpTool> mcpTools) {
        Map<String, Boolean> enabledByName = new LinkedHashMap<>();

        for (McpTool mcpTool : mcpTools) {
            enabledByName.put(mcpTool.getName(), mcpTool.isEnabled());
        }

        return enabledByName;
    }

    private static Set<Long> sourceConnectionIds(
        List<SourceBinding> sourceBindings, List<McpComponent> sourceMcpComponents) {

        Set<Long> sourceConnectionIds = new LinkedHashSet<>(
            PromotionConnectionScope.sourceConnectionIds(sourceBindings));

        for (McpComponent sourceMcpComponent : sourceMcpComponents) {
            Long connectionId = sourceMcpComponent.getConnectionId();

            if (connectionId != null) {
                sourceConnectionIds.add(connectionId);
            }
        }

        return sourceConnectionIds;
    }

    private static Map<Long, Map<String, ?>> sourceParameters(SourceProject sourceProject) {
        Map<Long, Map<String, ?>> sourceParameters = new LinkedHashMap<>();

        for (McpProjectWorkflow mcpProjectWorkflow : sourceProject.mcpProjectWorkflows()) {
            Long projectDeploymentWorkflowId = mcpProjectWorkflow.getProjectDeploymentWorkflowId();

            if (projectDeploymentWorkflowId != null) {
                sourceParameters.put(projectDeploymentWorkflowId, mcpProjectWorkflow.getParameters());
            }
        }

        return sourceParameters;
    }

    private static List<McpTool> toMcpTools(List<McpTool> sourceMcpTools) {
        List<McpTool> mcpTools = new ArrayList<>();

        for (McpTool sourceMcpTool : sourceMcpTools) {
            mcpTools.add(new McpTool(sourceMcpTool.getName(), sourceMcpTool.getParameters()));
        }

        return mcpTools;
    }

    private record ComponentKey(String componentName, int componentVersion) {
    }

    private record ComponentMatch(
        McpComponent sourceMcpComponent, @Nullable McpComponent targetMcpComponent, String changeKey) {
    }

    private record ComponentMatching(List<ComponentMatch> componentMatches, List<StaleComponent> staleComponents) {
    }

    private record RolePromotion(
        Map<Long, List<RequiredRoleDTO>> requiredRolesByMcpComponentId, boolean permitted,
        String targetEnvironmentName) {

        private boolean keepsRoles(ComponentMatch componentMatch, @Nullable Long targetConnectionId) {
            McpComponent targetMcpComponent = componentMatch.targetMcpComponent();

            return targetMcpComponent != null &&
                Objects.equals(targetMcpComponent.getConnectionId(), targetConnectionId);
        }

        private List<RequiredRoleDTO> previousRoles(ComponentMatch componentMatch) {
            McpComponent targetMcpComponent = componentMatch.targetMcpComponent();

            return targetMcpComponent == null ? List.of() : requiredRoles(targetMcpComponent);
        }

        private List<RequiredRoleDTO> promotedRoles(ComponentMatch componentMatch) {
            return permitted ? requiredRoles(componentMatch.sourceMcpComponent()) : List.of();
        }

        private List<RequiredRoleDTO> requiredRoles(McpComponent mcpComponent) {
            return requiredRolesByMcpComponentId.getOrDefault(mcpComponent.getId(), List.of());
        }

        private Optional<String> warning(ComponentMatch componentMatch, @Nullable Long targetConnectionId) {
            if (keepsRoles(componentMatch, targetConnectionId)) {
                return Optional.empty();
            }

            McpComponent sourceMcpComponent = componentMatch.sourceMcpComponent();
            List<RequiredRoleDTO> previousRoles = previousRoles(componentMatch);
            List<RequiredRoleDTO> promotedRoles = promotedRoles(componentMatch);

            if (promotedRoles.isEmpty()) {
                List<RequiredRoleDTO> sourceRoles = requiredRoles(sourceMcpComponent);

                if (sourceRoles.isEmpty() && previousRoles.isEmpty()) {
                    return Optional.empty();
                }

                return Optional.of(
                    "Component %s has no roles in %s yet; an admin must choose who can use its tools".formatted(
                        sourceMcpComponent.getComponentName(), targetEnvironmentName));
            }

            if (componentMatch.targetMcpComponent() == null || promotedRoles.equals(previousRoles)) {
                return Optional.empty();
            }

            return Optional.of(
                "Component %s gets a different connection in %s, so its roles there are replaced with the promoted ones"
                    .formatted(sourceMcpComponent.getComponentName(), targetEnvironmentName));
        }
    }

    private record StaleComponent(McpComponent mcpComponent, String changeKey) {
    }

    private static final class PlannedComponent {

        private final ComponentMatch componentMatch;
        private final @Nullable Long targetConnectionId;
        private final Map<String, Boolean> previousEnabledByName;
        private @Nullable McpComponent currentTargetMcpComponent;

        private PlannedComponent(
            ComponentMatch componentMatch, @Nullable Long targetConnectionId,
            Map<String, Boolean> previousEnabledByName) {

            this.componentMatch = componentMatch;
            this.targetConnectionId = targetConnectionId;
            this.previousEnabledByName = previousEnabledByName;
            this.currentTargetMcpComponent = componentMatch.targetMcpComponent();
        }

        private ComponentMatch componentMatch() {
            return componentMatch;
        }

        private @Nullable McpComponent currentTargetMcpComponent() {
            return currentTargetMcpComponent;
        }

        private @Nullable Long heldConnectionId() {
            return currentTargetMcpComponent == null ? null : currentTargetMcpComponent.getConnectionId();
        }

        private Map<String, Boolean> previousEnabledByName() {
            return previousEnabledByName;
        }

        private void releaseHeldConnection(McpComponent releasedMcpComponent) {
            currentTargetMcpComponent = releasedMcpComponent;
        }

        private @Nullable Long targetConnectionId() {
            return targetConnectionId;
        }
    }

    private record SourceProject(
        ProjectDeployment projectDeployment, List<McpProjectWorkflow> mcpProjectWorkflows) {
    }
}
