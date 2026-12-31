/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceStateDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
@MockitoSettings(strictness = Strictness.LENIENT)
class ByteChefAppSourceFacadeTest {

    private static final long APP_ID = 10L;
    private static final long APP_INSTANCE_ID = 30L;
    private static final long ASSET_FILE_ID = 7L;
    private static final int MAX_SOURCE_BYTES = 262144;
    private static final String DRAFT_FILE_URL = "file://draft.jsx";
    private static final String SOURCE_REVISION = AppHashes.toSha256(DRAFT_FILE_URL.getBytes(StandardCharsets.UTF_8));
    private static final String SOURCE_SHA256 = "41cf6794ba4200b839c53531555f0f3998df4cbb01a4d5cb0b94e3ca5e23947d";
    private static final long OWNER_USER_ID = 5L;
    private static final long WORKSPACE_ID = 1L;

    private final App app = new App();

    @Mock
    private AppAuditPublisher appAuditPublisher;

    @Mock
    private AppFileStorage appFileStorage;

    @Mock
    private AppInstanceService appInstanceService;

    @Mock
    private AppService appService;

    @Mock
    private AssetFileFacade assetFileFacade;

    @Mock
    private ObjectProvider<AssetFileFacade> assetFileFacadeProvider;

    private ByteChefAppSourceFacade byteChefAppSourceFacade;

    @Mock
    private DataTableFileFacade dataTableFileFacade;

    @Mock
    private ObjectProvider<DataTableFileFacade> dataTableFileFacadeProvider;

    @Mock
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        app.acceptSource(new FileEntry("app.jsx", "file://app.jsx"), SOURCE_SHA256, SOURCE_REVISION);
        app.setId(APP_ID);
        app.setName("Purchase requests");
        app.setOwnerUserId(OWNER_USER_ID);
        app.setSourceAssetFileId(ASSET_FILE_ID);
        app.setWorkspaceId(WORKSPACE_ID);

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(APP_ID);
        appInstance.setEnvironment(Environment.DEVELOPMENT);
        appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);
        appInstance.setId(APP_INSTANCE_ID);

        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.of(appInstance));
        when(appService.getApp(APP_ID)).thenReturn(app);
        when(assetFileFacadeProvider.getIfAvailable()).thenReturn(assetFileFacade);
        when(assetFileFacade.findByIdInWorkspace(ASSET_FILE_ID, WORKSPACE_ID)).thenReturn(new AssetFile());

        byteChefAppSourceFacade = new ByteChefAppSourceFacadeImpl(
            appAuditPublisher, appFileStorage, appInstanceService, appService, new ApplicationProperties(),
            assetFileFacadeProvider, dataTableFileFacadeProvider, userService);
    }

    @Test
    void testRunnableDraftIsReadOnce() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID))
            .thenReturn(toInputStream("source"), toInputStream("changed"));

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID);

        assertThat(runnableDraft).isEqualTo(
            new ByteChefAppSourceDTO(
                "source", SOURCE_SHA256, "Purchase requests", Environment.DEVELOPMENT, null, null, 0, false));

        verify(assetFileFacade, times(1)).downloadContent(ASSET_FILE_ID);
    }

    @Test
    void testSourceStateReadsNoFile() {
        ByteChefAppSourceStateDTO sourceState = byteChefAppSourceFacade.getSourceState(APP_INSTANCE_ID);

        assertThat(sourceState.sha256()).isEqualTo(SOURCE_SHA256);

        verifyNoInteractions(assetFileFacade);
    }

    @Test
    void testSourceStateIsRefusedOutsideThePreview() {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(APP_ID);
        appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);
        appInstance.setProjectDeploymentId(1L);

        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.of(appInstance));

        assertErrorType(
            () -> byteChefAppSourceFacade.getSourceState(APP_INSTANCE_ID), AppErrorType.SOURCE_NOT_ACCEPTED);

        appInstance.setHostingTarget(AppHostingTarget.VERCEL);

        assertThatThrownBy(() -> byteChefAppSourceFacade.getSourceState(APP_INSTANCE_ID))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testRunnableDraftNamesNoPublicUrlWhenNoneIsConfigured() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("source"));

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID);

        assertThat(runnableDraft.publicUrl()).isNull();
    }

    @ParameterizedTest
    @ValueSource(longs = {
        0, 10485760
    })
    void testRunnableDraftGivesTheSizeLimitOfFiles(long maxFileSizeBytes) {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("source"));
        when(dataTableFileFacade.getMaxFileSizeBytes()).thenReturn(maxFileSizeBytes);
        when(dataTableFileFacadeProvider.getIfAvailable()).thenReturn(dataTableFileFacade);

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID);

        assertThat(runnableDraft.maxFileSizeBytes()).isEqualTo(maxFileSizeBytes);
    }

    @Test
    void testRunnableDraftGivesNoSizeLimitOfFilesWithoutDataTableFiles() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("source"));
        when(dataTableFileFacadeProvider.getIfAvailable()).thenReturn(null);

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID);

        assertThat(runnableDraft.maxFileSizeBytes()).isZero();
    }

    @Test
    void testRunnableDraftTellsThatTheAppHasAnIcon() {
        app.setIcon(new FileEntry("icon.png", "file://icon.png"));

        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("source"));

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID);

        assertThat(runnableDraft.hasIcon()).isTrue();
    }

    @ParameterizedTest
    @CsvSource(
        nullValues = "null", value = {
            "Marko,Horvat,Marko Horvat", "null,Horvat,Horvat", "' ',null,marko"
        })
    void testRunnableDraftNamesTheOwnerOfTheApp(String firstName, String lastName, String ownerName) {
        User user = new User();

        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setLogin("marko");

        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("source"));
        when(userService.fetchUser(OWNER_USER_ID)).thenReturn(Optional.of(user));

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID);

        assertThat(runnableDraft.ownerName()).isEqualTo(ownerName);
    }

    @Test
    void testSettingTheSameDraftAgainChangesAndAuditsNothing() {
        AssetFile assetFile = new AssetFile();

        assetFile.setEnvironment(Environment.DEVELOPMENT);
        assetFile.setFile(new FileEntry("app.jsx", DRAFT_FILE_URL));

        when(assetFileFacade.findByIdInWorkspace(ASSET_FILE_ID, WORKSPACE_ID)).thenReturn(assetFile);
        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("source"));

        byteChefAppSourceFacade.setDraft(APP_ID, ASSET_FILE_ID);

        verify(assetFileFacade).downloadContent(ASSET_FILE_ID);
        verify(appService, never()).updateSourceAssetFileId(anyLong(), anyLong());
        verifyNoMoreInteractions(appAuditPublisher);
    }

    @Test
    void testDraftDiffRefusesAnOversizedFileBeforeReadingIt() {
        stubDraftFile(MAX_SOURCE_BYTES + 1, "source");

        assertErrorType(() -> byteChefAppSourceFacade.getDraftDiff(APP_ID), AppErrorType.SOURCE_TOO_LARGE);

        verify(assetFileFacade, never()).downloadContent(anyLong());
    }

    @Test
    void testRunnableDraftRefusesAnOversizedFileBeforeReadingIt() {
        stubDraftFile(MAX_SOURCE_BYTES + 1, "source");

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID), AppErrorType.SOURCE_NOT_ACCEPTED);

        verify(assetFileFacade, never()).downloadContent(anyLong());
    }

    @Test
    void testSetDraftRefusesAnOversizedFileBeforeReadingIt() {
        stubDraftFile(MAX_SOURCE_BYTES + 1, "source");

        assertErrorType(() -> byteChefAppSourceFacade.setDraft(APP_ID, ASSET_FILE_ID), AppErrorType.SOURCE_TOO_LARGE);

        verify(assetFileFacade, never()).downloadContent(anyLong());
    }

    @Test
    void testStoredBytesDecideWhenTheFileSizeIsTooSmall() {
        stubDraftFile(6, "a".repeat(MAX_SOURCE_BYTES + 1));

        assertErrorType(() -> byteChefAppSourceFacade.setDraft(APP_ID, ASSET_FILE_ID), AppErrorType.SOURCE_TOO_LARGE);
    }

    @Test
    void testAnotherFaultIsNotReportedAsAMissingFile() {
        IllegalArgumentException illegalArgumentException = new IllegalArgumentException("another fault");

        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenThrow(illegalArgumentException);

        assertThatThrownBy(() -> byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID))
            .isSameAs(illegalArgumentException);
    }

    @Test
    void testDisabledAssetFilesAnswerLikeAMissingFile() {
        when(assetFileFacadeProvider.getIfAvailable()).thenReturn(null);

        assertThatThrownBy(() -> byteChefAppSourceFacade.setDraft(APP_ID, ASSET_FILE_ID))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(AppErrorType.SOURCE_FILE_NOT_FOUND.getErrorKey()));
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(AppErrorType.nameOf(configurationException.getErrorKey()))
                .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey())));
    }

    private void stubDraftFile(long sizeBytes, String content) {
        AssetFile assetFile = new AssetFile();

        assetFile.setEnvironment(Environment.DEVELOPMENT);
        assetFile.setSizeBytes(sizeBytes);

        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream(content));
        when(assetFileFacade.findByIdInWorkspace(ASSET_FILE_ID, WORKSPACE_ID)).thenReturn(assetFile);
    }

    private static InputStream toInputStream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }
}
