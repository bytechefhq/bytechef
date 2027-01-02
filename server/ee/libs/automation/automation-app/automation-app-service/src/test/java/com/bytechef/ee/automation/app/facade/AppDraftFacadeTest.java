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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppService.SourceAcceptance;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
@MockitoSettings(strictness = Strictness.LENIENT)
class AppDraftFacadeTest {

    private static final long APP_ID = 10L;
    private static final long ASSET_FILE_ID = 7L;
    private static final int MAX_SOURCE_BYTES = 262144;
    private static final String DRAFT_FILE_URL = "file://draft.jsx";
    private static final FileEntry SOURCE_FILE = new FileEntry("app.jsx", "file://app.jsx");
    private static final String SOURCE_REVISION = AppHashes.toSha256(DRAFT_FILE_URL.getBytes(StandardCharsets.UTF_8));
    private static final String SOURCE_SHA256 = "41cf6794ba4200b839c53531555f0f3998df4cbb01a4d5cb0b94e3ca5e23947d";
    private static final long WORKSPACE_ID = 1L;

    private final App app = new App();

    @Mock
    private AppAuditPublisher appAuditPublisher;

    private AppDraftFacade appDraftFacade;

    @Mock
    private AppFileStorage appFileStorage;

    @Mock
    private AppNeedsProposals appNeedsProposals;

    @Mock
    private AppPreviews appPreviews;

    @Mock
    private AppProjectAccess appProjectAccess;

    @Mock
    private AppService appService;

    @Mock
    private AssetFileFacade assetFileFacade;

    @Mock
    private ObjectProvider<AssetFileFacade> assetFileFacadeProvider;

    @Mock
    private CallableWorkflowChecker callableWorkflowChecker;

    private String needsSha256;

    @Mock
    private PlatformTransactionManager platformTransactionManager;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        TransactionSynchronizationManager.initSynchronization();

        app.setId(APP_ID);
        app.setKind(AppKind.BYTECHEF);
        app.setSourceAssetFileId(ASSET_FILE_ID);
        app.setWorkspaceId(WORKSPACE_ID);

        needsSha256 = AppNeedRules.hashWithSchemas(AppNeeds.empty());

        when(appFileStorage.storeSource(any())).thenReturn(SOURCE_FILE);
        when(appService.acceptNeeds(APP_ID)).thenReturn(app);
        when(appService.getApp(APP_ID)).thenReturn(app);
        when(assetFileFacadeProvider.getIfAvailable()).thenReturn(assetFileFacade);

        stubDraftFile(6);

        appDraftFacade = new AppDraftFacadeImpl(
            appAuditPublisher, appFileStorage, appNeedsProposals, appPreviews, appProjectAccess, appService,
            assetFileFacadeProvider, callableWorkflowChecker, platformTransactionManager, projectService,
            projectWorkflowService, workflowService);
    }

    @AfterEach
    void afterEach() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void testAcceptReadsOnceAndStoresWhatItRead() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID))
            .thenReturn(toInputStream("source"), toInputStream("changed"));

        appDraftFacade.accept(APP_ID, SOURCE_SHA256, null, needsSha256);

        verify(assetFileFacade, times(1)).downloadContent(ASSET_FILE_ID);
        verify(appFileStorage).storeSource("source".getBytes(StandardCharsets.UTF_8));
        verify(appService).acceptSource(
            APP_ID, SOURCE_FILE, SOURCE_SHA256, SOURCE_REVISION, SourceAcceptance.REVIEWED);
    }

    @Test
    void testAcceptTakesTheHashInItsStoredFormOnly() {
        when(assetFileFacade.downloadContent(ASSET_FILE_ID)).thenReturn(toInputStream("source"));

        assertErrorType(
            () -> appDraftFacade.accept(APP_ID, SOURCE_SHA256.toUpperCase(Locale.ROOT), null, needsSha256),
            AppErrorType.SOURCE_CHANGED);

        verify(appService, never()).acceptSource(anyLong(), any(), anyString(), anyString(), any());
        verify(appService, never()).acceptNeeds(anyLong());
    }

    @Test
    void testAcceptRefusesAnOversizedFileBeforeReadingIt() {
        stubDraftFile(MAX_SOURCE_BYTES + 1);

        assertErrorType(
            () -> appDraftFacade.accept(APP_ID, SOURCE_SHA256, null, needsSha256), AppErrorType.SOURCE_TOO_LARGE);

        verify(assetFileFacade, never()).downloadContent(anyLong());
    }

    @Test
    void testDraftWithAnOversizedFileIsShownWithoutReadingIt() {
        stubDraftFile(MAX_SOURCE_BYTES + 1);

        AppDraftDTO appDraft = appDraftFacade.getDraft(APP_ID);

        assertThat(appDraft.sourceSha256()).isNull();
        assertThat(appDraft.accepted()).isFalse();

        verify(assetFileFacade, never()).downloadContent(anyLong());
    }

    @Test
    void testDraftWhoseSourceTheCallerMayNotReadIsShownWithoutIt() {
        when(assetFileFacade.findByIdInWorkspace(ASSET_FILE_ID, WORKSPACE_ID))
            .thenThrow(new AccessDeniedException("Access Denied"));

        AppDraftDTO appDraft = appDraftFacade.getDraft(APP_ID);

        assertThat(appDraft.sourceSha256()).isNull();
        assertThat(appDraft.accepted()).isFalse();
    }

    @Test
    void testSavedNeedsAreAnsweredToACallerWhoMayNotReadTheSource() {
        when(appService.updateNeeds(APP_ID, AppNeeds.empty())).thenReturn(app);
        when(assetFileFacade.findByIdInWorkspace(ASSET_FILE_ID, WORKSPACE_ID))
            .thenThrow(new AccessDeniedException("Access Denied"));

        assertThat(appDraftFacade.updateNeeds(APP_ID, AppNeeds.empty())
            .sourceSha256()).isNull();
        assertThat(appDraftFacade.updateNeeds(APP_ID, AppNeeds.empty(), AppDraftFacade.NeedsAcceptance.ACCEPT, true)
            .draft()
            .sourceSha256()).isNull();
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(AppErrorType.nameOf(configurationException.getErrorKey()))
                .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey())));
    }

    private void stubDraftFile(long sizeBytes) {
        AssetFile assetFile = new AssetFile();

        assetFile.setFile(new FileEntry("app.jsx", DRAFT_FILE_URL));
        assetFile.setSizeBytes(sizeBytes);

        when(assetFileFacade.findByIdInWorkspace(ASSET_FILE_ID, WORKSPACE_ID)).thenReturn(assetFile);
    }

    private static InputStream toInputStream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }
}
