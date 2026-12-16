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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ByteChefAppSourceFacadeTest {

    private static final long APP_ID = 10L;
    private static final long APP_INSTANCE_ID = 30L;
    private static final long ASSET_FILE_ID = 7L;
    private static final int MAX_SOURCE_BYTES = 262144;
    private static final String SOURCE_SHA256 = "41cf6794ba4200b839c53531555f0f3998df4cbb01a4d5cb0b94e3ca5e23947d";
    private static final long OWNER_USER_ID = 5L;
    private static final long WORKSPACE_ID = 1L;

    private final App app = new App();

    @Mock
    private AppAuditPublisher appAuditPublisher;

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
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        app.setAcceptedSourceHash(SOURCE_SHA256);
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
            appAuditPublisher, appInstanceService, appService, assetFileFacadeProvider, userService);
    }

    @Test
    void testRunnableDraftIsReadOnce() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID))
            .thenReturn(toInputStream("source"), toInputStream("changed"));

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE_ID);

        assertThat(runnableDraft).isEqualTo(
            new ByteChefAppSourceDTO(
                "source", SOURCE_SHA256, "Purchase requests", Environment.DEVELOPMENT, null));

        verify(assetFileFacade, times(1)).downloadContent(ASSET_FILE_ID);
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
    void testAcceptReadsOnceAndStoresTheHashOfThatRead() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID))
            .thenReturn(toInputStream("source"), toInputStream("changed"));

        byteChefAppSourceFacade.accept(APP_ID, SOURCE_SHA256);

        verify(assetFileFacade, times(1)).downloadContent(ASSET_FILE_ID);
        verify(appService).updateAcceptedSourceHash(APP_ID, SOURCE_SHA256);
    }

    @Test
    void testAcceptTakesTheHashInItsStoredFormOnly() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("source"));

        assertThatThrownBy(() -> byteChefAppSourceFacade.accept(APP_ID, SOURCE_SHA256.toUpperCase(Locale.ROOT)))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(AppErrorType.SOURCE_CHANGED.getErrorKey()));

        verify(appService, never()).updateAcceptedSourceHash(anyLong(), anyString());
    }

    @Test
    void testDraftDiffReadsABoundedNumberOfVersionsWithinTheSizeLimit() {
        List<AssetFileVersion> assetFileVersions = new ArrayList<>();

        assetFileVersions.add(newVersion(1000L, 262145));

        for (long id = 1; id <= 200; id++) {
            assetFileVersions.add(newVersion(id, 6));
        }

        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("current"));
        when(assetFileFacade.downloadVersionContent(eq(ASSET_FILE_ID), anyLong()))
            .thenAnswer(invocation -> toInputStream("other"));
        when(assetFileFacade.getVersions(ASSET_FILE_ID)).thenReturn(assetFileVersions);

        ByteChefAppSourceDiffDTO draftDiff = byteChefAppSourceFacade.getDraftDiff(APP_ID);

        assertThat(draftDiff).isNotNull();
        assertThat(draftDiff.acceptedSource()).isNull();
        assertThat(draftDiff.acceptedSourceAvailable()).isFalse();

        verify(assetFileFacade, never()).downloadVersionContent(ASSET_FILE_ID, 1000L);
        verify(assetFileFacade, times(50)).downloadVersionContent(eq(ASSET_FILE_ID), anyLong());
        verify(assetFileFacade, times(1)).downloadContent(ASSET_FILE_ID);
    }

    @Test
    void testDraftDiffStopsAtTheAcceptedVersion() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("current"));
        when(assetFileFacade.downloadVersionContent(ASSET_FILE_ID, 2L)).thenReturn(toInputStream("source"));
        when(assetFileFacade.getVersions(ASSET_FILE_ID)).thenReturn(List.of(newVersion(2L, 6), newVersion(1L, 6)));

        ByteChefAppSourceDiffDTO draftDiff = byteChefAppSourceFacade.getDraftDiff(APP_ID);

        assertThat(draftDiff).isNotNull();
        assertThat(draftDiff.acceptedSource()).isEqualTo("source");

        verify(assetFileFacade, never()).downloadVersionContent(ASSET_FILE_ID, 1L);
    }

    @Test
    void testSettingTheSameDraftAgainChangesAndAuditsNothing() {
        AssetFile assetFile = new AssetFile();

        assetFile.setEnvironment(Environment.DEVELOPMENT);

        when(assetFileFacade.findByIdInWorkspace(ASSET_FILE_ID, WORKSPACE_ID)).thenReturn(assetFile);
        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("source"));

        byteChefAppSourceFacade.setDraft(APP_ID, ASSET_FILE_ID);

        verify(assetFileFacade).downloadContent(ASSET_FILE_ID);
        verify(appService, never()).updateSourceAssetFileId(anyLong(), anyLong());
        verifyNoMoreInteractions(appAuditPublisher);
    }

    @Test
    void testAcceptRefusesAnOversizedFileBeforeReadingIt() {
        stubDraftFile(MAX_SOURCE_BYTES + 1, "source");

        assertErrorType(() -> byteChefAppSourceFacade.accept(APP_ID, SOURCE_SHA256), AppErrorType.SOURCE_TOO_LARGE);

        verify(assetFileFacade, never()).downloadContent(anyLong());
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
    void testDraftDiffOfAFileDeletedBeforeItsVersionsAreListed() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("current"));
        when(assetFileFacade.getVersions(ASSET_FILE_ID)).thenThrow(new AssetFileNotFoundException("missing"));

        assertErrorType(() -> byteChefAppSourceFacade.getDraftDiff(APP_ID), AppErrorType.SOURCE_FILE_NOT_FOUND);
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

    private static AssetFileVersion newVersion(long id, long sizeBytes) {
        AssetFileVersion assetFileVersion = new AssetFileVersion();

        assetFileVersion.setId(id);
        assetFileVersion.setSizeBytes(sizeBytes);

        return assetFileVersion;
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
