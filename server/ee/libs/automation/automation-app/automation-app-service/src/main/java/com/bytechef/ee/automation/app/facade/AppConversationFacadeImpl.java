/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.agent.AppAgentResolver.ResolvedAgent;
import com.bytechef.ee.automation.app.chat.AppChatAgentReader;
import com.bytechef.ee.automation.app.chat.AppChatAgentReader.BuiltInMemory;
import com.bytechef.ee.automation.app.chat.AppChatAgentReader.ChatMemory;
import com.bytechef.ee.automation.app.chat.AppChatAnswerFinisher;
import com.bytechef.ee.automation.app.chat.AppChatAnswerRegistry;
import com.bytechef.ee.automation.app.chat.AppChatFileStore;
import com.bytechef.ee.automation.app.chat.AppChatJobStopper;
import com.bytechef.ee.automation.app.chat.AppChatListener;
import com.bytechef.ee.automation.app.chat.AppChatRequestAnswerer;
import com.bytechef.ee.automation.app.chat.AppChatRequestDecision;
import com.bytechef.ee.automation.app.chat.AppChatTexts;
import com.bytechef.ee.automation.app.chat.AppConversationMessageReader;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationFileInfo;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationSummary;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppChatDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileLimitsDTO;
import com.bytechef.ee.automation.app.dto.AppConversationDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.dto.AppConversationSummaryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppChatRateLimiter;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppRunMetadata;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppChatUsageService;
import com.bytechef.ee.automation.app.service.AppConversationFileService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class AppConversationFacadeImpl implements AppConversationFacade {

    private static final Logger log = LoggerFactory.getLogger(AppConversationFacadeImpl.class);

    private static final String ANSWER_REQUEST = "answer request";
    private static final String DELETE_CONVERSATION = "delete conversation";
    private static final int MAX_CONVERSATIONS = 50;
    private static final int MAX_MESSAGES = 200;
    private static final int MAX_TITLE_LENGTH = 80;

    private final AppAgentResolver appAgentResolver;
    private final AppChatAgentReader appChatAgentReader;
    private final AppChatAnswerFinisher appChatAnswerFinisher;
    private final AppChatAnswerRegistry appChatAnswerRegistry;
    private final AppChatFileStore appChatFileStore;
    private final AppChatJobStopper appChatJobStopper;
    private final AppChatRateLimiter appChatRateLimiter;
    private final AppChatRequestAnswerer appChatRequestAnswerer;
    private final AppChatUsageService appChatUsageService;
    private final AppConversationFileService appConversationFileService;
    private final AppConversationMessageReader appConversationMessageReader;
    private final AppConversationService appConversationService;
    private final AppInstanceService appInstanceService;
    private final ApplicationProperties applicationProperties;
    private final AppReachResolver appReachResolver;
    private final AppService appService;
    private final Clock clock;
    private final ExternalInvocationRecorder externalInvocationRecorder;
    private final TransactionTemplate transactionTemplate;
    private final WebhookWorkflowExecutor webhookWorkflowExecutor;

    @Autowired
    @SuppressFBWarnings("EI")
    public AppConversationFacadeImpl(
        AppAgentResolver appAgentResolver, AppChatAgentReader appChatAgentReader,
        AppChatAnswerFinisher appChatAnswerFinisher, AppChatAnswerRegistry appChatAnswerRegistry,
        AppChatFileStore appChatFileStore, AppChatJobStopper appChatJobStopper,
        AppChatRateLimiter appChatRateLimiter, AppChatRequestAnswerer appChatRequestAnswerer,
        AppChatUsageService appChatUsageService, AppConversationFileService appConversationFileService,
        AppConversationMessageReader appConversationMessageReader, AppConversationService appConversationService,
        AppInstanceService appInstanceService, ApplicationProperties applicationProperties,
        AppReachResolver appReachResolver, AppService appService, ExternalInvocationRecorder externalInvocationRecorder,
        PlatformTransactionManager platformTransactionManager,
        WebhookWorkflowExecutor webhookWorkflowExecutor) {

        this(
            appAgentResolver, appChatAgentReader, appChatAnswerFinisher, appChatAnswerRegistry, appChatFileStore,
            appChatJobStopper, appChatRateLimiter, appChatRequestAnswerer, appChatUsageService,
            appConversationFileService, appConversationMessageReader, appConversationService, appInstanceService,
            applicationProperties, appReachResolver, appService, Clock.systemUTC(), externalInvocationRecorder,
            platformTransactionManager, webhookWorkflowExecutor);
    }

    @SuppressFBWarnings("EI")
    AppConversationFacadeImpl(
        AppAgentResolver appAgentResolver, AppChatAgentReader appChatAgentReader,
        AppChatAnswerFinisher appChatAnswerFinisher, AppChatAnswerRegistry appChatAnswerRegistry,
        AppChatFileStore appChatFileStore, AppChatJobStopper appChatJobStopper,
        AppChatRateLimiter appChatRateLimiter, AppChatRequestAnswerer appChatRequestAnswerer,
        AppChatUsageService appChatUsageService, AppConversationFileService appConversationFileService,
        AppConversationMessageReader appConversationMessageReader, AppConversationService appConversationService,
        AppInstanceService appInstanceService, ApplicationProperties applicationProperties,
        AppReachResolver appReachResolver, AppService appService, Clock clock,
        ExternalInvocationRecorder externalInvocationRecorder,
        PlatformTransactionManager platformTransactionManager, WebhookWorkflowExecutor webhookWorkflowExecutor) {

        this.appAgentResolver = appAgentResolver;
        this.appChatAgentReader = appChatAgentReader;
        this.appChatAnswerFinisher = appChatAnswerFinisher;
        this.appChatAnswerRegistry = appChatAnswerRegistry;
        this.appChatFileStore = appChatFileStore;
        this.appChatJobStopper = appChatJobStopper;
        this.appChatRateLimiter = appChatRateLimiter;
        this.appChatRequestAnswerer = appChatRequestAnswerer;
        this.appChatUsageService = appChatUsageService;
        this.appConversationFileService = appConversationFileService;
        this.appConversationMessageReader = appConversationMessageReader;
        this.appConversationService = appConversationService;
        this.appInstanceService = appInstanceService;
        this.applicationProperties = applicationProperties;
        this.appReachResolver = appReachResolver;
        this.appService = appService;
        this.clock = clock;
        this.externalInvocationRecorder = externalInvocationRecorder;
        this.transactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.webhookWorkflowExecutor = webhookWorkflowExecutor;
    }

    @Override
    public AppConversationMessageDTO answerRequest(
        String conversationId, String requestId, AppChatRequestDecision appChatRequestDecision) {

        Caller caller = getCaller();

        AppConversation appConversation = getConversation(caller, conversationId);

        AppConversationMessage answer = Optional.ofNullable(appConversation.getRunningMessageId())
            .flatMap(appConversationService::fetchAnswer)
            .orElseThrow(() -> new ConfigurationException(
                "This request is no longer open", AppErrorType.APP_CHAT_REQUEST_CLOSED));

        appChatRateLimiter.countMessage(caller.tenantId(), caller.userId(), caller.appInstanceId());

        appChatRequestAnswerer.answer(answer, requestId, appChatRequestDecision, caller.login());

        record(newEventBuilder(caller, appConversation.getAgentKey(), ANSWER_REQUEST));

        return appConversationMessageReader.getMessage(
            appConversationService.fetchAnswer(answer.getId())
                .orElse(answer));
    }

    @Override
    public void deleteConversation(String conversationId) {
        Caller caller = getCaller();

        AppConversation appConversation = getConversation(caller, conversationId);

        long id = appConversation.getId();

        if (!appConversationService.disown(id, caller.userId())) {
            throw newConversationNotFoundException();
        }

        List<AppConversationMessage> messages = appConversationService.getMessages(id, 1);

        messages.stream()
            .filter(message -> message.getState() == AppConversationMessageState.RUNNING)
            .forEach(message -> stop(message.getId()));

        record(newEventBuilder(caller, appConversation.getAgentKey(), DELETE_CONVERSATION));
    }

    @Override
    public AppChatDTO getChat(String agentKey) {
        Caller caller = getCaller();
        ReachedAgent reachedAgent = getReachedAgent(caller.appInstance(), agentKey);

        ResolvedAgent resolvedAgent = reachedAgent.resolvedAgent();

        ChatMemory chatMemory = appChatAgentReader.readMemory(resolvedAgent.workflowId());
        AppConversationDTO conversation = appConversationService
            .fetchLatestConversation(
                caller.appInstanceId(), caller.userId(), agentKey, reachedAgent.workflowUuid())
            .map(this::toConversationDTO)
            .orElse(null);

        ApplicationProperties.App.Chat chat = getChatProperties();

        return new AppChatDTO(
            resolvedAgent.label(), chatMemory.remembers(), conversation, chat.getMaxMessageLength(),
            new AppChatFileLimitsDTO(
                chat.getMaxFilesPerMessage(), chat.getMaxPictureSizeBytes(), chat.getMaxTextSizeBytes()));
    }

    @Override
    public AppConversationDTO getConversation(String conversationId) {
        return toConversationDTO(getConversation(getCaller(), conversationId));
    }

    @Override
    public List<AppConversationSummaryDTO> getConversations(String agentKey) {
        Caller caller = getCaller();

        List<AppConversationSummary> appConversationSummaries = appConversationService.getConversations(
            caller.appInstanceId(), caller.userId(), agentKey, MAX_CONVERSATIONS);

        return appConversationSummaries.stream()
            .map(AppConversationFacadeImpl::toSummaryDTO)
            .toList();
    }

    @Override
    public Runnable listen(String conversationId, AppChatListener appChatListener) {
        Caller caller = getCaller();

        AppConversation appConversation = getConversation(caller, conversationId);

        AppConversationMessage answer = fetchLastAnswer(appConversation)
            .orElseThrow(AppConversationFacadeImpl::newConversationNotFoundException);

        return appChatAnswerRegistry.listen(answer, caller.userId(), appChatListener);
    }

    @Override
    public void requireConversation(String agentKey, String conversationId) {
        AppConversation appConversation = getConversation(getCaller(), conversationId);

        if (!Objects.equals(appConversation.getAgentKey(), agentKey)) {
            throw newConversationNotFoundException();
        }
    }

    @Override
    public AppConversationMessageDTO sendMessage(
        String agentKey, String conversationId, String clientMessageId, String text, List<String> fileIds) {

        Caller caller = getCaller();

        checkMessage(conversationId, clientMessageId, text);
        checkFileIds(fileIds);

        Optional<AppConversationMessage> storedAnswerOptional = fetchStoredAnswer(
            caller, agentKey, conversationId, clientMessageId);

        if (storedAnswerOptional.isPresent()) {
            return appConversationMessageReader.getMessage(storedAnswerOptional.get());
        }

        ReachedAgent reachedAgent = getReachedAgent(caller.appInstance(), agentKey);

        ResolvedAgent resolvedAgent = reachedAgent.resolvedAgent();

        ChatMemory chatMemory = appChatAgentReader.readMemory(resolvedAgent.workflowId());

        appChatRateLimiter.countMessage(caller.tenantId(), caller.userId(), caller.appInstanceId());

        Supplier<StoredMessage> storeMessage = () -> storeMessage(
            caller,
            newConversation(
                caller, agentKey, conversationId, reachedAgent.workflowUuid(), chatMemory.builtInMemory()),
            clientMessageId, text, fileIds);

        StoredMessage storedMessage;

        try {
            storedMessage = storeMessage.get();
        } catch (DuplicateKeyException duplicateKeyException) {
            log.debug("Message {} met another one and is stored once more", clientMessageId, duplicateKeyException);

            storedMessage = storeMessageAgain(storeMessage);
        }

        AppConversationMessage answer = storedMessage.answer();

        if (!storedMessage.isNew()) {
            return appConversationMessageReader.getMessage(answer);
        }

        startRun(caller, agentKey, resolvedAgent, storedMessage.memoryId(), answer, text, !fileIds.isEmpty());

        return appConversationMessageReader.getMessage(
            appConversationService.fetchAnswer(answer.getId())
                .orElse(answer));
    }

    @Override
    public void stopAnswer(String conversationId) {
        AppConversation appConversation = getConversation(getCaller(), conversationId);

        Long answerId = appConversation.getRunningMessageId();

        if (answerId == null) {
            return;
        }

        stop(answerId);
    }

    private void checkFileIds(List<String> fileIds) {
        ApplicationProperties.App.Chat chat = getChatProperties();

        if (fileIds.size() > chat.getMaxFilesPerMessage()) {
            throw newInvalidMessageException(
                "A message can have at most %s files".formatted(chat.getMaxFilesPerMessage()));
        }

        Set<String> uniqueFileIds = new HashSet<>(fileIds);

        if (uniqueFileIds.size() < fileIds.size()) {
            throw newInvalidMessageException("A file is named twice");
        }

        if (!fileIds.stream()
            .allMatch(AppConversationFacadeImpl::isUuid)) {

            throw newInvalidMessageException("The ids of the files must be UUIDs");
        }
    }

    private void checkMessage(String conversationId, String clientMessageId, String text) {
        if (!isUuid(conversationId) || !isUuid(clientMessageId)) {
            throw newInvalidMessageException("The ids of the conversation and of the message must be UUIDs");
        }

        if (text.isBlank()) {
            throw newInvalidMessageException("The message is empty");
        }

        ApplicationProperties.App.Chat chat = getChatProperties();

        if (text.length() > chat.getMaxMessageLength()) {
            throw newInvalidMessageException(
                "The message is longer than %s characters".formatted(chat.getMaxMessageLength()));
        }
    }

    private void endFailedStart(long answerId) {
        AppConversationMessage answer = appConversationService.fetchAnswer(answerId)
            .orElse(null);

        if (answer == null) {
            return;
        }

        appChatAnswerFinisher.finishWithoutJob(answer);

        Long jobId = answer.getJobId();

        if (jobId != null) {
            appChatJobStopper.stop(jobId);
        }
    }

    private Optional<AppConversationMessage> fetchLastAnswer(AppConversation appConversation) {
        Long answerId = appConversation.getRunningMessageId();

        if (answerId != null) {
            return appConversationService.fetchAnswer(answerId);
        }

        List<AppConversationMessage> messages = appConversationService.getMessages(appConversation.getId(), 1);

        return messages.stream()
            .filter(message -> message.getRole() == AppConversationMessageRole.ASSISTANT)
            .findFirst();
    }

    private Optional<AppConversationMessage> fetchStoredAnswer(
        Caller caller, String agentKey, String conversationId, String clientMessageId) {

        return appConversationService.fetchConversation(conversationId, caller.appInstanceId(), caller.userId())
            .filter(appConversation -> Objects.equals(appConversation.getAgentKey(), agentKey))
            .flatMap(appConversation -> appConversationService.fetchMessage(
                appConversation.getId(), clientMessageId));
    }

    private Caller getCaller() {
        AppPrincipal appPrincipal = AppPrincipal.getCurrent();

        AppUser appUser = appPrincipal.user();

        if (appUser == null) {
            throw new ConfigurationException("A signed-in person is needed", AppErrorType.APP_USER_REQUIRED);
        }

        AppInstance appInstance = AppInstanceAccessChecks.getEnabledAppInstance(
            appPrincipal, appInstanceService, appService);

        return new Caller(appPrincipal, appInstance, appUser.id());
    }

    private ApplicationProperties.App.Chat getChatProperties() {
        ApplicationProperties.App app = applicationProperties.getApp();

        return app.getChat();
    }

    private AppConversation getConversation(Caller caller, String conversationId) {
        return appConversationService.fetchConversation(conversationId, caller.appInstanceId(), caller.userId())
            .orElseThrow(AppConversationFacadeImpl::newConversationNotFoundException);
    }

    private ReachedAgent getReachedAgent(AppInstance appInstance, String agentKey) {
        AppReach appReach = appReachResolver.getReach(appInstance);

        List<AgentReach> agentReaches = appReach.getAgents(agentKey);

        if (agentReaches.isEmpty()) {
            throw new ConfigurationException(
                "No agent is bound to the app under '%s'".formatted(AppInvocationTexts.toName(agentKey)),
                AppErrorType.APP_AGENT_NOT_FOUND);
        }

        @Nullable
        ConfigurationException firstException = null;

        for (AgentReach agentReach : agentReaches) {
            try {
                ResolvedAgent resolvedAgent = appAgentResolver.getAgent(
                    appInstance.getWorkspaceId(), appInstance.getEnvironment(), agentReach);

                return new ReachedAgent(agentReach, resolvedAgent);
            } catch (ConfigurationException configurationException) {
                if (firstException == null) {
                    firstException = configurationException;
                }
            }
        }

        throw Objects.requireNonNull(firstException);
    }

    private static boolean isUuid(String text) {
        try {
            UUID uuid = UUID.fromString(text);

            return text.equals(uuid.toString());
        } catch (IllegalArgumentException illegalArgumentException) {
            return false;
        }
    }

    private AppConversation newConversation(
        Caller caller, String agentKey, String conversationId, String agentWorkflowUuid,
        @Nullable BuiltInMemory builtInMemory) {

        AppInstance appInstance = caller.appInstance();
        String memoryId = String.valueOf(UUID.randomUUID());

        AppConversation appConversation = new AppConversation();

        appConversation.setAgentKey(agentKey);
        appConversation.setAgentWorkflowUuid(agentWorkflowUuid);
        appConversation.setAppInstanceId(caller.appInstanceId());
        appConversation.setLastMessageDate(Instant.now(clock));
        appConversation.setMemoryId(memoryId);
        appConversation.setPublicId(conversationId);
        appConversation.setUserId(caller.userId());

        if (builtInMemory != null) {
            appConversation.setMemoryKey(builtInMemory.getKey(appInstance.getEnvironmentId(), memoryId));
            appConversation.setMemoryVersion(builtInMemory.version());
        }

        return appConversation;
    }

    private static ConfigurationException newConversationNotFoundException() {
        return new ConfigurationException("Conversation not found", AppErrorType.APP_CONVERSATION_NOT_FOUND);
    }

    private static ConfigurationException newInvalidMessageException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_CHAT_MESSAGE_INVALID);
    }

    private static ExternalInvocationEvent.Builder newEventBuilder(
        Caller caller, String agentKey, String operationName) {

        AppInstance appInstance = caller.appInstance();

        return ExternalInvocationEvent
            .builder(
                PlatformType.AUTOMATION, ExternalInvocationSource.APP_AGENT, ExternalInvocationKind.WORKFLOW,
                AppInvocationTexts.toName(agentKey))
            .appId(appInstance.getAppId())
            .appInstanceId(appInstance.getId())
            .environment(appInstance.getEnvironmentId())
            .operationName(operationName)
            .status(ExternalInvocationStatus.SUCCESS)
            .userId(caller.userId())
            .workspaceId(appInstance.getWorkspaceId());
    }

    private void record(ExternalInvocationEvent.Builder builder) {
        ExternalInvocationEvent externalInvocationEvent = builder.build();

        try {
            externalInvocationRecorder.record(externalInvocationEvent);
        } catch (RuntimeException runtimeException) {
            log.warn(
                "Could not record '{}' of app instance {}", externalInvocationEvent.operationName(),
                externalInvocationEvent.appInstanceId(), runtimeException);
        }
    }

    private void recordRun(
        Caller caller, String agentKey, @Nullable Long jobId, @Nullable RuntimeException runtimeException,
        long startNanoTime) {

        Duration duration = Duration.ofNanos(System.nanoTime() - startNanoTime);

        ExternalInvocationEvent.Builder builder = newEventBuilder(
            caller, agentKey, AppInvocationTexts.toName(agentKey));

        builder.durationMs(duration.toMillis());

        if (jobId != null) {
            builder.jobId(jobId);
        }

        if (runtimeException != null) {
            Class<?> exceptionClass = runtimeException.getClass();

            builder.errorType(exceptionClass.getName())
                .status(ExternalInvocationStatus.ERROR);
        }

        record(builder);
    }

    private void sendFiles(Caller caller, AppConversationMessage answer, List<String> fileIds) {
        if (fileIds.isEmpty()) {
            return;
        }

        long questionId = appConversationService.getQuestionId(answer);

        int sentFileCount = appConversationFileService.send(
            fileIds, questionId, caller.appInstanceId(), caller.userId());

        if (sentFileCount != fileIds.size()) {
            throw new ConfigurationException(
                "A file of the message was not found. Remove it and add it again.", AppErrorType.APP_FILE_NOT_FOUND);
        }

        ApplicationProperties.App.Chat chat = getChatProperties();

        long textSize = 0;

        for (AppConversationFileInfo fileInfo : appConversationFileService.getFileInfos(List.of(questionId))) {
            AppConversationFileType fileType = fileInfo.getFileType();

            if (!fileType.isPicture()) {
                textSize += fileInfo.size();
            }
        }

        if (textSize > chat.getMaxTextSizeBytes()) {
            throw new ConfigurationException(
                "The text files of one message can have %s KB together".formatted(chat.getMaxTextSizeBytes() / 1024),
                AppErrorType.APP_FILE_TOO_LARGE);
        }
    }

    private void startRun(
        Caller caller, String agentKey, ResolvedAgent resolvedAgent, String memoryId, AppConversationMessage answer,
        String text, boolean hasFiles) {

        long answerId = answer.getId();

        Map<String, Object> inputs = new HashMap<>(resolvedAgent.deploymentInputs());

        inputs.put(JobInputConstants.TRIGGER_NAME_INPUT, resolvedAgent.triggerName());

        long startNanoTime = System.nanoTime();
        Long jobId = null;
        RuntimeException failure = null;

        try {
            List<FileEntry> attachments = hasFiles
                ? appChatFileStore.copyForRun(appConversationService.getQuestionId(answer)) : List.of();

            inputs.put(
                resolvedAgent.triggerName(),
                Map.of("attachments", attachments, "conversationId", memoryId, "message", text));

            putCaller(inputs, caller);

            jobId = webhookWorkflowExecutor.executeStreamed(
                resolvedAgent.workflowId(), resolvedAgent.projectDeploymentId(), PlatformType.AUTOMATION, inputs,
                AppRunMetadata.of(caller.appPrincipal()), appChatAnswerRegistry.open(answerId),
                createdJobId -> appConversationService.linkJob(answerId, createdJobId));
        } catch (RuntimeException runtimeException) {
            failure = runtimeException;

            log.warn("Could not start the run of answer {}", answerId, runtimeException);

            endFailedStart(answerId);
        }

        recordRun(caller, agentKey, jobId, failure, startNanoTime);
    }

    private static void putCaller(Map<String, Object> inputs, Caller caller) {
        inputs.remove(JobInputConstants.CALLER_INPUT);

        AppPrincipal appPrincipal = caller.appPrincipal();

        AppUser appUser = appPrincipal.user();

        if (appUser == null) {
            return;
        }

        String login = appUser.login();

        if (login.contains("fromAi(") || login.contains("${") || login.startsWith("=")) {
            log.warn("The login of user {} is not given to the tools of an agent", appUser.id());

            return;
        }

        inputs.put(JobInputConstants.CALLER_INPUT, Map.of("id", appUser.id(), "login", login));
    }

    private void stop(long answerId) {
        appConversationService.updateEndReason(answerId, AppConversationEndReason.PERSON);

        appConversationService.fetchAnswer(answerId)
            .filter(answer -> answer.getState() == AppConversationMessageState.RUNNING)
            .map(AppConversationMessage::getJobId)
            .ifPresent(appChatJobStopper::stop);
    }

    private StoredMessage storeMessage(
        Caller caller, AppConversation newConversation, String clientMessageId, String text,
        List<String> fileIds) {

        return Objects.requireNonNull(
            transactionTemplate.execute(
                transactionStatus -> storeMessage(
                    caller, newConversation, clientMessageId, text, fileIds, transactionStatus)));
    }

    private StoredMessage storeMessage(
        Caller caller, AppConversation newConversation, String clientMessageId, String text,
        List<String> fileIds, TransactionStatus transactionStatus) {

        ApplicationProperties.App.Chat chat = getChatProperties();
        LocalDate today = LocalDate.ofInstant(Instant.now(clock), ZoneOffset.UTC);

        int messageCount = appChatUsageService.increment(caller.userId(), caller.appInstanceId(), today);

        AppConversation appConversation = appConversationService.getOrCreateConversation(newConversation);

        Optional<AppConversationMessage> storedAnswerOptional = appConversationService.fetchMessage(
            appConversation.getId(), clientMessageId);

        if (storedAnswerOptional.isPresent()) {
            transactionStatus.setRollbackOnly();

            return new StoredMessage(storedAnswerOptional.get(), appConversation.getMemoryId(), false);
        }

        if (messageCount > chat.getMessagesPerDay()) {
            throw new ConfigurationException(
                "The daily number of messages is reached", AppErrorType.APP_CHAT_DAILY_LIMIT_REACHED);
        }

        if (appChatUsageService.getTotal(caller.appInstanceId(), today) > chat.getMessagesPerDayOfApp()) {
            throw new ConfigurationException(
                "The daily number of messages of the app is reached", AppErrorType.APP_CHAT_DAILY_LIMIT_REACHED);
        }

        if (appConversationService.countRunningAnswers(caller.userId()) >= chat.getMaxRunningAnswers()) {
            throw new ConfigurationException(
                "Wait until a running answer is finished", AppErrorType.APP_CHAT_ANSWER_RUNNING);
        }

        AppConversationMessage answer = appConversationService.startAnswer(
            appConversation.getId(), clientMessageId, text);

        sendFiles(caller, answer, fileIds);

        return new StoredMessage(answer, appConversation.getMemoryId(), true);
    }

    private static StoredMessage storeMessageAgain(Supplier<StoredMessage> storeMessage) {
        try {
            return storeMessage.get();
        } catch (DuplicateKeyException duplicateKeyException) {
            throw new ConfigurationException(
                "Conversation not found", duplicateKeyException, AppErrorType.APP_CONVERSATION_NOT_FOUND);
        }
    }

    private AppConversationDTO toConversationDTO(AppConversation appConversation) {
        List<AppConversationMessage> messages = appConversationService.getMessages(
            appConversation.getId(), MAX_MESSAGES);

        List<Long> questionIds = messages.stream()
            .filter(message -> message.getRole() == AppConversationMessageRole.USER)
            .map(AppConversationMessage::getId)
            .toList();

        Map<Long, List<AppChatFileDTO>> files = new HashMap<>();

        for (AppConversationFileInfo fileInfo : appConversationFileService.getFileInfos(questionIds)) {
            List<AppChatFileDTO> messageFiles = files.computeIfAbsent(
                fileInfo.messageId(), messageId -> new ArrayList<>());

            messageFiles.add(new AppChatFileDTO(fileInfo));
        }

        return new AppConversationDTO(
            appConversation.getPublicId(), appConversationMessageReader.getMessages(messages, files));
    }

    private static AppConversationSummaryDTO toSummaryDTO(AppConversationSummary appConversationSummary) {
        String firstText = Objects.requireNonNullElse(appConversationSummary.firstText(), "");

        String title = StringUtils.normalizeSpace(firstText);

        return new AppConversationSummaryDTO(
            appConversationSummary.publicId(),
            title.substring(0, AppChatTexts.getCutLength(title, MAX_TITLE_LENGTH)),
            appConversationSummary.lastMessageDate(), appConversationSummary.runningMessageId() != null);
    }

    private record Caller(AppPrincipal appPrincipal, AppInstance appInstance, long userId) {

        long appInstanceId() {
            return appInstance.getId();
        }

        String login() {
            AppUser appUser = Objects.requireNonNull(appPrincipal.user());

            return appUser.login();
        }

        String tenantId() {
            return appPrincipal.tenantId();
        }
    }

    private record ReachedAgent(AgentReach agentReach, ResolvedAgent resolvedAgent) {

        String workflowUuid() {
            AgentNeed agentNeed = agentReach.need();

            return agentNeed.workflowUuid();
        }
    }

    private record StoredMessage(AppConversationMessage answer, String memoryId, boolean isNew) {
    }
}
