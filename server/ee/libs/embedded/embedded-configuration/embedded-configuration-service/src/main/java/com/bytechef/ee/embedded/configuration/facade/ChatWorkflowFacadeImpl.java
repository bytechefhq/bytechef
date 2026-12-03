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
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.security.SkipAutomationAuthorization;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowTemplateDTO;
import com.bytechef.ee.embedded.configuration.exception.ChatWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowDetails;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowDetailsResolver;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowPostProcessor;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowReference;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowSystemPrompt;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowTarget;
import com.bytechef.ee.embedded.configuration.hostapp.ConfirmationTokenService;
import com.bytechef.ee.embedded.configuration.hostapp.ConfirmationTokenService.Action;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRunAuthentication;
import com.bytechef.ee.embedded.configuration.hostapp.WorkflowSummaryRenderer;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
public class ChatWorkflowFacadeImpl implements ChatWorkflowFacade {

    private static final Logger log = LoggerFactory.getLogger(ChatWorkflowFacadeImpl.class);

    private static final DateTimeFormatter NEXT_RUN_FORMATTER = DateTimeFormatter
        .ofPattern("EEEE d MMMM yyyy 'at' HH:mm 'UTC'", Locale.ENGLISH)
        .withZone(ZoneOffset.UTC);

    private static final String CHANGE_IN_PROGRESS_MESSAGE =
        "Another workflow change is still running. Try again in a minute.";
    private static final String GENERATIONS_BUSY_MESSAGE =
        "Too many workflows are being built right now. Try again in a minute.";
    private static final String NOT_FOUND_MESSAGE = "There is no such workflow in this chat.";
    private static final String NOT_CONFIRMED_MESSAGE = "The user has not confirmed this yet. Ask the user first.";
    private static final String PUBLISH_DESCRIPTION = "Built in a chat";

    private final Set<Long> changingConnectedUserIds = ConcurrentHashMap.newKeySet();
    private final ApplicationProperties.Embedded.ChatWorkflow chatWorkflowProperties;
    private final ChatWorkflowDetailsResolver chatWorkflowDetailsResolver;
    private final ConfirmationTokenService confirmationTokenService;
    private final ConnectedUserProjectFacade connectedUserProjectFacade;
    private final ConnectedUserProjectService connectedUserProjectService;
    private final ConnectedUserWorkflowConnectionResolver connectedUserWorkflowConnectionResolver;
    private final Semaphore generationSemaphore;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectWorkflowService projectWorkflowService;
    private final TransactionTemplate transactionTemplate;
    private final WorkflowComponentResolver workflowComponentResolver;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public ChatWorkflowFacadeImpl(
        ApplicationProperties applicationProperties, ChatWorkflowDetailsResolver chatWorkflowDetailsResolver,
        ConfirmationTokenService confirmationTokenService, ConnectedUserProjectFacade connectedUserProjectFacade,
        ConnectedUserProjectService connectedUserProjectService,
        ConnectedUserWorkflowConnectionResolver connectedUserWorkflowConnectionResolver,
        PlatformTransactionManager platformTransactionManager, ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ProjectWorkflowService projectWorkflowService, WorkflowComponentResolver workflowComponentResolver,
        WorkflowService workflowService) {

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        this.chatWorkflowProperties = embedded.getChatWorkflow();

        int maxConcurrentGenerations = chatWorkflowProperties.getMaxConcurrentGenerations();

        this.generationSemaphore = new Semaphore(
            isLimited(maxConcurrentGenerations) ? maxConcurrentGenerations : Integer.MAX_VALUE);
        this.chatWorkflowDetailsResolver = chatWorkflowDetailsResolver;
        this.confirmationTokenService = confirmationTokenService;
        this.connectedUserProjectFacade = connectedUserProjectFacade;
        this.connectedUserProjectService = connectedUserProjectService;
        this.connectedUserWorkflowConnectionResolver = connectedUserWorkflowConnectionResolver;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectWorkflowService = projectWorkflowService;
        this.transactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.workflowComponentResolver = workflowComponentResolver;
        this.workflowService = workflowService;
    }

    @Override
    public ChatWorkflowResultDTO build(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String prompt) {

        requireText(prompt, "prompt");

        return runAsConnectedUser(connectedUserRun, () -> runExclusively(connectedUserRun, () -> {
            checkDailyLimit(connectedUserRun);

            acquireGeneration();

            try {
                return doBuild(connectedUserRun, chatWorkflowTarget, prompt);
            } finally {
                generationSemaphore.release();
            }
        }));
    }

    @Override
    public ChatWorkflowResultDTO delete(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid,
        @Nullable String confirmationToken) {

        return runAsConnectedUser(connectedUserRun, () -> {
            ChatWorkflowReference chatWorkflowReference = getChatWorkflow(
                connectedUserRun, chatWorkflowTarget, workflowUuid);

            ChatWorkflowDetails chatWorkflowDetails = chatWorkflowDetailsResolver.getDetails(chatWorkflowReference);

            ConfirmationTokenService.Subject subject = getSubject(connectedUserRun, chatWorkflowReference);

            if (StringUtils.isBlank(confirmationToken)) {
                return new ChatWorkflowResultDTO(
                    "Ask the user to confirm deleting " + chatWorkflowDetails.name() + ".", workflowUuid,
                    confirmationTokenService.issue(subject, Action.DELETE, chatWorkflowTarget.signingSecret()));
            }

            verify(confirmationToken, subject, Action.DELETE, chatWorkflowTarget);

            connectedUserProjectFacade.deleteProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, connectedUserRun.environment());

            return new ChatWorkflowResultDTO(chatWorkflowDetails.name() + " is deleted.", workflowUuid, null);
        });
    }

    @Override
    public ChatWorkflowResultDTO disable(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid) {

        return runAsConnectedUser(connectedUserRun, () -> {
            ChatWorkflowReference chatWorkflowReference = getChatWorkflow(
                connectedUserRun, chatWorkflowTarget, workflowUuid);

            connectedUserProjectFacade.enableProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, false, getEnvironmentId(connectedUserRun));

            ChatWorkflowDetails chatWorkflowDetails = chatWorkflowDetailsResolver.getDetails(chatWorkflowReference);

            return new ChatWorkflowResultDTO(chatWorkflowDetails.name() + " is paused.", workflowUuid, null);
        });
    }

    @Override
    public ChatWorkflowResultDTO enable(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid,
        @Nullable String confirmationToken) {

        if (StringUtils.isBlank(confirmationToken)) {
            throw new ConfigurationException(NOT_CONFIRMED_MESSAGE, ChatWorkflowErrorType.CONFIRMATION_INVALID);
        }

        return runAsConnectedUser(connectedUserRun, () -> runExclusively(connectedUserRun, () -> {
            transactionTemplate.executeWithoutResult(
                transactionStatus -> doEnable(connectedUserRun, chatWorkflowTarget, workflowUuid, confirmationToken));

            ChatWorkflowReference enabledChatWorkflowReference = getChatWorkflow(
                connectedUserRun, chatWorkflowTarget, workflowUuid);

            ChatWorkflowDetails chatWorkflowDetails = chatWorkflowDetailsResolver.getDetails(
                enabledChatWorkflowReference);

            Instant nextRun = chatWorkflowDetails.nextRun();

            String message = nextRun == null
                ? chatWorkflowDetails.name() + " is on."
                : chatWorkflowDetails.name() + " is on. Next run " + NEXT_RUN_FORMATTER.format(nextRun) + ".";

            return new ChatWorkflowResultDTO(message, workflowUuid, null);
        }));
    }

    @Override
    public ChatWorkflowRunTarget getRunTarget(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid) {

        return runAsConnectedUser(connectedUserRun, () -> {
            ChatWorkflowReference chatWorkflowReference = getChatWorkflow(
                connectedUserRun, chatWorkflowTarget, workflowUuid);

            return chatWorkflowDetailsResolver.fetchRunTarget(chatWorkflowReference)
                .orElseThrow(ChatWorkflowFacadeImpl::newNotFoundException);
        });
    }

    @Override
    public List<ChatWorkflowDTO> getWorkflows(ConnectedUserRun connectedUserRun, @Nullable String chatId) {
        return runAsConnectedUser(connectedUserRun, () -> {
            List<ChatWorkflowDTO> chatWorkflowDTOs = new ArrayList<>();

            for (ChatWorkflowReference chatWorkflowReference : chatWorkflowDetailsResolver.getChatWorkflows(
                connectedUserRun)) {

                if (chatId != null && !Objects.equals(chatWorkflowReference.chatId(), chatId)) {
                    continue;
                }

                ChatWorkflowDetails chatWorkflowDetails = chatWorkflowDetailsResolver.getDetails(
                    chatWorkflowReference);

                chatWorkflowDTOs.add(
                    new ChatWorkflowDTO(
                        chatWorkflowReference.workflowUuid(), chatWorkflowDetails.name(),
                        getStatus(chatWorkflowReference), chatWorkflowReference.chatId(),
                        chatWorkflowDetails.nextRun(), chatWorkflowDetails.lastRunStatus(),
                        chatWorkflowDetails.lastRunDate()));
            }

            return chatWorkflowDTOs;
        });
    }

    @Override
    public ChatWorkflowResultDTO update(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid,
        String change) {

        requireText(workflowUuid, "workflowUuid");
        requireText(change, "change");

        return runAsConnectedUser(connectedUserRun, () -> runExclusively(connectedUserRun, () -> {
            ChatWorkflowReference chatWorkflowReference = getChatWorkflow(
                connectedUserRun, chatWorkflowTarget, workflowUuid);

            acquireGeneration();

            try {
                return doUpdate(connectedUserRun, chatWorkflowTarget, chatWorkflowReference, change);
            } finally {
                generationSemaphore.release();
            }
        }));
    }

    private static ChatWorkflowDTO.Status getStatus(ChatWorkflowReference chatWorkflowReference) {
        return chatWorkflowReference.enabled() ? ChatWorkflowDTO.Status.ACTIVE : ChatWorkflowDTO.Status.PAUSED;
    }

    private static boolean isLimited(int limit) {
        return limit > 0;
    }

    private static long getEnvironmentId(ConnectedUserRun connectedUserRun) {
        Environment environment = connectedUserRun.environment();

        return environment.ordinal();
    }

    private static ConfigurationException newNotFoundException() {
        return new ConfigurationException(NOT_FOUND_MESSAGE, ChatWorkflowErrorType.CHAT_WORKFLOW_NOT_FOUND);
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
        long connectedUserId = connectedUserRun.connectedUserId();

        if (!changingConnectedUserIds.add(connectedUserId)) {
            throw new ConfigurationException(CHANGE_IN_PROGRESS_MESSAGE, ChatWorkflowErrorType.LIMIT_REACHED);
        }

        try {
            return supplier.get();
        } finally {
            changingConnectedUserIds.remove(connectedUserId);
        }
    }

    private void acquireGeneration() {
        if (!generationSemaphore.tryAcquire()) {
            throw new ConfigurationException(GENERATIONS_BUSY_MESSAGE, ChatWorkflowErrorType.LIMIT_REACHED);
        }
    }

    private void checkActiveLimit(ConnectedUserRun connectedUserRun) {
        int maxActiveWorkflows = chatWorkflowProperties.getMaxActiveWorkflowsPerUser();

        if (!isLimited(maxActiveWorkflows)) {
            return;
        }

        long activeCount = chatWorkflowDetailsResolver.getChatWorkflows(connectedUserRun)
            .stream()
            .filter(ChatWorkflowReference::enabled)
            .count();

        if (activeCount >= maxActiveWorkflows) {
            throw new ConfigurationException(
                "You have " + maxActiveWorkflows + " workflows turned on, the most allowed. Turn one off first.",
                ChatWorkflowErrorType.LIMIT_REACHED);
        }
    }

    private void checkDailyLimit(ConnectedUserRun connectedUserRun) {
        int maxGenerationsPerDay = chatWorkflowProperties.getMaxGenerationsPerUserPerDay();

        if (!isLimited(maxGenerationsPerDay)) {
            return;
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        ZonedDateTime startOfDay = today.atStartOfDay(ZoneOffset.UTC);

        Instant since = startOfDay.toInstant();

        long createdToday = chatWorkflowDetailsResolver.getChatWorkflows(connectedUserRun)
            .stream()
            .map(ChatWorkflowReference::createdDate)
            .filter(createdDate -> createdDate != null && !createdDate.isBefore(since))
            .count();

        if (createdToday >= maxGenerationsPerDay) {
            throw new ConfigurationException(
                "You built " + maxGenerationsPerDay + " workflows today, the most allowed per day. Try again tomorrow.",
                ChatWorkflowErrorType.LIMIT_REACHED);
        }
    }

    private void doEnable(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid,
        String confirmationToken) {

        connectedUserProjectService.lockConnectedUser(
            connectedUserRun.externalUserId(), connectedUserRun.environment());

        ChatWorkflowReference chatWorkflowReference = getChatWorkflow(
            connectedUserRun, chatWorkflowTarget, workflowUuid);

        verify(
            confirmationToken, getSubject(connectedUserRun, chatWorkflowReference), Action.ENABLE, chatWorkflowTarget);

        if (!chatWorkflowReference.enabled()) {
            checkActiveLimit(connectedUserRun);
        }

        publishWithInputs(connectedUserRun, chatWorkflowTarget, workflowUuid, false);

        connectedUserProjectFacade.enableProjectWorkflow(
            connectedUserRun.externalUserId(), workflowUuid, true, getEnvironmentId(connectedUserRun));
    }

    private ChatWorkflowResultDTO doBuild(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String prompt) {

        String externalUserId = connectedUserRun.externalUserId();
        Environment environment = connectedUserRun.environment();

        String workflowUuid = connectedUserProjectFacade.createProjectWorkflow(
            externalUserId, prompt, ChatWorkflowSystemPrompt.build(chatWorkflowTarget.postMessageType()), environment,
            true);

        try {
            finishGeneration(connectedUserRun, chatWorkflowTarget, workflowUuid);

            publishWithInputs(connectedUserRun, chatWorkflowTarget, workflowUuid, true);

            return summarize(connectedUserRun, chatWorkflowTarget, workflowUuid);
        } catch (RuntimeException runtimeException) {
            try {
                connectedUserProjectFacade.deleteProjectWorkflow(externalUserId, workflowUuid, environment);
            } catch (RuntimeException deleteException) {
                runtimeException.addSuppressed(deleteException);
            }

            log.error(
                "Building a chat workflow for connected user id={} failed", connectedUserRun.connectedUserId(),
                runtimeException);

            throw runtimeException;
        }
    }

    private ChatWorkflowResultDTO doUpdate(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget,
        ChatWorkflowReference chatWorkflowReference, String change) {

        String workflowUuid = chatWorkflowReference.workflowUuid();

        String workflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        Workflow originalWorkflow = workflowService.getWorkflow(workflowId);

        String originalDefinition = originalWorkflow.getDefinition();

        boolean published = false;

        try {
            connectedUserProjectFacade.updateProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, change,
                ChatWorkflowSystemPrompt.build(chatWorkflowTarget.postMessageType()), connectedUserRun.environment(),
                true);

            finishGeneration(connectedUserRun, chatWorkflowTarget, workflowUuid);

            publishWithInputs(connectedUserRun, chatWorkflowTarget, workflowUuid, false);

            published = true;

            return summarize(connectedUserRun, chatWorkflowTarget, workflowUuid);
        } catch (RuntimeException runtimeException) {
            if (!published) {
                try {
                    writeDefinition(workflowId, originalDefinition);
                } catch (RuntimeException restoreException) {
                    runtimeException.addSuppressed(restoreException);
                }
            }

            log.error(
                "Updating chat workflow {} for connected user id={} failed", workflowUuid,
                connectedUserRun.connectedUserId(), runtimeException);

            throw runtimeException;
        }
    }

    private void finishGeneration(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid) {

        String workflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        Workflow workflow = workflowService.getWorkflow(workflowId);

        String definition = workflow.getDefinition();

        String processedDefinition = ChatWorkflowPostProcessor.ensurePostMessageStep(
            definition, chatWorkflowTarget.postMessageType());

        Map<String, ?> definitionMap = JsonUtils.readMap(definition);
        Map<String, ?> processedDefinitionMap = JsonUtils.readMap(processedDefinition);

        if (!Objects.equals(definitionMap, processedDefinitionMap)) {
            connectedUserProjectFacade.updateProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, processedDefinition, connectedUserRun.environment());
        }
    }

    private ChatWorkflowReference getChatWorkflow(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid) {

        requireText(workflowUuid, "workflowUuid");

        return chatWorkflowDetailsResolver.fetchChatWorkflow(connectedUserRun, workflowUuid)
            .filter(chatWorkflowReference -> Objects.equals(
                chatWorkflowReference.chatId(), chatWorkflowTarget.chatId()))
            .orElseThrow(ChatWorkflowFacadeImpl::newNotFoundException);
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

    private List<String> getMissingConnectionComponents(ConnectedUserRun connectedUserRun, Workflow workflow) {
        ResolvedWorkflowConnections resolvedWorkflowConnections;

        try {
            resolvedWorkflowConnections = connectedUserWorkflowConnectionResolver.resolve(
                workflow.getId(), connectedUserRun.connectedUserId(), Map.of(), List.of(), Map.of());
        } catch (RuntimeException runtimeException) {
            log.error(
                "Unable to resolve the missing connections of workflow id={}", workflow.getId(), runtimeException);

            return List.of();
        }

        List<String> missingComponentNames = resolvedWorkflowConnections.missingComponentNames();

        if (missingComponentNames.isEmpty()) {
            return List.of();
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

        return missingConnectionComponents;
    }

    private ConfirmationTokenService.Subject getSubject(
        ConnectedUserRun connectedUserRun, ChatWorkflowReference chatWorkflowReference) {

        String workflowUuid = chatWorkflowReference.workflowUuid();

        String lastWorkflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

        Workflow lastWorkflow = workflowService.getWorkflow(lastWorkflowId);
        Workflow deployedWorkflow = workflowService.getWorkflow(chatWorkflowReference.workflowId());

        String revision = sha256(lastWorkflow.getDefinition()) + ":" + sha256(deployedWorkflow.getDefinition());

        return new ConfirmationTokenService.Subject(
            workflowUuid, connectedUserRun.connectedUserId(), chatWorkflowReference.chatId(), revision);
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
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid,
        boolean newWorkflow) {

        Map<String, Object> inputs = new LinkedHashMap<>();

        inputs.put(ChatWorkflowPostProcessor.CHAT_ID_INPUT, chatWorkflowTarget.chatId());
        inputs.put(ChatWorkflowPostProcessor.DELIVERY_URL_INPUT, chatWorkflowTarget.deliveryUrl());
        inputs.put(ChatWorkflowPostProcessor.SIGNING_SECRET_INPUT, chatWorkflowTarget.signingSecret());

        long environmentId = getEnvironmentId(connectedUserRun);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            if (newWorkflow) {
                connectedUserProjectService.lockConnectedUser(
                    connectedUserRun.externalUserId(), connectedUserRun.environment());

                checkDailyLimit(connectedUserRun);
            }

            connectedUserProjectFacade.publishProjectWorkflow(
                connectedUserRun.externalUserId(), workflowUuid, PUBLISH_DESCRIPTION, environmentId);

            updateTargetInputs(connectedUserRun, workflowUuid, inputs);
        });
    }

    private void updateTargetInputs(
        ConnectedUserRun connectedUserRun, String workflowUuid, Map<String, Object> targetInputs) {

        Optional<ConnectedUserProject> connectedUserProjectOptional =
            connectedUserProjectService.fetchConnectUserProject(
                connectedUserRun.externalUserId(), connectedUserRun.environment());

        ConnectedUserProject connectedUserProject = connectedUserProjectOptional.orElseThrow(
            ChatWorkflowFacadeImpl::newNotFoundException);

        long projectDeploymentId = projectDeploymentService.getProjectDeploymentId(
            connectedUserProject.getProjectId(), connectedUserRun.environment());

        Optional<String> workflowIdOptional = projectWorkflowService.fetchProjectWorkflowWorkflowId(
            projectDeploymentId, workflowUuid);

        String workflowId = workflowIdOptional.orElseThrow(ChatWorkflowFacadeImpl::newNotFoundException);

        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentId, workflowId);

        Map<String, Object> inputs = new LinkedHashMap<>(projectDeploymentWorkflow.getInputs());

        inputs.putAll(targetInputs);

        projectDeploymentWorkflow.setInputs(inputs);

        projectDeploymentWorkflowService.update(projectDeploymentWorkflow);
    }

    private ChatWorkflowResultDTO summarize(
        ConnectedUserRun connectedUserRun, ChatWorkflowTarget chatWorkflowTarget, String workflowUuid) {

        ChatWorkflowReference chatWorkflowReference = getChatWorkflow(
            connectedUserRun, chatWorkflowTarget, workflowUuid);

        Workflow workflow = workflowService.getWorkflow(chatWorkflowReference.workflowId());

        ChatWorkflowDTO.Status status = getStatus(chatWorkflowReference);

        String summary = WorkflowSummaryRenderer.render(
            workflow, chatWorkflowTarget.postMessageType(), getMissingConnectionComponents(connectedUserRun, workflow),
            List.of(), getConnectionComponentNames(workflow), status);

        String confirmationToken = null;

        if (status == ChatWorkflowDTO.Status.PAUSED) {
            confirmationToken = confirmationTokenService.issue(
                getSubject(connectedUserRun, chatWorkflowReference), Action.ENABLE,
                chatWorkflowTarget.signingSecret());
        }

        return new ChatWorkflowResultDTO(summary, workflowUuid, confirmationToken);
    }

    private void verify(
        String confirmationToken, ConfirmationTokenService.Subject subject, Action action,
        ChatWorkflowTarget chatWorkflowTarget) {

        try {
            confirmationTokenService.verify(confirmationToken, subject, action, chatWorkflowTarget.signingSecret());
        } catch (ConfigurationException configurationException) {
            throw newNotFoundException();
        }
    }

    private void writeDefinition(String workflowId, String definition) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        if (!Objects.equals(workflow.getDefinition(), definition)) {
            workflowService.update(workflowId, definition, workflow.getVersion());
        }
    }
}
