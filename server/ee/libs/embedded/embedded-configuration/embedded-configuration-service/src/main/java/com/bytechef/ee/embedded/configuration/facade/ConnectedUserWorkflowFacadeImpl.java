/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.security.SkipAutomationAuthorization;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConfirmationTokenService;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConfirmationTokenService.Action;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRunAuthentication;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowDetails;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowDetailsResolver;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowPostProcessor;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowReference;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowSystemPrompt;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowTarget;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.WorkflowSummaryRenderer;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowTemplateDTO;
import com.bytechef.ee.embedded.configuration.exception.ConnectedUserWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
@SkipAutomationAuthorization
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class ConnectedUserWorkflowFacadeImpl implements ConnectedUserWorkflowFacade {

    private static final Logger log = LoggerFactory.getLogger(ConnectedUserWorkflowFacadeImpl.class);

    private static final String CHANGE_IN_PROGRESS_MESSAGE =
        "Another workflow change is still running. Try again in a minute.";
    private static final String CONFIRMATION_INVALID_MESSAGE =
        "This confirmation is no longer valid: it expired or the workflow changed since. Call this tool again "
            + "without a confirmationToken to ask the user again.";
    private static final String GENERATIONS_BUSY_MESSAGE =
        "Too many workflows are being built right now. Try again in a minute.";
    private static final String NOT_FOUND_MESSAGE = "There is no such workflow in this group.";
    private static final String PUBLISH_DESCRIPTION = "Built by an AI agent";

    private final Set<TenantConnectedUser> changingConnectedUsers = ConcurrentHashMap.newKeySet();
    private final Clock clock;
    private final ApplicationProperties.Embedded.ConnectedUserWorkflow connectedUserWorkflowProperties;
    private final ConnectedUserWorkflowDetailsResolver connectedUserWorkflowDetailsResolver;
    private final ConfirmationTokenService confirmationTokenService;
    private final ConnectedUserProjectFacade connectedUserProjectFacade;
    private final ConnectedUserProjectService connectedUserProjectService;
    private final ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService;
    private final ConnectedUserWorkflowConnectionResolver connectedUserWorkflowConnectionResolver;
    private final Map<TenantConnectedUser, GenerationCount> generationCounts = new ConcurrentHashMap<>();
    private final Semaphore generationSemaphore;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectWorkflowService projectWorkflowService;
    private final TransactionTemplate transactionTemplate;
    private final WorkflowComponentResolver workflowComponentResolver;
    private final WorkflowService workflowService;

    @Autowired
    public ConnectedUserWorkflowFacadeImpl(
        ApplicationProperties applicationProperties,
        ConnectedUserWorkflowDetailsResolver connectedUserWorkflowDetailsResolver,
        ConfirmationTokenService confirmationTokenService, ConnectedUserProjectFacade connectedUserProjectFacade,
        ConnectedUserProjectService connectedUserProjectService,
        ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService,
        ConnectedUserWorkflowConnectionResolver connectedUserWorkflowConnectionResolver,
        PlatformTransactionManager platformTransactionManager, ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ProjectWorkflowService projectWorkflowService, WorkflowComponentResolver workflowComponentResolver,
        WorkflowService workflowService) {

        this(
            applicationProperties, connectedUserWorkflowDetailsResolver, confirmationTokenService,
            connectedUserProjectFacade, connectedUserProjectService, connectedUserProjectWorkflowService,
            connectedUserWorkflowConnectionResolver, platformTransactionManager, projectDeploymentService,
            projectDeploymentWorkflowService, projectWorkflowService, workflowComponentResolver, workflowService,
            Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    ConnectedUserWorkflowFacadeImpl(
        ApplicationProperties applicationProperties,
        ConnectedUserWorkflowDetailsResolver connectedUserWorkflowDetailsResolver,
        ConfirmationTokenService confirmationTokenService, ConnectedUserProjectFacade connectedUserProjectFacade,
        ConnectedUserProjectService connectedUserProjectService,
        ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService,
        ConnectedUserWorkflowConnectionResolver connectedUserWorkflowConnectionResolver,
        PlatformTransactionManager platformTransactionManager, ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ProjectWorkflowService projectWorkflowService, WorkflowComponentResolver workflowComponentResolver,
        WorkflowService workflowService, Clock clock) {

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        this.clock = clock;
        this.connectedUserWorkflowProperties = embedded.getConnectedUserWorkflow();

        int maxConcurrentGenerations = connectedUserWorkflowProperties.getMaxConcurrentGenerations();

        this.generationSemaphore = new Semaphore(
            isLimited(maxConcurrentGenerations) ? maxConcurrentGenerations : Integer.MAX_VALUE);
        this.connectedUserWorkflowDetailsResolver = connectedUserWorkflowDetailsResolver;
        this.confirmationTokenService = confirmationTokenService;
        this.connectedUserProjectFacade = connectedUserProjectFacade;
        this.connectedUserProjectService = connectedUserProjectService;
        this.connectedUserProjectWorkflowService = connectedUserProjectWorkflowService;
        this.connectedUserWorkflowConnectionResolver = connectedUserWorkflowConnectionResolver;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectWorkflowService = projectWorkflowService;
        this.transactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.workflowComponentResolver = workflowComponentResolver;
        this.workflowService = workflowService;
    }

    @Override
    public ConnectedUserWorkflowResultDTO build(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String prompt) {

        requireText(prompt, "prompt");

        return runAsConnectedUser(connectedUserRun, () -> runExclusively(connectedUserRun, () -> {
            acquireGeneration();

            try {
                reserveGeneration(connectedUserRun);

                return doBuild(connectedUserRun, connectedUserWorkflowTarget, prompt);
            } finally {
                generationSemaphore.release();
            }
        }));
    }

    @Override
    public ConnectedUserWorkflowResultDTO delete(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String workflowUuid,
        @Nullable String confirmationToken) {

        if (StringUtils.isBlank(confirmationToken)) {
            return runAsConnectedUser(
                connectedUserRun, () -> askToDelete(connectedUserRun, connectedUserWorkflowTarget, workflowUuid));
        }

        return runAsConnectedUser(connectedUserRun, () -> runExclusively(connectedUserRun, () -> {
            ConnectedUserWorkflowReference connectedUserWorkflowReference = getConnectedUserWorkflow(
                connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

            ConnectedUserWorkflowDetails connectedUserWorkflowDetails =
                connectedUserWorkflowDetailsResolver.getDetails(connectedUserWorkflowReference);

            verify(confirmationToken, getSubject(connectedUserRun, connectedUserWorkflowReference), Action.DELETE);

            connectedUserProjectFacade.deleteProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, connectedUserRun.environment());

            return new ConnectedUserWorkflowResultDTO(connectedUserWorkflowDetails.name() + " is deleted.",
                workflowUuid, null);
        }));
    }

    @Override
    public ConnectedUserWorkflowResultDTO disable(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid) {

        return runAsConnectedUser(connectedUserRun, () -> {
            ConnectedUserWorkflowReference connectedUserWorkflowReference = getConnectedUserWorkflow(
                connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

            connectedUserProjectFacade.enableProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, false, getEnvironmentId(connectedUserRun));

            ConnectedUserWorkflowDetails connectedUserWorkflowDetails =
                connectedUserWorkflowDetailsResolver.getDetails(connectedUserWorkflowReference);

            return new ConnectedUserWorkflowResultDTO(connectedUserWorkflowDetails.name() + " is paused.", workflowUuid,
                null);
        });
    }

    @Override
    public ConnectedUserWorkflowResultDTO enable(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String workflowUuid,
        @Nullable String confirmationToken) {

        if (StringUtils.isBlank(confirmationToken)) {
            return runAsConnectedUser(
                connectedUserRun, () -> askToEnable(connectedUserRun, connectedUserWorkflowTarget, workflowUuid));
        }

        return runAsConnectedUser(connectedUserRun, () -> runExclusively(connectedUserRun, () -> {
            Boolean alreadyEnabled = transactionTemplate.execute(
                transactionStatus -> doEnable(connectedUserRun, connectedUserWorkflowTarget, workflowUuid,
                    confirmationToken));

            if (Boolean.TRUE.equals(alreadyEnabled)) {
                return alreadyOn(connectedUserRun, connectedUserWorkflowTarget, workflowUuid);
            }

            ConnectedUserWorkflowReference enabledConnectedUserWorkflowReference = getConnectedUserWorkflow(
                connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

            ConnectedUserWorkflowDetails connectedUserWorkflowDetails = connectedUserWorkflowDetailsResolver.getDetails(
                enabledConnectedUserWorkflowReference);

            return new ConnectedUserWorkflowResultDTO(
                connectedUserWorkflowDetails.name() + " is on.", workflowUuid, null);
        }));
    }

    @Override
    public ConnectedUserWorkflowRunTarget getRunTarget(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid) {

        return runAsConnectedUser(connectedUserRun, () -> {
            ConnectedUserWorkflowReference connectedUserWorkflowReference = getConnectedUserWorkflow(
                connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

            return connectedUserWorkflowDetailsResolver.fetchRunTarget(connectedUserWorkflowReference)
                .orElseThrow(ConnectedUserWorkflowFacadeImpl::newNotFoundException);
        });
    }

    @Override
    public List<ConnectedUserWorkflowDTO> getWorkflows(ConnectedUserRun connectedUserRun, @Nullable String group) {
        return runAsConnectedUser(connectedUserRun, () -> {
            List<ConnectedUserWorkflowDTO> connectedUserWorkflowDTOs = new ArrayList<>();

            for (ConnectedUserWorkflowReference connectedUserWorkflowReference : connectedUserWorkflowDetailsResolver
                .getConnectedUserWorkflows(
                    connectedUserRun)) {

                if (group != null && !Objects.equals(connectedUserWorkflowReference.group(), group)) {
                    continue;
                }

                ConnectedUserWorkflowDetails connectedUserWorkflowDetails =
                    connectedUserWorkflowDetailsResolver.getDetails(
                        connectedUserWorkflowReference);

                connectedUserWorkflowDTOs.add(
                    new ConnectedUserWorkflowDTO(
                        connectedUserWorkflowReference.workflowUuid(), connectedUserWorkflowDetails.name(),
                        getStatus(connectedUserWorkflowReference), connectedUserWorkflowReference.group(),
                        connectedUserWorkflowDetails.lastRunStatus(),
                        connectedUserWorkflowDetails.lastRunDate()));
            }

            return connectedUserWorkflowDTOs;
        });
    }

    @Override
    public ConnectedUserWorkflowResultDTO update(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String workflowUuid,
        String change) {

        requireText(workflowUuid, "workflowUuid");
        requireText(change, "change");

        return runAsConnectedUser(connectedUserRun, () -> runExclusively(connectedUserRun, () -> {
            ConnectedUserWorkflowReference connectedUserWorkflowReference = getConnectedUserWorkflow(
                connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

            acquireGeneration();

            try {
                reserveGeneration(connectedUserRun);

                return doUpdate(connectedUserRun, connectedUserWorkflowTarget, connectedUserWorkflowReference, change);
            } finally {
                generationSemaphore.release();
            }
        }));
    }

    private static ConnectedUserWorkflowDTO.Status
        getStatus(ConnectedUserWorkflowReference connectedUserWorkflowReference) {
        return connectedUserWorkflowReference.enabled() ? ConnectedUserWorkflowDTO.Status.ACTIVE
            : ConnectedUserWorkflowDTO.Status.PAUSED;
    }

    private static boolean isLimited(int limit) {
        return limit > 0;
    }

    private static long getEnvironmentId(ConnectedUserRun connectedUserRun) {
        Environment environment = connectedUserRun.environment();

        return environment.ordinal();
    }

    private static ConfigurationException newNotFoundException() {
        return new ConfigurationException(NOT_FOUND_MESSAGE,
            ConnectedUserWorkflowErrorType.CONNECTED_USER_WORKFLOW_NOT_FOUND);
    }

    private static void requireText(@Nullable String value, String name) {
        if (StringUtils.isBlank(value)) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

    private static <T> T callSkippingChecks(Supplier<T> supplier) {
        try {
            return AutomationAuthorizationContext.callSkippingChecks(supplier::get);
        } catch (RuntimeException | Error exception) {
            throw exception;
        } catch (Throwable throwable) {
            throw new IllegalStateException(throwable);
        }
    }

    private static <T> T runAsConnectedUser(ConnectedUserRun connectedUserRun, Supplier<T> supplier) {
        return SecurityUtils.runAs(
            ConnectedUserRunAuthentication.of(connectedUserRun), () -> callSkippingChecks(supplier));
    }

    private <T> T runExclusively(ConnectedUserRun connectedUserRun, Supplier<T> supplier) {
        TenantConnectedUser tenantConnectedUser = TenantConnectedUser.of(connectedUserRun);

        if (!changingConnectedUsers.add(tenantConnectedUser)) {
            throw new ConfigurationException(CHANGE_IN_PROGRESS_MESSAGE, ConnectedUserWorkflowErrorType.LIMIT_REACHED);
        }

        try {
            return supplier.get();
        } finally {
            changingConnectedUsers.remove(tenantConnectedUser);
        }
    }

    private void acquireGeneration() {
        if (!generationSemaphore.tryAcquire()) {
            throw new ConfigurationException(GENERATIONS_BUSY_MESSAGE, ConnectedUserWorkflowErrorType.LIMIT_REACHED);
        }
    }

    private ConnectedUserWorkflowResultDTO askToDelete(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid) {

        ConnectedUserWorkflowReference connectedUserWorkflowReference = getConnectedUserWorkflow(
            connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

        ConnectedUserWorkflowDetails connectedUserWorkflowDetails =
            connectedUserWorkflowDetailsResolver.getDetails(connectedUserWorkflowReference);

        return new ConnectedUserWorkflowResultDTO(
            "Ask the user to confirm deleting " + connectedUserWorkflowDetails.name()
                + ". Do not call this tool again until the user has answered.",
            workflowUuid,
            confirmationTokenService.issue(getSubject(connectedUserRun, connectedUserWorkflowReference),
                Action.DELETE));
    }

    private ConnectedUserWorkflowResultDTO askToEnable(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid) {

        ConnectedUserWorkflowReference connectedUserWorkflowReference = getConnectedUserWorkflow(
            connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

        ConnectedUserWorkflowDetails connectedUserWorkflowDetails =
            connectedUserWorkflowDetailsResolver.getDetails(connectedUserWorkflowReference);

        if (getStatus(connectedUserWorkflowReference) != ConnectedUserWorkflowDTO.Status.PAUSED) {
            return new ConnectedUserWorkflowResultDTO(
                connectedUserWorkflowDetails.name() + " is already on.", workflowUuid, null);
        }

        checkActiveLimit(connectedUserRun);

        return new ConnectedUserWorkflowResultDTO(
            "Ask the user to confirm turning on " + connectedUserWorkflowDetails.name()
                + ". Do not call this tool again until the user has answered.",
            workflowUuid,
            confirmationTokenService.issue(
                getSubject(connectedUserRun, connectedUserWorkflowReference), Action.ENABLE));
    }

    private void checkActiveLimit(ConnectedUserRun connectedUserRun) {
        int maxActiveWorkflows = connectedUserWorkflowProperties.getMaxActiveWorkflowsPerUser();

        if (!isLimited(maxActiveWorkflows)) {
            return;
        }

        long activeCount = connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)
            .stream()
            .filter(ConnectedUserWorkflowReference::enabled)
            .count();

        if (activeCount >= maxActiveWorkflows) {
            throw new ConfigurationException(
                "You have " + maxActiveWorkflows + " workflows turned on, the most allowed. Turn one off first.",
                ConnectedUserWorkflowErrorType.LIMIT_REACHED);
        }
    }

    private void checkDailyLimit(ConnectedUserRun connectedUserRun) {
        int maxGenerationsPerDay = connectedUserWorkflowProperties.getMaxGenerationsPerUserPerDay();

        if (!isLimited(maxGenerationsPerDay)) {
            return;
        }

        LocalDate today = LocalDate.now(clock);

        if (countCreatedOn(connectedUserRun, today) >= maxGenerationsPerDay) {
            throw newDailyLimitException(maxGenerationsPerDay);
        }
    }

    private long countCreatedOn(ConnectedUserRun connectedUserRun, LocalDate day) {
        ZonedDateTime startOfDay = day.atStartOfDay(ZoneOffset.UTC);

        Instant since = startOfDay.toInstant();

        return connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)
            .stream()
            .map(ConnectedUserWorkflowReference::createdDate)
            .filter(createdDate -> createdDate != null && !createdDate.isBefore(since))
            .count();
    }

    private static ConfigurationException newDailyLimitException(int maxGenerationsPerDay) {
        return new ConfigurationException(
            "You built or changed " + maxGenerationsPerDay + " workflows today, the most allowed per day. "
                + "Try again tomorrow.",
            ConnectedUserWorkflowErrorType.LIMIT_REACHED);
    }

    private void reserveGeneration(ConnectedUserRun connectedUserRun) {
        int maxGenerationsPerDay = connectedUserWorkflowProperties.getMaxGenerationsPerUserPerDay();

        if (!isLimited(maxGenerationsPerDay)) {
            return;
        }

        LocalDate today = LocalDate.now(clock);

        Set<Map.Entry<TenantConnectedUser, GenerationCount>> generationCountEntries = generationCounts.entrySet();

        generationCountEntries.removeIf(entry -> {
            GenerationCount generationCount = entry.getValue();

            return !today.equals(generationCount.day());
        });

        TenantConnectedUser tenantConnectedUser = TenantConnectedUser.of(connectedUserRun);

        GenerationCount generationCount = generationCounts.get(tenantConnectedUser);

        long startedToday = generationCount == null ? 0 : generationCount.count();

        long usedToday = Math.max(startedToday, countCreatedOn(connectedUserRun, today));

        if (usedToday >= maxGenerationsPerDay) {
            throw newDailyLimitException(maxGenerationsPerDay);
        }

        generationCounts.put(tenantConnectedUser, new GenerationCount(today, usedToday + 1));
    }

    private ConnectedUserWorkflowResultDTO alreadyOn(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid) {

        ConnectedUserWorkflowReference connectedUserWorkflowReference = getConnectedUserWorkflow(
            connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

        ConnectedUserWorkflowDetails connectedUserWorkflowDetails =
            connectedUserWorkflowDetailsResolver.getDetails(connectedUserWorkflowReference);

        return new ConnectedUserWorkflowResultDTO(
            connectedUserWorkflowDetails.name() + " is already on.", workflowUuid, null);
    }

    private boolean doEnable(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String workflowUuid,
        String confirmationToken) {

        connectedUserProjectService.lockConnectedUser(
            connectedUserRun.externalUserId(), connectedUserRun.environment());

        ConnectedUserWorkflowReference connectedUserWorkflowReference = getConnectedUserWorkflow(
            connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

        if (connectedUserWorkflowReference.enabled()) {
            return true;
        }

        verify(
            confirmationToken, getSubject(connectedUserRun, connectedUserWorkflowReference), Action.ENABLE);

        checkActiveLimit(connectedUserRun);

        publishWithInputs(connectedUserRun, connectedUserWorkflowTarget, workflowUuid, false);

        connectedUserProjectFacade.enableProjectWorkflow(
            connectedUserRun.externalUserId(), workflowUuid, true, getEnvironmentId(connectedUserRun));

        return false;
    }

    private ConnectedUserWorkflowResultDTO doBuild(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String prompt) {

        String externalUserId = connectedUserRun.externalUserId();
        Environment environment = connectedUserRun.environment();

        String workflowUuid = connectedUserProjectFacade.createProjectWorkflow(
            externalUserId, prompt,
            ConnectedUserWorkflowSystemPrompt.build(connectedUserWorkflowTarget.finalStepType()), environment,
            true);

        try {
            finishGeneration(connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

            publishWithInputs(connectedUserRun, connectedUserWorkflowTarget, workflowUuid, true);

            return summarize(connectedUserRun, connectedUserWorkflowTarget, workflowUuid);
        } catch (RuntimeException runtimeException) {
            try {
                connectedUserProjectFacade.deleteProjectWorkflow(externalUserId, workflowUuid, environment);
            } catch (RuntimeException deleteException) {
                runtimeException.addSuppressed(deleteException);
            }

            log.error(
                "Building a workflow for connected user id={} failed", connectedUserRun.connectedUserId(),
                runtimeException);

            throw runtimeException;
        }
    }

    private ConnectedUserWorkflowResultDTO doUpdate(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        ConnectedUserWorkflowReference connectedUserWorkflowReference, String change) {

        String workflowUuid = connectedUserWorkflowReference.workflowUuid();

        String workflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        Workflow originalWorkflow = workflowService.getWorkflow(workflowId);

        String originalDefinition = originalWorkflow.getDefinition();

        boolean published = false;

        try {
            connectedUserProjectFacade.updateProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, change,
                ConnectedUserWorkflowSystemPrompt.build(connectedUserWorkflowTarget.finalStepType()),
                connectedUserRun.environment(),
                true);

            finishGeneration(connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

            publishWithInputs(connectedUserRun, connectedUserWorkflowTarget, workflowUuid, false);

            published = true;

            return summarize(connectedUserRun, connectedUserWorkflowTarget, workflowUuid);
        } catch (RuntimeException runtimeException) {
            if (!published) {
                try {
                    writeDefinition(workflowId, originalDefinition);
                } catch (RuntimeException restoreException) {
                    runtimeException.addSuppressed(restoreException);
                }
            }

            log.error(
                "Updating workflow {} for connected user id={} failed", workflowUuid,
                connectedUserRun.connectedUserId(), runtimeException);

            throw runtimeException;
        }
    }

    private void finishGeneration(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid) {

        String workflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        Workflow workflow = workflowService.getWorkflow(workflowId);

        String definition = workflow.getDefinition();

        String processedDefinition = ConnectedUserWorkflowPostProcessor.ensureFinalStep(
            definition, connectedUserWorkflowTarget.finalStepType());

        Map<String, ?> definitionMap = JsonUtils.readMap(definition);
        Map<String, ?> processedDefinitionMap = JsonUtils.readMap(processedDefinition);

        if (!Objects.equals(definitionMap, processedDefinitionMap)) {
            connectedUserProjectFacade.updateProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, processedDefinition, connectedUserRun.environment());
        }
    }

    private ConnectedUserProject getConnectedUserProject(ConnectedUserRun connectedUserRun) {
        Optional<ConnectedUserProject> connectedUserProjectOptional =
            connectedUserProjectService.fetchConnectUserProject(
                connectedUserRun.externalUserId(), connectedUserRun.environment());

        return connectedUserProjectOptional.orElseThrow(ConnectedUserWorkflowFacadeImpl::newNotFoundException);
    }

    private ConnectedUserWorkflowReference getConnectedUserWorkflow(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid) {

        requireText(workflowUuid, "workflowUuid");

        return connectedUserWorkflowDetailsResolver.fetchConnectedUserWorkflow(connectedUserRun, workflowUuid)
            .filter(connectedUserWorkflowReference -> Objects.equals(
                connectedUserWorkflowReference.group(), connectedUserWorkflowTarget.group()))
            .orElseThrow(ConnectedUserWorkflowFacadeImpl::newNotFoundException);
    }

    private Set<String> getConnectionComponentNames(Workflow workflow) {
        Set<String> connectionComponentNames = new HashSet<>();

        for (ConnectedUserWorkflowTemplateDTO.Component component : workflowComponentResolver.getComponents(workflow)) {
            if (component.connectionRequired()) {
                connectionComponentNames.add(component.name());
            }
        }

        return connectionComponentNames;
    }

    private Optional<List<String>> fetchMissingConnectionComponents(
        ConnectedUserRun connectedUserRun, Workflow workflow) {

        ResolvedWorkflowConnections resolvedWorkflowConnections;

        try {
            resolvedWorkflowConnections = connectedUserWorkflowConnectionResolver.resolve(
                workflow.getId(), connectedUserRun.connectedUserId(), Map.of(), List.of(), Map.of());
        } catch (RuntimeException runtimeException) {
            log.error(
                "Unable to resolve the missing connections of workflow id={}", workflow.getId(), runtimeException);

            return Optional.empty();
        }

        List<String> missingComponentNames = resolvedWorkflowConnections.missingComponentNames();

        if (missingComponentNames.isEmpty()) {
            return Optional.of(List.of());
        }

        List<ConnectedUserWorkflowTemplateDTO.Component> components = workflowComponentResolver.getComponents(
            workflow);

        List<String> missingConnectionComponents = new ArrayList<>();

        for (String missingComponentName : missingComponentNames) {
            String title = components.stream()
                .filter(component -> Objects.equals(component.name(), missingComponentName))
                .map(ConnectedUserWorkflowTemplateDTO.Component::title)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .orElse(missingComponentName);

            missingConnectionComponents.add(title);
        }

        return Optional.of(missingConnectionComponents);
    }

    private @Nullable Integer getPublishedVersion(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowReference connectedUserWorkflowReference) {

        ConnectedUserProject connectedUserProject = getConnectedUserProject(connectedUserRun);

        ProjectWorkflow lastProjectWorkflow = projectWorkflowService.getLastProjectWorkflow(
            connectedUserWorkflowReference.projectId(), connectedUserWorkflowReference.workflowUuid());

        ConnectedUserProjectWorkflow connectedUserProjectWorkflow =
            connectedUserProjectWorkflowService.getConnectedUserProjectWorkflow(
                connectedUserProject.getId(), lastProjectWorkflow.getId());

        return connectedUserProjectWorkflow.getWorkflowVersion();
    }

    private ConfirmationTokenService.Subject getSubject(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowReference connectedUserWorkflowReference) {

        String workflowUuid = connectedUserWorkflowReference.workflowUuid();

        String lastWorkflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        Workflow lastWorkflow = workflowService.getWorkflow(lastWorkflowId);
        Workflow deployedWorkflow = workflowService.getWorkflow(connectedUserWorkflowReference.workflowId());

        String revision = sha256(lastWorkflow.getDefinition()) + ":" + sha256(deployedWorkflow.getDefinition()) + ":"
            + getPublishedVersion(connectedUserRun, connectedUserWorkflowReference);

        return new ConfirmationTokenService.Subject(
            workflowUuid, connectedUserRun.connectedUserId(), connectedUserWorkflowReference.group(), revision);
    }

    private static String sha256(String value) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            byte[] digest = messageDigest.digest(value.getBytes(StandardCharsets.UTF_8));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(digest);
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException(noSuchAlgorithmException);
        }
    }

    private void publishWithInputs(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String workflowUuid,
        boolean newWorkflow) {

        Map<String, Object> inputs = new LinkedHashMap<>();

        inputs.put(ConnectedUserWorkflowPostProcessor.GROUP_INPUT, connectedUserWorkflowTarget.group());

        long environmentId = getEnvironmentId(connectedUserRun);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            connectedUserProjectService.lockConnectedUser(
                connectedUserRun.externalUserId(), connectedUserRun.environment());

            if (newWorkflow) {
                checkDailyLimit(connectedUserRun);
            }

            connectedUserProjectFacade.bindWorkflowNodeConnections(
                connectedUserRun.externalUserId(), workflowUuid, connectedUserRun.environment());

            connectedUserProjectFacade.publishProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, PUBLISH_DESCRIPTION, environmentId);

            updateTargetInputs(connectedUserRun, workflowUuid, inputs);
        });
    }

    private void updateTargetInputs(
        ConnectedUserRun connectedUserRun, String workflowUuid, Map<String, Object> targetInputs) {

        ConnectedUserProject connectedUserProject = getConnectedUserProject(connectedUserRun);

        long projectDeploymentId = projectDeploymentService.getProjectDeploymentId(
            connectedUserProject.getProjectId(), connectedUserRun.environment());

        Optional<String> workflowIdOptional = projectWorkflowService.fetchProjectWorkflowWorkflowId(
            projectDeploymentId, workflowUuid);

        String workflowId = workflowIdOptional.orElseThrow(ConnectedUserWorkflowFacadeImpl::newNotFoundException);

        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentId, workflowId);

        Map<String, Object> inputs = new LinkedHashMap<>(projectDeploymentWorkflow.getInputs());

        inputs.putAll(targetInputs);

        projectDeploymentWorkflow.setInputs(inputs);

        projectDeploymentWorkflowService.update(projectDeploymentWorkflow);
    }

    private ConnectedUserWorkflowResultDTO summarize(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid) {

        ConnectedUserWorkflowReference connectedUserWorkflowReference = getConnectedUserWorkflow(
            connectedUserRun, connectedUserWorkflowTarget, workflowUuid);

        Workflow workflow = workflowService.getWorkflow(connectedUserWorkflowReference.workflowId());

        ConnectedUserWorkflowDTO.Status status = getStatus(connectedUserWorkflowReference);

        Optional<List<String>> missingConnectionComponentsOptional = fetchMissingConnectionComponents(
            connectedUserRun, workflow);

        String summary = WorkflowSummaryRenderer.render(
            workflow, connectedUserWorkflowTarget.finalStepType(),
            missingConnectionComponentsOptional.orElse(List.of()),
            missingConnectionComponentsOptional.isPresent(), List.of(), getConnectionComponentNames(workflow), status);

        String confirmationToken = null;

        if (status == ConnectedUserWorkflowDTO.Status.PAUSED) {
            confirmationToken = confirmationTokenService.issue(
                getSubject(connectedUserRun, connectedUserWorkflowReference), Action.ENABLE);
        }

        return new ConnectedUserWorkflowResultDTO(summary, workflowUuid, confirmationToken);
    }

    private void verify(String confirmationToken, ConfirmationTokenService.Subject subject, Action action) {
        try {
            confirmationTokenService.verify(confirmationToken, subject, action);
        } catch (ConfigurationException configurationException) {
            log.warn(
                "Refused a {} confirmation for workflow {} of connected user {}: {}", action, subject.workflowUuid(),
                subject.connectedUserId(), configurationException.getMessage());

            throw new ConfigurationException(
                CONFIRMATION_INVALID_MESSAGE, ConnectedUserWorkflowErrorType.CONFIRMATION_INVALID);
        }
    }

    private void writeDefinition(String workflowId, String definition) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        if (!Objects.equals(workflow.getDefinition(), definition)) {
            workflowService.update(workflowId, definition, workflow.getVersion());
        }
    }

    private record GenerationCount(LocalDate day, long count) {
    }

    private record TenantConnectedUser(String tenantId, long connectedUserId) {

        static TenantConnectedUser of(ConnectedUserRun connectedUserRun) {
            return new TenantConnectedUser(TenantContext.getCurrentTenantId(), connectedUserRun.connectedUserId());
        }
    }
}
