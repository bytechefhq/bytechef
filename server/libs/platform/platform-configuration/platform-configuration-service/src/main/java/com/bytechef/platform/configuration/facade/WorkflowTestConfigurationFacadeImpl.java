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

package com.bytechef.platform.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver.ConnectionAccess;
import com.bytechef.platform.configuration.service.WorkflowConnectionUsageChecker;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.exception.ConnectionErrorType;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.PrincipalEnvironment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WorkflowTestConfigurationFacadeImpl implements WorkflowTestConfigurationFacade {

    private final ConnectionService connectionService;
    private final ComponentConnectionFacade componentConnectionFacade;
    private final ObjectProvider<WorkflowConnectionAccessResolver> workflowConnectionAccessResolvers;
    private final List<WorkflowConnectionUsageChecker> workflowConnectionUsageCheckers;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    @SuppressFBWarnings("EI")
    public WorkflowTestConfigurationFacadeImpl(
        ConnectionService connectionService, ComponentConnectionFacade componentConnectionFacade,
        ObjectProvider<WorkflowConnectionAccessResolver> workflowConnectionAccessResolvers,
        List<WorkflowConnectionUsageChecker> workflowConnectionUsageCheckers, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        this.connectionService = connectionService;
        this.componentConnectionFacade = componentConnectionFacade;
        this.workflowConnectionAccessResolvers = workflowConnectionAccessResolvers;
        this.workflowConnectionUsageCheckers = workflowConnectionUsageCheckers;
        this.workflowService = workflowService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public void deleteWorkflowTestConfigurationConnection(
        String workflowId, String workflowNodeName, String workflowConnectionKey, long connectionId,
        long environmentId) {

        long effectiveEnvironmentId = PrincipalEnvironment.resolveEffectiveEnvironmentId(environmentId);

        workflowTestConfigurationService.deleteWorkflowTestConfigurationConnection(
            workflowId, workflowNodeName, workflowConnectionKey, effectiveEnvironmentId);
    }

    @Override
    public void removeUnusedWorkflowTestConfigurationConnections(Workflow workflow) {
        List<WorkflowTestConfiguration> workflowTestConfigurations = workflowTestConfigurationService
            .getWorkflowTestConfigurations(Validate.notNull(workflow.getId(), "id"));

        for (WorkflowTestConfiguration workflowTestConfiguration : workflowTestConfigurations) {
            workflowTestConfiguration.setInputs(getInputs(workflow, workflowTestConfiguration));

            List<ComponentConnection> taskComponentConnections = CollectionUtils.flatMap(
                workflow.getTasks(true), componentConnectionFacade::getComponentConnections);
            List<ComponentConnection> triggerComponentConnections = CollectionUtils.flatMap(
                WorkflowTrigger.of(workflow), componentConnectionFacade::getComponentConnections);

            workflowTestConfiguration.setConnections(
                getWorkflowTestConfigurationConnections(
                    taskComponentConnections, triggerComponentConnections, workflowTestConfiguration));

            workflowTestConfigurationService.saveWorkflowTestConfiguration(workflowTestConfiguration);
        }
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_VIEW', #environmentId)")
    public Optional<WorkflowTestConfiguration> fetchWorkflowTestConfiguration(String workflowId, long environmentId) {
        long effectiveEnvironmentId = PrincipalEnvironment.resolveEffectiveEnvironmentId(environmentId);

        return workflowTestConfigurationService.fetchWorkflowTestConfiguration(workflowId, effectiveEnvironmentId);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_VIEW', #environmentId)")
    public List<WorkflowTestConfigurationConnection> getWorkflowTestConfigurationConnections(
        String workflowId, String workflowNodeName, long environmentId) {

        long effectiveEnvironmentId = PrincipalEnvironment.resolveEffectiveEnvironmentId(environmentId);

        return workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
            workflowId, workflowNodeName, effectiveEnvironmentId);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowTestConfiguration.workflowId, "
        + "'WORKFLOW_EDIT', #workflowTestConfiguration.environmentId)")
    public WorkflowTestConfiguration saveWorkflowTestConfiguration(
        WorkflowTestConfiguration workflowTestConfiguration) {

        Long environmentId = workflowTestConfiguration.getEnvironmentId();

        if (environmentId == null) {
            throw new IllegalArgumentException("environmentId is required");
        }

        workflowTestConfiguration.setEnvironmentId(
            PrincipalEnvironment.resolveEffectiveEnvironmentId(environmentId.longValue()));

        Workflow workflow = workflowService.getWorkflow(workflowTestConfiguration.getWorkflowId());

        validateConnections(workflowTestConfiguration, workflow);
        validateInputs(workflowTestConfiguration.getInputs(), workflow);

        return workflowTestConfigurationService.saveWorkflowTestConfiguration(workflowTestConfiguration);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId) && " +
        "hasResourceScopeIfProjectWorkflow(#workflowId, #connectionId, 'Connection', 'CONNECTION_VIEW')")
    public void saveClusterElementTestConfigurationConnection(
        String workflowId, String workflowNodeName, String clusterElementType,
        String clusterElementWorkflowNodeName, String workflowConnectionKey, long connectionId,
        long environmentId) {

        long effectiveEnvironmentId = PrincipalEnvironment.resolveEffectiveEnvironmentId(environmentId);

        checkConnectionUsage(workflowId, connectionId, effectiveEnvironmentId);
        checkConnectionAccess(workflowId, connectionId, effectiveEnvironmentId);

        Connection connection = connectionService.getConnection(connectionId);

        ComponentConnection componentConnection = componentConnectionFacade.getClusterElementComponentConnection(
            workflowId, workflowNodeName, clusterElementType, clusterElementWorkflowNodeName, workflowConnectionKey);

        if (!Objects.equals(connection.getComponentName(), componentConnection.componentName())) {
            throw new ConfigurationException(
                "Connection component name does not match workflow test configuration connection component name",
                ConnectionErrorType.INVALID_CONNECTION_COMPONENT_NAME);
        }

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            workflowId, workflowNodeName, workflowConnectionKey, connectionId, false, effectiveEnvironmentId);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId) && " +
        "hasResourceScopeIfProjectWorkflow(#workflowId, #connectionId, 'Connection', 'CONNECTION_VIEW')")
    public void saveWorkflowTestConfigurationConnection(
        String workflowId, String workflowNodeName, String workflowConnectionKey, long connectionId,
        long environmentId) {

        long effectiveEnvironmentId = PrincipalEnvironment.resolveEffectiveEnvironmentId(environmentId);

        Workflow workflow = workflowService.getWorkflow(workflowId);

        ComponentConnection clusterElementComponentConnection = fetchClusterElementComponentConnection(
            workflow, workflowNodeName);

        String rootWorkflowNodeName = clusterElementComponentConnection == null
            ? workflowNodeName : clusterElementComponentConnection.workflowNodeName();
        String rootWorkflowConnectionKey = clusterElementComponentConnection == null
            ? workflowConnectionKey : clusterElementComponentConnection.key();

        validateConnection(
            rootWorkflowNodeName, rootWorkflowConnectionKey, connectionId, effectiveEnvironmentId, workflow);

        boolean workflowNodeTrigger = WorkflowTrigger.fetch(workflow, rootWorkflowNodeName)
            .isPresent();

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            workflowId, rootWorkflowNodeName, rootWorkflowConnectionKey, connectionId, workflowNodeTrigger,
            effectiveEnvironmentId);
    }

    private @Nullable ComponentConnection fetchClusterElementComponentConnection(
        Workflow workflow, String workflowNodeName) {

        if (WorkflowTrigger.fetch(workflow, workflowNodeName)
            .isPresent()) {

            return null;
        }

        List<WorkflowTask> workflowTasks = workflow.getTasks(true);

        if (CollectionUtils.anyMatch(workflowTasks, workflowTask -> workflowNodeName.equals(workflowTask.getName()))) {
            return null;
        }

        return workflowTasks.stream()
            .flatMap(workflowTask -> componentConnectionFacade.getComponentConnections(workflowTask)
                .stream())
            .filter(componentConnection -> workflowNodeName.equals(componentConnection.key()) &&
                !workflowNodeName.equals(componentConnection.workflowNodeName()))
            .findFirst()
            .orElse(null);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public void saveWorkflowTestConfigurationInputs(String workflowId, String key, Object value, long environmentId) {
        Validate.notEmpty(key, "Missing required param: " + key);

        long effectiveEnvironmentId = PrincipalEnvironment.resolveEffectiveEnvironmentId(environmentId);

        workflowTestConfigurationService.saveWorkflowTestConfigurationInputs(
            workflowId, key, value, effectiveEnvironmentId);
    }

    private static Map<String, Object> getInputs(
        Workflow workflow, WorkflowTestConfiguration workflowTestConfiguration) {

        Map<String, Object> inputMap = new HashMap<>(workflowTestConfiguration.getInputs());

        for (String key : new HashSet<>(inputMap.keySet())) {
            if (!CollectionUtils.anyMatch(workflow.getInputs(), input -> Objects.equals(input.name(), key))) {
                inputMap.remove(key);
            }
        }

        return inputMap;
    }

    private List<WorkflowTestConfigurationConnection> getWorkflowTestConfigurationConnections(
        List<ComponentConnection> taskComponentConnections, List<ComponentConnection> triggerComponentConnections,
        WorkflowTestConfiguration workflowTestConfiguration) {

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections = new ArrayList<>(
            workflowTestConfiguration.getConnections());

        workflowTestConfigurationConnections.removeIf(connection -> noneMatch(taskComponentConnections, connection)
            && noneMatch(triggerComponentConnections, connection));

        return workflowTestConfigurationConnections;
    }

    private boolean noneMatch(
        List<ComponentConnection> taskComponentConnections, WorkflowTestConfigurationConnection connection) {

        return taskComponentConnections.stream()
            .noneMatch(workflowConnection -> matchesConnection(workflowConnection, connection));
    }

    private boolean matchesConnection(
        ComponentConnection workflowConnection, WorkflowTestConfigurationConnection connection) {

        return Objects.equals(workflowConnection.workflowNodeName(), connection.getWorkflowNodeName())
            && Objects.equals(workflowConnection.key(), connection.getWorkflowConnectionKey())
            && isConnectionOfComponent(connection.getConnectionId(), workflowConnection.componentName());
    }

    private boolean isConnectionOfComponent(long connectionId, String componentName) {
        return connectionService.fetchConnection(connectionId)
            .map(Connection::getComponentName)
            .map(componentName::equals)
            .orElse(true);
    }

    private void validateConnections(WorkflowTestConfiguration workflowTestConfiguration, Workflow workflow) {
        List<WorkflowTestConfigurationConnection> storedWorkflowTestConfigurationConnections =
            getStoredWorkflowTestConfigurationConnections(workflowTestConfiguration);

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
            workflowTestConfiguration.getConnections();

        for (WorkflowTestConfigurationConnection workflowTestConfigurationConnection : workflowTestConfigurationConnections) {
            boolean stored = storedWorkflowTestConfigurationConnections.contains(workflowTestConfigurationConnection);

            if (!stored) {
                String workflowId = Validate.notNull(workflow.getId(), "id");
                long connectionId = workflowTestConfigurationConnection.getConnectionId();
                long environmentId = Validate.notNull(workflowTestConfiguration.getEnvironmentId(), "environmentId");

                checkConnectionUsage(workflowId, connectionId, environmentId);
                checkConnectionAccess(workflowId, connectionId, environmentId);
            }

            validateConnectionComponent(
                workflowTestConfigurationConnection.getWorkflowNodeName(),
                workflowTestConfigurationConnection.getWorkflowConnectionKey(),
                workflowTestConfigurationConnection.getConnectionId(), workflow);
        }
    }

    private List<WorkflowTestConfigurationConnection> getStoredWorkflowTestConfigurationConnections(
        WorkflowTestConfiguration workflowTestConfiguration) {

        Long environmentId = workflowTestConfiguration.getEnvironmentId();

        if (environmentId == null) {
            return List.of();
        }

        Optional<WorkflowTestConfiguration> storedWorkflowTestConfigurationOptional =
            workflowTestConfigurationService.fetchWorkflowTestConfiguration(
                workflowTestConfiguration.getWorkflowId(), environmentId);

        return storedWorkflowTestConfigurationOptional
            .map(WorkflowTestConfiguration::getConnections)
            .orElse(List.of());
    }

    private void checkConnectionAccess(String workflowId, long connectionId, long environmentId) {
        if (SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)) {
            return;
        }

        ConnectionAccess connectionAccess = workflowConnectionAccessResolvers.orderedStream()
            .map(resolver -> resolver.resolveConnectionAccess(workflowId, connectionId, environmentId))
            .filter(curConnectionAccess -> curConnectionAccess != ConnectionAccess.ABSTAIN)
            .findFirst()
            .orElse(ConnectionAccess.DENIED);

        if (connectionAccess != ConnectionAccess.GRANTED) {
            throw new AccessDeniedException(
                "Connection %d cannot be used in workflow %s in environment %d".formatted(
                    connectionId, workflowId, environmentId));
        }
    }

    private void checkConnectionUsage(String workflowId, long connectionId, long environmentId) {
        for (WorkflowConnectionUsageChecker workflowConnectionUsageChecker : workflowConnectionUsageCheckers) {
            workflowConnectionUsageChecker.checkConnectionUsage(workflowId, connectionId, environmentId);
        }
    }

    private void validateConnection(
        String workflowNodeName, String workflowConnectionKey, long connectionId, long environmentId,
        Workflow workflow) {

        String workflowId = Validate.notNull(workflow.getId(), "id");

        checkConnectionUsage(workflowId, connectionId, environmentId);
        checkConnectionAccess(workflowId, connectionId, environmentId);

        validateConnectionComponent(workflowNodeName, workflowConnectionKey, connectionId, workflow);
    }

    private void validateConnectionComponent(
        String workflowNodeName, String workflowConnectionKey, long connectionId, Workflow workflow) {

        Connection connection = connectionService.getConnection(connectionId);

        ComponentConnection componentConnection = componentConnectionFacade.getComponentConnection(
            workflow.getId(), workflowNodeName, workflowConnectionKey);

        if (!Objects.equals(connection.getComponentName(), componentConnection.componentName())) {
            throw new ConfigurationException(
                "Connection component name does not match workflow test configuration connection component name",
                ConnectionErrorType.INVALID_CONNECTION_COMPONENT_NAME);
        }
    }

    static void validateInputs(Map<String, ?> inputs, Workflow workflow) {
        for (Workflow.Input input : workflow.getInputs()) {
            if (input.required()) {
                Validate.isTrue(inputs.containsKey(input.name()), "Missing required param: " + input.name());

                Object value = inputs.get(input.name());

                boolean empty = value == null
                    || (value instanceof CharSequence charSequence && charSequence.isEmpty())
                    || (value instanceof Map<?, ?> map && map.isEmpty())
                    || (value instanceof Collection<?> collection && collection.isEmpty());

                Validate.isTrue(!empty, "Missing required param: " + input.name());
            }
        }
    }
}
