/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.webhook.facade;

import static com.bytechef.platform.component.definition.AppEventComponentDefinition.APP_EVENT;
import static com.bytechef.platform.component.definition.AppEventComponentDefinition.NEW_EVENT;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.AppEvent;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.exception.AppEventErrorType;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.service.AppEventService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.webhook.resolver.ConnectedUserCopyModeWorkflowResolver;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacade;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.apache.commons.lang3.math.NumberUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppEventTriggerFacadeImpl implements AppEventTriggerFacade {

    private static final String APP_EVENT_ID = "appEventId";
    private static final Logger log = LoggerFactory.getLogger(AppEventTriggerFacadeImpl.class);

    private final AppEventDispatchFacade appEventDispatchFacade;
    private final AppEventService appEventService;
    private final ConnectedUserCopyModeWorkflowResolver connectedUserCopyModeWorkflowResolver;
    private final ConnectedUserService connectedUserService;
    private final ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade;
    private final IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;
    private final IntegrationInstanceService integrationInstanceService;
    private final IntegrationInstanceWorkflowService integrationInstanceWorkflowService;
    private final IntegrationWorkflowService integrationWorkflowService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WebhookWorkflowExecutor webhookWorkflowExecutor;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public AppEventTriggerFacadeImpl(
        AppEventDispatchFacade appEventDispatchFacade, AppEventService appEventService,
        ConnectedUserService connectedUserService,
        ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade,
        IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService,
        IntegrationInstanceService integrationInstanceService,
        IntegrationInstanceWorkflowService integrationInstanceWorkflowService,
        IntegrationWorkflowService integrationWorkflowService, ProjectDeploymentService projectDeploymentService,
        ProjectWorkflowService projectWorkflowService, WebhookWorkflowExecutor webhookWorkflowExecutor,
        WorkflowService workflowService) {

        this.appEventDispatchFacade = appEventDispatchFacade;
        this.appEventService = appEventService;
        this.connectedUserCopyModeWorkflowResolver = new ConnectedUserCopyModeWorkflowResolver(
            projectDeploymentService, projectWorkflowService);
        this.connectedUserService = connectedUserService;
        this.connectedUserWorkflowReferenceFacade = connectedUserWorkflowReferenceFacade;
        this.integrationInstanceConfigurationWorkflowService = integrationInstanceConfigurationWorkflowService;
        this.integrationInstanceService = integrationInstanceService;
        this.integrationInstanceWorkflowService = integrationInstanceWorkflowService;
        this.integrationWorkflowService = integrationWorkflowService;
        this.projectWorkflowService = projectWorkflowService;
        this.webhookWorkflowExecutor = webhookWorkflowExecutor;
        this.workflowService = workflowService;
    }

    @Override
    public List<String> fireAppEvent(
        String externalUserId, Environment environment, String eventName, String idempotencyKey,
        @Nullable Object payload) {

        AppEvent appEvent = execute("Failed to read an app event", () -> appEventService.fetchAppEvent(eventName))
            .orElseThrow(
                () -> new NotFoundException("The app event does not exist", AppEventErrorType.EVENT_NOT_FOUND));

        long appEventId = appEvent.getId();

        ConnectedUser connectedUser = execute(
            "Failed to read the connected user of app event " + appEventId,
            () -> connectedUserService.getConnectedUser(externalUserId, environment));

        long connectedUserId = connectedUser.getId();

        Set<String> failedWorkflows = new LinkedHashSet<>();

        AppEventDispatchResultDTO appEventDispatchResultDTO = execute(
            "Failed to dispatch app event " + appEventId + " of connected user " + connectedUserId,
            () -> dispatch(connectedUserId, environment, appEventId, idempotencyKey, payload, failedWorkflows));

        if (appEventDispatchResultDTO.payloadConflict()) {
            throw new ConflictException(
                "The idempotency key was already used for this app event with a different payload",
                AppEventErrorType.PAYLOAD_CONFLICT);
        }

        for (WorkflowExecutionId workflowExecutionId : appEventDispatchResultDTO.failedWorkflowExecutionIds()) {
            failedWorkflows.add(workflowExecutionId.getWorkflowUuid());
        }

        if (!failedWorkflows.isEmpty()) {
            log.warn(
                "App event {} of connected user {} did not start {} workflow(s)", appEventId, connectedUserId,
                failedWorkflows.size());
        }

        return List.copyOf(failedWorkflows);
    }

    private void addAutomationSubscribers(
        long connectedUserId, Environment environment, long appEventId,
        List<WorkflowExecutionId> workflowExecutionIds, Set<String> failedWorkflows) {

        List<ConnectedUserProjectWorkflow> connectedUserProjectWorkflows =
            connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(connectedUserId);

        for (ConnectedUserProjectWorkflow connectedUserProjectWorkflow : connectedUserProjectWorkflows) {
            if (!connectedUserProjectWorkflow.isEnabled() || connectedUserProjectWorkflow.isDangling()) {
                continue;
            }

            try {
                workflowExecutionIds.addAll(
                    getAutomationSubscribers(connectedUserProjectWorkflow, environment, appEventId));
            } catch (RuntimeException runtimeException) {
                log.error(
                    "Failed to read connected user workflow {} for app event {}", connectedUserProjectWorkflow.getId(),
                    appEventId, runtimeException);

                failedWorkflows.add(getWorkflowLabel(connectedUserProjectWorkflow));
            }
        }
    }

    private void addIntegrationSubscribers(
        long connectedUserId, long appEventId, List<WorkflowExecutionId> workflowExecutionIds,
        Set<String> failedWorkflows) {

        List<IntegrationInstance> integrationInstances =
            integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId, true);

        for (IntegrationInstance integrationInstance : integrationInstances) {
            List<IntegrationInstanceWorkflow> integrationInstanceWorkflows =
                integrationInstanceWorkflowService.getIntegrationInstanceWorkflows(integrationInstance.getId());

            for (IntegrationInstanceWorkflow integrationInstanceWorkflow : integrationInstanceWorkflows) {
                if (integrationInstanceWorkflow.isEnabled()) {
                    addIntegrationSubscribers(
                        integrationInstance.getId(), integrationInstanceWorkflow, appEventId, workflowExecutionIds,
                        failedWorkflows);
                }
            }
        }
    }

    private void addIntegrationSubscribers(
        long integrationInstanceId, IntegrationInstanceWorkflow integrationInstanceWorkflow, long appEventId,
        List<WorkflowExecutionId> workflowExecutionIds, Set<String> failedWorkflows) {

        String workflowLabel = "integrationInstanceWorkflow:" + integrationInstanceWorkflow.getId();

        try {
            IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
                integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                    integrationInstanceWorkflow.getIntegrationInstanceConfigurationWorkflowId());

            String workflowId = integrationInstanceConfigurationWorkflow.getWorkflowId();

            IntegrationWorkflow integrationWorkflow = integrationWorkflowService.getWorkflowIntegrationWorkflow(
                workflowId);

            workflowLabel = integrationWorkflow.getUuidAsString();

            workflowExecutionIds.addAll(
                getSubscribers(
                    PlatformType.EMBEDDED, integrationInstanceId, integrationWorkflow.getUuidAsString(), workflowId,
                    appEventId));
        } catch (RuntimeException runtimeException) {
            log.error(
                "Failed to read integration instance workflow {} for app event {}",
                integrationInstanceWorkflow.getId(), appEventId, runtimeException);

            failedWorkflows.add(workflowLabel);
        }
    }

    private AppEventDispatchResultDTO dispatch(
        long connectedUserId, Environment environment, long appEventId, String idempotencyKey,
        @Nullable Object payload, Set<String> failedWorkflows) {

        List<WorkflowExecutionId> workflowExecutionIds = new ArrayList<>();

        addIntegrationSubscribers(connectedUserId, appEventId, workflowExecutionIds, failedWorkflows);
        addAutomationSubscribers(connectedUserId, environment, appEventId, workflowExecutionIds, failedWorkflows);

        return appEventDispatchFacade.dispatch(
            new AppEventDispatchRequestDTO(
                connectedUserId, appEventId, idempotencyKey, payload == null ? Map.of() : payload,
                workflowExecutionIds));
    }

    /**
     * Turns every failure into an {@link IllegalStateException}, because the type of the original exception, for
     * example a gRPC status, could otherwise answer the request with a status that the caller reads as final.
     */
    private static <T> T execute(String failureMessage, Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (RuntimeException runtimeException) {
            throw new IllegalStateException(failureMessage, runtimeException);
        }
    }

    private List<WorkflowExecutionId> getAutomationSubscribers(
        ConnectedUserProjectWorkflow connectedUserProjectWorkflow, Environment environment, long appEventId) {

        String automationUuid = connectedUserProjectWorkflow.getAutomationUuid();

        if (automationUuid == null) {
            return connectedUserCopyModeWorkflowResolver.resolve(connectedUserProjectWorkflow, environment)
                .map(resolved -> getSubscribers(
                    PlatformType.AUTOMATION, resolved.projectDeploymentId(), resolved.workflowUuid(),
                    resolved.workflowId(), appEventId))
                .orElse(List.of());
        }

        Long projectDeploymentId = connectedUserProjectWorkflow.getProjectDeploymentId();

        Optional<String> workflowIdOptional = projectDeploymentId == null
            ? Optional.empty()
            : projectWorkflowService.fetchProjectWorkflowWorkflowId(projectDeploymentId, automationUuid);

        if (workflowIdOptional.isEmpty()) {
            log.warn(
                "Enabled connected user workflow {} has no deployed workflow, so no event starts it",
                connectedUserProjectWorkflow.getId());

            return List.of();
        }

        return getSubscribers(
            PlatformType.AUTOMATION, projectDeploymentId, automationUuid, workflowIdOptional.get(), appEventId);
    }

    private List<WorkflowExecutionId> getSubscribers(
        PlatformType platformType, long jobPrincipalId, String workflowUuid, String workflowId, long appEventId) {

        List<WorkflowExecutionId> workflowExecutionIds = new ArrayList<>();

        Workflow workflow = workflowService.getWorkflow(workflowId);

        for (WorkflowTrigger workflowTrigger : WorkflowTrigger.ofEnabled(workflow)) {
            if (!isSubscribed(workflowTrigger, workflowId, appEventId)) {
                continue;
            }

            WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
                platformType, jobPrincipalId, workflowUuid, workflowTrigger.getName());

            if (!webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)) {
                workflowExecutionIds.add(workflowExecutionId);
            }
        }

        return workflowExecutionIds;
    }

    private static String getWorkflowLabel(ConnectedUserProjectWorkflow connectedUserProjectWorkflow) {
        if (connectedUserProjectWorkflow.getAutomationUuid() != null) {
            return connectedUserProjectWorkflow.getAutomationUuid();
        }

        if (connectedUserProjectWorkflow.getCopiedFromWorkflowUuid() != null) {
            return connectedUserProjectWorkflow.getCopiedFromWorkflowUuid();
        }

        return "connectedUserProjectWorkflow:" + connectedUserProjectWorkflow.getId();
    }

    private static boolean isSubscribed(WorkflowTrigger workflowTrigger, String workflowId, long appEventId) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        if (!Objects.equals(workflowNodeType.name(), APP_EVENT) ||
            !Objects.equals(workflowNodeType.operation(), NEW_EVENT)) {

            return false;
        }

        Map<String, ?> parameters = workflowTrigger.getParameters();

        Object selectedAppEventId = parameters.get(APP_EVENT_ID);

        return switch (selectedAppEventId) {
            case Integer integerValue -> integerValue == appEventId;
            case Long longValue -> longValue == appEventId;
            case String stringValue when NumberUtils.isDigits(stringValue) -> stringValue.equals(
                String.valueOf(appEventId));
            case null, default -> {
                log.warn(
                    "App Event trigger {} of workflow {} has no event selected, so no event starts it",
                    workflowTrigger.getName(), workflowId);

                yield false;
            }
        };
    }
}
