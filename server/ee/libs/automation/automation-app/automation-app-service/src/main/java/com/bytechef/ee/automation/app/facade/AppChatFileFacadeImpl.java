/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.chat.AppChatFileStore;
import com.bytechef.ee.automation.app.chat.AppChatFileTypes;
import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppChatFileContentDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppConversationFileService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class AppChatFileFacadeImpl implements AppChatFileFacade {

    private static final Logger log = LoggerFactory.getLogger(AppChatFileFacadeImpl.class);

    private static final int MAX_UNSENT_FILES = 10;

    private final AppChatFileStore appChatFileStore;
    private final AppConversationFileService appConversationFileService;
    private final AppFileBodyReader appFileBodyReader;
    private final AppFileStorage appFileStorage;
    private final AppFileUploadLimiter appFileUploadLimiter;
    private final AppInstanceService appInstanceService;
    private final ApplicationProperties applicationProperties;
    private final AppReachResolver appReachResolver;
    private final AppService appService;

    @SuppressFBWarnings("EI")
    AppChatFileFacadeImpl(
        AppChatFileStore appChatFileStore, AppConversationFileService appConversationFileService,
        AppFileBodyReader appFileBodyReader, AppFileStorage appFileStorage, AppFileUploadLimiter appFileUploadLimiter,
        AppInstanceService appInstanceService, ApplicationProperties applicationProperties,
        AppReachResolver appReachResolver, AppService appService) {

        this.appChatFileStore = appChatFileStore;
        this.appConversationFileService = appConversationFileService;
        this.appFileBodyReader = appFileBodyReader;
        this.appFileStorage = appFileStorage;
        this.appFileUploadLimiter = appFileUploadLimiter;
        this.appInstanceService = appInstanceService;
        this.applicationProperties = applicationProperties;
        this.appReachResolver = appReachResolver;
        this.appService = appService;
    }

    @Override
    public void deleteFile(String fileId) {
        if (!appChatFileStore.deleteUnsentFile(getFile(getCaller(), fileId))) {
            throw newNotFoundException();
        }
    }

    @Override
    public AppChatFileContentDTO getFile(String fileId) {
        AppConversationFile file = getFile(getCaller(), fileId);

        try {
            return new AppChatFileContentDTO(
                file.getName(), file.getType(), appFileStorage.readChatFile(file.getFile()));
        } catch (RuntimeException runtimeException) {
            log.error("Could not read file {} of an app chat", file.getId(), runtimeException);

            throw new ConfigurationException("The file could not be read", AppErrorType.APP_FILE_NOT_READ);
        }
    }

    @Override
    public void requireAgent(String agentKey) {
        Caller caller = getCaller();

        checkAgent(caller.appInstance(), agentKey);
    }

    @Override
    public AppChatFileDTO uploadFile(
        String agentKey, String name, OptionalLong announcedLength, InputStream inputStream) {

        Caller caller = getCaller();

        checkAgent(caller.appInstance(), agentKey);

        appFileUploadLimiter.count(caller.appPrincipal());

        return appFileUploadLimiter.runWithPlace(
            caller.appPrincipal(), () -> storeFile(caller, name, announcedLength.orElse(-1), inputStream));
    }

    private void checkAgent(AppInstance appInstance, String agentKey) {
        AppReach appReach = appReachResolver.getReach(appInstance);

        List<AgentReach> agentReaches = appReach.getAgents(agentKey);

        if (agentReaches.isEmpty()) {
            throw new ConfigurationException(
                "No agent is bound to the app under '%s'".formatted(AppInvocationTexts.toName(agentKey)),
                AppErrorType.APP_AGENT_NOT_FOUND);
        }
    }

    private void checkSpace(Caller caller, long size) {
        AppInstance appInstance = caller.appInstance();
        ApplicationProperties.App.Chat chat = getChatProperties();

        long maxTotalSize = chat.getMaxTotalFileSizeBytes();

        if (maxTotalSize <= 0) {
            return;
        }

        long totalSize = appConversationFileService.getTotalSize(
            appInstance.getWorkspaceId(), (int) appInstance.getEnvironmentId());

        if (totalSize + size > maxTotalSize) {
            throw new ConfigurationException(
                "There is no space left for files of chats", AppErrorType.APP_FILE_SPACE_EXCEEDED);
        }
    }

    private void deleteOldestUnsentFiles(Caller caller) {
        AppInstance appInstance = caller.appInstance();

        List<AppConversationFile> unsentFiles = appConversationFileService.getUnsentFilesOfPerson(
            appInstance.getId(), caller.userId());

        int surplusCount = Math.max(0, unsentFiles.size() - MAX_UNSENT_FILES + 1);

        try {
            for (AppConversationFile file : unsentFiles.subList(0, surplusCount)) {
                appChatFileStore.deleteUnsentFile(file);
            }
        } catch (RuntimeException runtimeException) {
            log.error("Could not delete the oldest unsent files of a person", runtimeException);

            throw newNotStoredException();
        }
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

    private AppConversationFile getFile(Caller caller, String fileId) {
        AppInstance appInstance = caller.appInstance();

        return appConversationFileService.fetchFile(fileId, appInstance.getId(), caller.userId())
            .orElseThrow(AppChatFileFacadeImpl::newNotFoundException);
    }

    private static ConfigurationException newNotFoundException() {
        return new ConfigurationException("File not found", AppErrorType.APP_FILE_NOT_FOUND);
    }

    private static ConfigurationException newNotStoredException() {
        return new ConfigurationException(
            "The file could not be stored. Please try again.", AppErrorType.APP_FILE_NOT_STORED);
    }

    private AppChatFileDTO storeFile(Caller caller, String name, long announcedLength, InputStream inputStream) {
        AppInstance appInstance = caller.appInstance();
        ApplicationProperties.App.Chat chat = getChatProperties();

        byte[] content = appFileBodyReader.read(
            inputStream, announcedLength, Math.max(chat.getMaxPictureSizeBytes(), chat.getMaxTextSizeBytes()));

        AppConversationFileType type = AppChatFileTypes.getType(name, content);

        long maxSize = type.isPicture() ? chat.getMaxPictureSizeBytes() : chat.getMaxTextSizeBytes();

        if (content.length > maxSize) {
            throw AppFileBodyReader.newTooLargeException(maxSize);
        }

        deleteOldestUnsentFiles(caller);
        checkSpace(caller, content.length);

        AppConversationFile file = new AppConversationFile();

        file.setAppInstanceId(appInstance.getId());
        file.setEnvironment((int) appInstance.getEnvironmentId());
        file.setName(AppChatFileTypes.toSafeName(name, type));
        file.setPublicId(String.valueOf(UUID.randomUUID()));
        file.setSize(content.length);
        file.setType(type);
        file.setUserId(caller.userId());
        file.setWorkspaceId(appInstance.getWorkspaceId());

        FileEntry storedFile;

        try {
            storedFile = appFileStorage.storeChatFile("file." + type.getExtension(), content);
        } catch (RuntimeException runtimeException) {
            log.error("Could not store a file of an app chat", runtimeException);

            throw newNotStoredException();
        }

        file.setFile(storedFile);

        try {
            return new AppChatFileDTO(appConversationFileService.create(file));
        } catch (RuntimeException runtimeException) {
            log.error("Could not store the row of a file of an app chat", runtimeException);

            appFileStorage.deleteChatFile(storedFile);

            throw newNotStoredException();
        }
    }

    private record Caller(AppPrincipal appPrincipal, AppInstance appInstance, long userId) {
    }
}
