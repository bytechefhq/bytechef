/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.chat.AppChatFileStore;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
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
import com.bytechef.platform.configuration.domain.Environment;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatFileFacadeTest {

    private static final String AGENT_KEY = "support";
    private static final long APP_ID = 1;
    private static final long APP_INSTANCE_ID = 2;
    private static final String FILE_ID = "f1";
    private static final byte[] PNG = {
        (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 1, 2, 3
    };
    private static final FileEntry STORED_FILE = new FileEntry("file.png", "file:///app_chat_files/1");
    private static final long USER_ID = 3;
    private static final long WORKSPACE_ID = 4;

    private final AppChatFileStore appChatFileStore = mock(AppChatFileStore.class);
    private final AppConversationFileService appConversationFileService = mock(AppConversationFileService.class);
    private final AppFileStorage appFileStorage = mock(AppFileStorage.class);
    private final AppInstance appInstance = mock(AppInstance.class);
    private final AppReach appReach = mock(AppReach.class);

    private AppChatFileFacadeImpl appChatFileFacade;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        chat.setMaxPictureSizeBytes(20);
        chat.setMaxTextSizeBytes(10);
        chat.setMaxTotalFileSizeBytes(1000);

        AppInstanceService appInstanceService = mock(AppInstanceService.class);
        AppReachResolver appReachResolver = mock(AppReachResolver.class);
        AppService appService = mock(AppService.class);

        appChatFileFacade = new AppChatFileFacadeImpl(
            appChatFileStore, appConversationFileService, new AppFileBodyReader(), appFileStorage,
            new AppFileUploadLimiter(), appInstanceService, applicationProperties, appReachResolver, appService);

        when(appInstance.getAppId()).thenReturn(APP_ID);
        when(appInstance.getEnvironment()).thenReturn(Environment.PRODUCTION);
        when(appInstance.getEnvironmentId()).thenReturn(Environment.PRODUCTION.ordinal());
        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.BYTECHEF);
        when(appInstance.getId()).thenReturn(APP_INSTANCE_ID);
        when(appInstance.getWorkspaceId()).thenReturn(WORKSPACE_ID);
        when(appInstance.isEnabled()).thenReturn(true);
        when(appInstance.isInVersion()).thenReturn(true);
        when(appInstance.isProjectDeploymentEnabled()).thenReturn(true);
        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(appInstance);

        App storedApp = new App();

        storedApp.setStatus(AppStatus.ACTIVE);

        when(appService.getApp(APP_ID)).thenReturn(storedApp);
        when(appReachResolver.getReach(appInstance)).thenReturn(appReach);
        when(appReach.getAgents(AGENT_KEY)).thenReturn(List.of(mock(AgentReach.class)));
        when(appConversationFileService.create(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(appFileStorage.storeChatFile(anyString(), any())).thenReturn(STORED_FILE);

        authenticate(new AppUser(USER_ID, "ada"));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testFileIsStoredForThePersonAndTheApp() {
        AppChatFileDTO file = upload("../dot.gif", PNG);

        assertThat(file.name()).doesNotContain("/")
            .endsWith(".png");
        assertThat(file.size()).isEqualTo(PNG.length);
        assertThat(file.type()).isEqualTo(AppConversationFileType.PNG);

        ArgumentCaptor<AppConversationFile> fileCaptor = ArgumentCaptor.forClass(AppConversationFile.class);

        verify(appConversationFileService).create(fileCaptor.capture());

        AppConversationFile storedFile = fileCaptor.getValue();

        assertThat(storedFile.getAppInstanceId()).isEqualTo(APP_INSTANCE_ID);
        assertThat(storedFile.getFile()).isEqualTo(STORED_FILE);
        assertThat(storedFile.getMessageId()).isNull();
        assertThat(storedFile.getUserId()).isEqualTo(USER_ID);
        assertThat(storedFile.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
    }

    @Test
    void testTextHasItsOwnLimit() {
        assertThat(upload("a.txt", new byte[] {
            'a', 'b'
        }).type()).isEqualTo(AppConversationFileType.TEXT);

        assertError(() -> upload("a.txt", "0123456789a".getBytes(StandardCharsets.UTF_8)),
            AppErrorType.APP_FILE_TOO_LARGE);
        assertError(() -> upload("a.png", Arrays.copyOf(PNG, 21)), AppErrorType.APP_FILE_TOO_LARGE);
    }

    @Test
    void testOldestUnsentFilesMakePlace() {
        AppConversationFile oldestFile = new AppConversationFile();

        oldestFile.setId(1L);

        List<AppConversationFile> unsentFiles = new ArrayList<>(List.of(oldestFile));

        for (long id = 2; id <= 10; id++) {
            AppConversationFile unsentFile = new AppConversationFile();

            unsentFile.setId(id);

            unsentFiles.add(unsentFile);
        }

        when(appConversationFileService.getUnsentFilesOfPerson(APP_INSTANCE_ID, USER_ID)).thenReturn(unsentFiles);

        upload("dot.png", PNG);

        verify(appChatFileStore).deleteUnsentFile(oldestFile);
        verifyNoMoreInteractions(appChatFileStore);
    }

    @Test
    void testFullSpaceIsRefused() {
        when(appConversationFileService.getTotalSize(WORKSPACE_ID, Environment.PRODUCTION.ordinal())).thenReturn(990L);

        assertError(() -> upload("dot.png", PNG), AppErrorType.APP_FILE_SPACE_EXCEEDED);

        verifyNoInteractions(appFileStorage);
    }

    @Test
    void testStoredFileIsDeletedWhenItsRowFails() {
        when(appConversationFileService.create(any())).thenThrow(new IllegalStateException("no database"));

        assertError(() -> upload("dot.png", PNG), AppErrorType.APP_FILE_NOT_STORED);

        verify(appFileStorage).deleteChatFile(STORED_FILE);
    }

    @Test
    void testAgentOutsideTheAppIsRefused() {
        when(appReach.getAgents(AGENT_KEY)).thenReturn(List.of());

        assertError(() -> upload("dot.png", PNG), AppErrorType.APP_AGENT_NOT_FOUND);
        assertError(() -> appChatFileFacade.requireAgent(AGENT_KEY), AppErrorType.APP_AGENT_NOT_FOUND);

        verifyNoInteractions(appFileStorage);
    }

    @Test
    void testAgentOfTheAppIsAccepted() {
        appChatFileFacade.requireAgent(AGENT_KEY);

        verify(appReach).getAgents(AGENT_KEY);
    }

    @Test
    void testFileOfAnotherPersonIsNotFound() {
        when(appConversationFileService.fetchFile(FILE_ID, APP_INSTANCE_ID, USER_ID)).thenReturn(Optional.empty());

        assertError(() -> appChatFileFacade.getFile(FILE_ID), AppErrorType.APP_FILE_NOT_FOUND);
        assertError(() -> appChatFileFacade.deleteFile(FILE_ID), AppErrorType.APP_FILE_NOT_FOUND);

        verifyNoInteractions(appChatFileStore, appFileStorage);
    }

    @Test
    void testSentFileIsNotDeleted() {
        AppConversationFile file = new AppConversationFile();

        when(appConversationFileService.fetchFile(FILE_ID, APP_INSTANCE_ID, USER_ID)).thenReturn(Optional.of(file));
        when(appChatFileStore.deleteUnsentFile(file)).thenReturn(false);

        assertError(() -> appChatFileFacade.deleteFile(FILE_ID), AppErrorType.APP_FILE_NOT_FOUND);
    }

    @Test
    void testAppWithoutAPersonIsRefused() {
        authenticate(null);

        assertError(() -> upload("dot.png", PNG), AppErrorType.APP_USER_REQUIRED);
        assertError(() -> appChatFileFacade.getFile(FILE_ID), AppErrorType.APP_USER_REQUIRED);
        assertError(() -> appChatFileFacade.deleteFile(FILE_ID), AppErrorType.APP_USER_REQUIRED);
        assertError(() -> appChatFileFacade.requireAgent(AGENT_KEY), AppErrorType.APP_USER_REQUIRED);
    }

    private static void assertError(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey()).isEqualTo(appErrorType.getErrorKey()));
    }

    private static void authenticate(@Nullable AppUser appUser) {
        AppPrincipal appPrincipal = new AppPrincipal(
            "public", APP_ID, APP_INSTANCE_ID, WORKSPACE_ID, Environment.PRODUCTION, appUser);

        SecurityContextHolder.getContext()
            .setAuthentication(new TestingAuthenticationToken(appPrincipal, null));
    }

    private AppChatFileDTO upload(String name, byte[] content) {
        return appChatFileFacade.uploadFile(
            AGENT_KEY, name, OptionalLong.of(content.length), new ByteArrayInputStream(content));
    }
}
