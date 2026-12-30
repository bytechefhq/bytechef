/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.assertErrorType;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.assetfile.file.storage.AssetFileFileStorage;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectVersionWorkflowChangeFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.project.ProjectHandler;
import com.bytechef.automation.project.definition.ProjectDefinition;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppPublishSourceDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.configuration.domain.ProjectCodeWorkflow;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowDraftFacade;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacadeImpl;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.ee.platform.codeworkflow.loader.automation.ProjectHandlerLoader;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.audit.AuditEvent;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import(PostgreSQLContainerConfiguration.class)
class AppProjectPublishIntTest extends AbstractAppProjectIntTest {

    @Autowired
    private AppDeploymentService appDeploymentService;

    @MockitoSpyBean
    private AssetFileFileStorage assetFileFileStorage;

    @Autowired
    private ByteChefAppPublishFacade byteChefAppPublishFacade;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade;

    private @Nullable Long projectDeploymentId;

    @Test
    void testAcceptedAppsArePublishedWithTheProject() {
        long appId = createAcceptedByteChefApp("Requests");
        long standaloneAppId = createAcceptedStandaloneApp("Portal");

        appDraftFacade.setCommit(standaloneAppId, "main", FIRST_COMMIT);

        assertThat(appPublishReviewFacade.review(projectId))
            .extracting(AppPublishReviewDTO::name, AppPublishReviewDTO::state, AppPublishReviewDTO::contentKey)
            .containsExactlyInAnyOrder(
                tuple("Requests", State.PUBLISHED, null),
                tuple("Portal", State.PUBLISHED, null));

        assertThat(publishProject()).isEqualTo(1);

        App app = appService.getApp(appId);
        AppVersion appVersion = getAppVersion(appId, 1);

        assertThat(appVersion.getNeeds()).isEqualTo(AppNeeds.empty());
        assertThat(appVersion.getRuntimeMajorVersion()).isEqualTo(1);
        assertThat(appVersion.getSourceHash()).isEqualTo(app.getAcceptedSourceHash());
        assertThat(readSource(appVersion)).isEqualTo(SOURCE);

        AppVersion standaloneAppVersion = getAppVersion(standaloneAppId, 1);

        assertThat(standaloneAppVersion.getNeeds()).isEqualTo(connectionNeeds("sendMessage"));
        assertThat(standaloneAppVersion.getGitCommitSha()).isEqualTo(FIRST_COMMIT);
        assertThat(standaloneAppVersion.getGitRef()).isEqualTo("main");
        assertThat(standaloneAppVersion.getRuntimeMajorVersion()).isNull();
        assertThat(standaloneAppVersion.getSourceFile()).isNull();
        assertThat(standaloneAppVersion.getSourceHash()).isNull();
    }

    @ParameterizedTest
    @EnumSource(AppKind.class)
    void testNeverAcceptedAppIsLeftOut(AppKind appKind) {
        long appId = appKind == AppKind.BYTECHEF ? createByteChefApp("Requests") : createStandaloneApp("Portal");

        saveUnacceptedNeeds(appId, appKind == AppKind.BYTECHEF ? AppNeeds.empty() : connectionNeeds("sendMessage"));

        assertThat(appPublishReviewFacade.review(projectId)).singleElement()
            .satisfies(appPublishReview -> {
                assertThat(appPublishReview.state()).isEqualTo(State.LEFT_OUT);
                assertThat(appPublishReview.contentKey()).isNull();
                assertThat(appPublishReview.sourceSha256()).isNull();
                assertThat(appPublishReview.needsSha256()).isNull();
            });

        publishProject();
        publishProject(Set.of(outdatedKey(appId)));

        assertThat(appVersionService.hasAppVersions(appId)).isFalse();
    }

    @Test
    void testAcceptingOnlyTheNeedsOfAnAppRunByByteChefLeavesItOut() {
        long appId = createByteChefApp("Requests");

        appDraftFacade.updateNeeds(appId, AppNeeds.empty());

        publishProject();

        assertThat(appVersionService.hasAppVersions(appId)).isFalse();
    }

    @Test
    void testEditedSourceStopsThePublishUnlessAcknowledged() {
        long appId = createAcceptedByteChefApp("Requests");

        List<AppPublishReviewDTO> shownReview = appPublishReviewFacade.review(projectId);

        editDraft(appId, "edited");

        assertThat(shownReview).extracting(AppPublishReviewDTO::state)
            .containsExactly(State.PUBLISHED);
        assertThatPublishIsRefused(
            this::publishProject, AppErrorType.APP_DRAFT_NOT_ACCEPTED, "'Requests'");
        assertThat(appVersionService.hasAppVersions(appId)).isFalse();

        App app = appService.getApp(appId);

        assertThat(appPublishReviewFacade.review(projectId)).singleElement()
            .satisfies(appPublishReview -> {
                assertThat(appPublishReview.state()).isEqualTo(State.CHANGED);
                assertThat(appPublishReview.contentKey())
                    .matches("app:%s:outdated:[0-9a-f]{64}".formatted(getUuid(appId)));
                assertThat(appPublishReview.details()).startsWith("The source changed");
                assertThat(appPublishReview.sourceSha256()).isEqualTo(app.getAcceptedSourceHash());
            });

        clearInvocations(assetFileFileStorage);

        publishProject(Set.of(outdatedKey(appId), "app:unknown:outdated"));

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(SOURCE);

        verify(assetFileFileStorage, never()).getInputStream(any());
    }

    @Test
    void testAKeyIsNotValidForACopyAcceptedLater() {
        long appId = createAcceptedByteChefApp("Requests");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);

        editDraft(appId, "edited");

        String shownKey = outdatedKey(appId);

        acceptDraft(appId);
        editDraft(appId, "edited again");

        assertErrorType(() -> publishProject(Set.of(shownKey)), AppErrorType.APP_DRAFT_NOT_ACCEPTED);

        String sourceKey = outdatedKey(appId);

        appDraftFacade.updateNeeds(appId, workflowNeeds(projectWorkflow));

        assertErrorType(() -> publishProject(Set.of(sourceKey)), AppErrorType.APP_DRAFT_NOT_ACCEPTED);

        publishProject(Set.of(outdatedKey(appId)));

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo("edited");
    }

    @Test
    void testTheReviewSaysWhenNeedsWereAcceptedAfterTheScreen() {
        long appId = createAcceptedByteChefApp("Requests");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);

        assertThat(isNeedsAcceptedAfterSource()).isFalse();

        appDraftFacade.updateNeeds(appId, workflowNeeds(projectWorkflow));

        assertThat(isNeedsAcceptedAfterSource()).isTrue();

        editDraft(appId, "edited");

        assertThat(isNeedsAcceptedAfterSource()).isTrue();

        acceptDraft(appId);

        assertThat(isNeedsAcceptedAfterSource()).isFalse();

        publishProject();
        projectFacade.restoreProjectVersion(projectId, 1);

        assertThat(isNeedsAcceptedAfterSource()).isFalse();
    }

    @Test
    void testChangedNeedsStopThePublishUnlessAcknowledged() {
        long appId = createAcceptedStandaloneApp("Portal");

        appDraftFacade.setCommit(appId, "main", FIRST_COMMIT);
        saveUnacceptedNeeds(appId, connectionNeeds("sendMessage", "deleteMessage"));
        appDraftFacade.setCommit(appId, "release", SECOND_COMMIT);

        assertThatPublishIsRefused(this::publishProject, AppErrorType.APP_DRAFT_NOT_ACCEPTED, "'Portal'");

        publishProject(Set.of(outdatedKey(appId)));

        AppVersion appVersion = getAppVersion(appId, 1);

        assertThat(appVersion.getNeeds()).isEqualTo(connectionNeeds("sendMessage"));
        assertThat(appVersion.getGitCommitSha()).isEqualTo(FIRST_COMMIT);
        assertThat(appVersion.getGitRef()).isEqualTo("main");
    }

    @Test
    void testNeedsBroughtBackArePublishedWithTheCommitOfTheDraft() {
        long appId = createAcceptedStandaloneApp("Portal");

        appDraftFacade.setCommit(appId, "main", FIRST_COMMIT);
        saveUnacceptedNeeds(appId, connectionNeeds("sendMessage", "deleteMessage"));
        appDraftFacade.setCommit(appId, "release", SECOND_COMMIT);

        assertThat(appDraftFacade.getDraft(appId)
            .acceptedGitCommitSha()).isEqualTo(FIRST_COMMIT);

        saveUnacceptedNeeds(appId, connectionNeeds("sendMessage"));

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.accepted()).isTrue();
        assertThat(appDraft.acceptedGitRef()).isEqualTo("release");
        assertThat(appDraft.acceptedGitCommitSha()).isEqualTo(SECOND_COMMIT);

        publishProject();

        AppVersion appVersion = getAppVersion(appId, 1);

        assertThat(appVersion.getNeeds()).isEqualTo(connectionNeeds("sendMessage"));
        assertThat(appVersion.getGitRef()).isEqualTo("release");
        assertThat(appVersion.getGitCommitSha()).isEqualTo(SECOND_COMMIT);
    }

    @Test
    void testDeletedDraftFileStopsThePublishUnlessAcknowledged() {
        long appId = createAcceptedByteChefApp("Requests");

        App app = appService.getApp(appId);

        assetFileFacade.delete(app.getSourceAssetFileId());

        assertThatPublishIsRefused(this::publishProject, AppErrorType.APP_DRAFT_NOT_ACCEPTED, "'Requests'");

        publishProject(Set.of(outdatedKey(appId)));

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(SOURCE);
    }

    @Test
    void testEachChangedAppNeedsItsOwnKey() {
        long firstAppId = createAcceptedByteChefApp("First");
        long secondAppId = createAcceptedByteChefApp("Second");

        editDraft(firstAppId, "edited");
        editDraft(secondAppId, "edited");

        assertThatThrownBy(() -> publishProject(Set.of(outdatedKey(firstAppId))))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("'Second'")
            .hasMessageNotContaining("'First'");
        assertThat(appVersionService.hasAppVersions(firstAppId)).isFalse();

        publishProject(Set.of(outdatedKey(firstAppId), outdatedKey(secondAppId)));

        assertThat(appVersionService.getProjectAppVersions(projectId, 1)).hasSize(2);
    }

    @Test
    void testPublishRefusesUnreadSource() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        assertThat(appPublishReviewFacade.review(projectId)).singleElement()
            .satisfies(appPublishReview -> {
                assertThat(appPublishReview.state()).isEqualTo(State.SOURCE_UNREAD);
                assertThat(appPublishReview.contentKey())
                    .matches("app:%s:unread:[0-9a-f]{64}".formatted(getUuid(appId)));
            });

        List<ThrowingCallable> publishes = List.of(
            this::publishProject, () -> projectFacade.publishProjectWithDraftWorkflows(projectId, null, false),
            () -> projectService.publishProject(projectId, null, false));

        for (ThrowingCallable publish : publishes) {
            assertThatPublishIsRefused(publish, AppErrorType.APP_SOURCE_UNREAD, "'Requests'");
            assertThatThrownBy(publish).hasMessageContaining("from Studio or the chat");
        }

        assertThatNothingIsPublished(appId);
    }

    @Test
    void testCodeProjectSaveRefusesUnreadSource() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        assertErrorType(
            () -> saveCodeProject(ProjectPublishOptions.DEFAULT), AppErrorType.APP_SOURCE_UNREAD);
        assertThatNothingIsPublished(appId);

        saveCodeProject(new ProjectPublishOptions(Set.of(), Set.of(unreadKey(appId))));

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(OTHER_SOURCE);
    }

    @Test
    void testAcknowledgedUnreadSourceIsPublished() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);
        publishUnread(Set.of(unreadKey(appId)));

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(OTHER_SOURCE);
        assertThat(isSourceUnread(appId)).isFalse();

        publishProject();

        assertThat(appVersionService.getAppVersions(appId)).hasSize(2);
    }

    @Test
    void testEachUnreadAppNeedsItsOwnKey() {
        long firstAppId = createAcceptedByteChefApp("First");
        long secondAppId = createAcceptedByteChefApp("Second");

        saveSource(firstAppId, OTHER_SOURCE);
        saveSource(secondAppId, OTHER_SOURCE);

        assertThatThrownBy(() -> publishUnread(Set.of(unreadKey(firstAppId))))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("'Second'")
            .hasMessageNotContaining("'First'");
        assertThatNothingIsPublished(firstAppId);
    }

    @Test
    void testAcknowledgementNeedsAppManage() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        Set<String> unreadKeys = Set.of(unreadKey(appId));

        denyAppManage(appId);

        for (Set<String> acknowledgedUnreadKeys : List.of(unreadKeys, Set.<String>of())) {
            assertThatPublishIsRefused(
                () -> publishUnread(acknowledgedUnreadKeys), AppErrorType.APP_SOURCE_UNREAD, "'Requests'");
            assertThatThrownBy(() -> publishUnread(acknowledgedUnreadKeys))
                .hasMessageContaining("manage the app in the Development environment")
                .hasMessageContaining("which you do not have for: 'Requests'");
        }

        assertThatNothingIsPublished(appId);
    }

    @Test
    void testAcknowledgingTwoAppsNeedsAppManageOnBoth() {
        long managedAppId = createAcceptedByteChefApp("Managed");
        long otherAppId = createAcceptedByteChefApp("Other");

        saveSource(managedAppId, OTHER_SOURCE);
        saveSource(otherAppId, OTHER_SOURCE);

        Set<String> unreadKeys = Set.of(unreadKey(managedAppId), unreadKey(otherAppId));

        denyAppManage(otherAppId);

        assertThatThrownBy(() -> publishUnread(unreadKeys)).isInstanceOf(ConflictException.class)
            .hasMessageContaining("which you do not have for: 'Other'")
            .hasMessageNotContaining("'Managed'");
        assertThatNothingIsPublished(managedAppId);
        assertThatNothingIsPublished(otherAppId);
        assertThatNoSourceIsAcknowledged();
    }

    @Test
    void testRefusalDoesNotNameAnAppTheCallerCannotAccess() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        Set<String> unreadKeys = Set.of(unreadKey(appId));

        denyAppManage(appId);
        when(permissionService.getMyWorkspaceScopes(anyLong())).thenReturn(Set.of());

        assertThatPublishIsRefused(
            () -> publishUnread(unreadKeys), AppErrorType.APP_SOURCE_UNREAD, "an app you cannot access");
        assertThatThrownBy(() -> publishUnread(unreadKeys)).hasMessageNotContaining("Requests");

        when(permissionService.getMyWorkspaceScopes(anyLong())).thenReturn(Set.of("APP_VIEW"));

        assertThatNothingIsPublished(appId);
    }

    @Test
    void testEachAcknowledgedSourceIsAudited() {
        long firstAppId = createAcceptedByteChefApp("First");
        long secondAppId = createAcceptedByteChefApp("Second");

        createAcceptedByteChefApp("Read");

        saveSource(firstAppId, OTHER_SOURCE);
        saveSource(secondAppId, "saved second");

        assertErrorType(() -> publishUnread(Set.of(unreadKey(firstAppId))), AppErrorType.APP_SOURCE_UNREAD);
        assertThatNoSourceIsAcknowledged();

        publishUnread(Set.of(unreadKey(firstAppId), unreadKey(secondAppId)));

        assertThatSourcesAreAcknowledged(firstAppId, secondAppId);

        publishProject();

        assertThatSourcesAreAcknowledged(firstAppId, secondAppId);
    }

    @Test
    void testPublicApiCannotAcknowledgeUnread() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        ProjectPublishOptions projectPublishOptions = ProjectPublishOptions.of(List.of(unreadKey(appId)));

        assertErrorType(
            () -> projectFacade.publishProjectWithDraftWorkflows(projectId, null, false, projectPublishOptions),
            AppErrorType.APP_SOURCE_UNREAD);
        assertThatNothingIsPublished(appId);
    }

    @Test
    void testStaleUnreadKeyIsRefused() {
        long appId = createAcceptedByteChefApp("Requests");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);

        saveSource(appId, OTHER_SOURCE);

        String firstKey = unreadKey(appId);

        saveSource(appId, "saved again");

        assertErrorType(() -> publishUnread(Set.of(firstKey)), AppErrorType.APP_SOURCE_UNREAD);

        String secondKey = unreadKey(appId);

        appDraftFacade.updateNeeds(appId, workflowNeeds(projectWorkflow));

        assertErrorType(() -> publishUnread(Set.of(secondKey)), AppErrorType.APP_SOURCE_UNREAD);

        String thirdKey = unreadKey(appId);
        String projectWorkflowUuid = projectWorkflow.getUuidAsString();
        Map<String, Object> schema = Map.of("type", "object", "additionalProperties", false);

        saveUnacceptedNeeds(appId, workflowNeeds(getProjectUuid(projectId), projectWorkflowUuid, schema, schema));

        assertThat(appDraftFacade.getDraft(appId)
            .accepted()).isTrue();
        assertErrorType(() -> publishUnread(Set.of(thirdKey)), AppErrorType.APP_SOURCE_UNREAD);

        String fourthKey = unreadKey(appId);

        saveUnacceptedNeeds(
            appId,
            workflowNeeds(
                getProjectUuid(projectId), projectWorkflowUuid, schema, Map.of("type", "string")));

        assertErrorType(() -> publishUnread(Set.of(fourthKey)), AppErrorType.APP_SOURCE_UNREAD);
        assertThatNothingIsPublished(appId);

        publishUnread(Set.of(unreadKey(appId)));

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo("saved again");
    }

    @Test
    void testChangedAndUnreadNeedsBothKeys() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);
        editDraft(appId, "edited");

        assertThat(appPublishReviewFacade.review(projectId)).extracting(AppPublishReviewDTO::state)
            .containsExactly(State.CHANGED, State.SOURCE_UNREAD);

        String outdatedKey = outdatedKey(appId);
        String unreadKey = unreadKey(appId);

        assertErrorType(() -> publishProject(Set.of(outdatedKey)), AppErrorType.APP_SOURCE_UNREAD);
        assertErrorType(() -> publishUnread(Set.of(unreadKey)), AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        assertErrorType(
            () -> publishUnread(Set.of(outdatedKey, unreadKey)), AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        assertThatNothingIsPublished(appId);

        projectFacade.publishProject(
            projectId, null, false, new ProjectPublishOptions(Set.of(outdatedKey), Set.of(unreadKey)));

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(OTHER_SOURCE);
    }

    @Test
    void testFailedPublishLeavesTheSourceUnread() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        Set<String> unreadKeys = Set.of(unreadKey(appId));
        String acceptedSourceHash = getAcceptedSourceHash(appId);

        doThrow(new IllegalStateException("storage is down")).when(appFileStorage)
            .storeSource(any());

        assertThatThrownBy(() -> publishUnread(unreadKeys)).hasMessageContaining("storage is down");

        verify(appService).acknowledgeSource(appId, acceptedSourceHash);

        assertThatNoSourceIsAcknowledged();
        assertThatNothingIsPublished(appId);
    }

    @Test
    void testPublishThatWaitsForASaveDoesNotTakeTheKeyShownBefore() throws Exception {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        Set<String> unreadKeys = Set.of(unreadKey(appId));

        runWhileWaiting(
            () -> saveSource(appId, "saved again"),
            () -> assertErrorType(() -> publishUnread(unreadKeys), AppErrorType.APP_SOURCE_UNREAD), () -> {});

        assertThatNothingIsPublished(appId);
    }

    @Test
    void testReviewShowsNoSource() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        assertThat(JsonUtils.write(appPublishReviewFacade.review(projectId))).contains(unreadKey(appId))
            .doesNotContain("other");
    }

    @Test
    void testFirstPublishSourceHasNoPublishedSource() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        ByteChefAppPublishSourceDTO publishSource = byteChefAppPublishFacade.getPublishSource(appId);

        assertThat(publishSource).isEqualTo(
            new ByteChefAppPublishSourceDTO(
                appId, "Requests", null, null, false, OTHER_SOURCE, getAcceptedSourceHash(appId), null,
                AppNeeds.empty(), unreadKey(appId)));
    }

    @Test
    void testPublishSourceComparesWithTheLatestPublishedVersion() {
        long appId = createAcceptedByteChefApp("Requests");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);

        publishProject();
        saveSource(appId, "published second");
        publishUnread(Set.of(unreadKey(appId)));

        assertThat(byteChefAppPublishFacade.getPublishSource(appId)
            .contentKey()).isNull();

        saveSource(appId, OTHER_SOURCE);
        appDraftFacade.updateNeeds(appId, workflowNeeds(projectWorkflow));
        editDraft(appId, "edited and not accepted");

        ByteChefAppPublishSourceDTO publishSource = byteChefAppPublishFacade.getPublishSource(appId);

        assertThat(publishSource.publishedProjectVersion()).isEqualTo(2);
        assertThat(publishSource.publishedSource()).isEqualTo("published second");
        assertThat(publishSource.publishedSourceMissing()).isFalse();
        assertThat(publishSource.publishedNeeds()).isEqualTo(AppNeeds.empty());
        assertThat(publishSource.acceptedSource()).isEqualTo(OTHER_SOURCE);
        assertThat(publishSource.acceptedNeeds()).isEqualTo(workflowNeeds(projectWorkflow));
        assertThat(publishSource.contentKey()).isEqualTo(unreadKey(appId));
    }

    @Test
    void testPublishSourceSaysThatThePublishedSourceIsMissing() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        saveSource(appId, OTHER_SOURCE);

        AppVersion appVersion = getAppVersion(appId, 1);

        doThrow(new FileStorageException("secret-location")).when(appFileStorage)
            .readSource(appVersion.getSourceFile());

        assertPublishedSourceIsMissing(appId);

        doReturn("another text".getBytes(StandardCharsets.UTF_8)).when(appFileStorage)
            .readSource(appVersion.getSourceFile());

        assertPublishedSourceIsMissing(appId);

        publishUnread(Set.of(unreadKey(appId)));

        assertThat(readSource(getAppVersion(appId, 2))).isEqualTo(OTHER_SOURCE);
    }

    @Test
    void testPublishSourceNeedsAnAcceptedSourceOfAnAppRunByByteChef() {
        long appId = createByteChefApp("Requests");
        long standaloneAppId = createAcceptedStandaloneApp("Portal");

        assertErrorType(
            () -> byteChefAppPublishFacade.getPublishSource(appId), AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        assertErrorType(
            () -> byteChefAppPublishFacade.getPublishSource(standaloneAppId),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
    }

    @Test
    void testWorkflowThatIsGoneStopsThePublishUnlessAcknowledged() {
        long appId = createByteChefApp("Requests");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);

        appDraftFacade.updateNeeds(appId, workflowNeeds(projectWorkflow));
        acceptDraft(appId);

        publishProject();

        ProjectWorkflow draftProjectWorkflow = projectWorkflowFacade.getProjectWorkflows(projectId)
            .stream()
            .findFirst()
            .map(projectWorkflowDTO -> new ProjectWorkflow(projectId, 2, projectWorkflowDTO.getId()))
            .orElseThrow();

        projectWorkflowFacade.deleteWorkflow(draftProjectWorkflow.getWorkflowId());

        String contentKey = getContentKey(appId, State.WORKFLOW_MISSING);

        assertThat(contentKey).startsWith(
            "app:%s:workflow:%s:".formatted(getUuid(appId), projectWorkflow.getUuidAsString()));

        assertThat(appPublishReviewFacade.review(projectId)).singleElement()
            .satisfies(appPublishReview -> {
                assertThat(appPublishReview.state()).isEqualTo(State.WORKFLOW_MISSING);
                assertThat(appPublishReview.contentKey()).isEqualTo(contentKey);
            });
        assertThatPublishIsRefused(
            this::publishProject, AppErrorType.APP_WORKFLOW_UNAVAILABLE, projectWorkflow.getUuidAsString());

        editDraft(appId, "edited");

        assertThat(appPublishReviewFacade.review(projectId)).extracting(AppPublishReviewDTO::state)
            .containsExactly(State.CHANGED, State.WORKFLOW_MISSING);
        assertErrorType(() -> publishProject(Set.of(contentKey)), AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        assertErrorType(
            () -> publishProject(Set.of(outdatedKey(appId))), AppErrorType.APP_WORKFLOW_UNAVAILABLE);

        publishProject(Set.of(contentKey, outdatedKey(appId)));

        assertThat(getAppVersion(appId, 2)
            .getNeeds()).isEqualTo(workflowNeeds(projectWorkflow));
    }

    @Test
    void testWorkflowThatCannotBeCalledStopsThePublish() {
        long appId = createByteChefApp("Requests");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);

        appDraftFacade.updateNeeds(appId, workflowNeeds(projectWorkflow));
        acceptDraft(appId);

        for (String definition : List.of(
            callableDefinition("Approve", OPEN_SCHEMA), "{\"label\": \"Approve\", \"tasks\": []}")) {

            updateWorkflow(projectWorkflow, definition);

            assertThatPublishIsRefused(
                this::publishProject, AppErrorType.APP_WORKFLOW_UNAVAILABLE, "cannot be called");
        }

        updateWorkflow(projectWorkflow, callableDefinition("Approve", CLOSED_SCHEMA));

        publishProject();

        assertThat(appVersionService.hasAppVersions(appId)).isTrue();
    }

    @Test
    void testWorkflowOfAnotherProjectDoesNotStopThePublish() {
        long otherProjectId = createProject("Support");
        long appId = createStandaloneApp("Portal");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(otherProjectId, "Approve", CLOSED_SCHEMA);

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    "approve",
                    new AppNeeds.WorkflowNeed(
                        getProjectUuid(otherProjectId), projectWorkflow.getUuidAsString(), null, null)),
                Map.of(), Map.of(), Map.of()));

        projectWorkflowFacade.deleteWorkflow(projectWorkflow.getWorkflowId());

        publishProject();

        assertThat(appVersionService.hasAppVersions(appId)).isTrue();
    }

    @Test
    void testPublishReviewNamesAMissingAgent() {
        ProjectWorkflow agentWorkflow = addAgent(projectId, "Order helper");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        String agentUuid = agentWorkflow.getUuidAsString();
        long appId = createStandaloneApp("Portal");

        AgentNeed agentNeed = new AgentNeed(getProjectUuid(projectId), agentUuid, "Order helper");
        AppNeeds workflowNeeds = workflowNeeds(projectWorkflow);

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(workflowNeeds.workflows(), Map.of(), Map.of(), Map.of(), Map.of("helper", agentNeed)));

        projectWorkflowService.delete(
            projectId, getLastProjectVersion(projectId), agentWorkflow.getWorkflowId());

        String contentKey = getContentKey(appId, State.AGENT_MISSING);

        assertThat(contentKey).startsWith("app:%s:agent:%s:".formatted(getUuid(appId), agentUuid));
        assertThat(appPublishReviewFacade.review(projectId)).singleElement()
            .satisfies(appPublishReview -> {
                assertThat(appPublishReview.state()).isEqualTo(State.AGENT_MISSING);
                assertThat(appPublishReview.details()).isEqualTo(
                    "Agent 'helper' (Order helper) is not in the draft of the project");
            });
        assertThatPublishIsRefused(this::publishProject, AppErrorType.APP_AGENT_UNAVAILABLE, "(Order helper)");

        projectWorkflowFacade.deleteWorkflow(projectWorkflow.getWorkflowId());

        assertThat(appPublishReviewFacade.review(projectId)).extracting(AppPublishReviewDTO::state)
            .containsExactly(State.WORKFLOW_MISSING, State.AGENT_MISSING);
        assertThatPublishIsRefused(this::publishProject, AppErrorType.APP_WORKFLOW_UNAVAILABLE, "(Order helper)");
        assertThatPublishIsRefused(
            this::publishProject, AppErrorType.APP_WORKFLOW_UNAVAILABLE, projectWorkflow.getUuidAsString());

        publishProject(Set.of(contentKey, getContentKey(appId, State.WORKFLOW_MISSING)));

        AppVersion appVersion = getAppVersion(appId, 1);

        AppNeeds needs = appVersion.getNeeds();

        assertThat(needs.agents()).isEqualTo(Map.of("helper", agentNeed));
    }

    @Test
    void testAWorkflowThatIsNoAgentCountsAsAMissingAgent() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        long appId = createStandaloneApp("Portal");
        AgentNeed agentNeed = new AgentNeed(
            getProjectUuid(projectId), projectWorkflow.getUuidAsString(), "Approve");
        AppNeeds needs = new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), Map.of("helper", agentNeed));

        appService.updateNeeds(appId, needs);
        appService.acceptNeeds(appId);

        assertThat(appPublishReviewFacade.review(projectId)).extracting(AppPublishReviewDTO::state)
            .containsExactly(State.AGENT_MISSING);
    }

    @Test
    void testPublishReviewOfAnAgentOfAnotherProject() {
        long otherProjectId = createProject("Support");
        ProjectWorkflow agentWorkflow = addAgent(otherProjectId, "Order helper");
        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(
                    "helper",
                    new AgentNeed(getProjectUuid(otherProjectId), agentWorkflow.getUuidAsString(), null))));

        projectWorkflowService.delete(
            otherProjectId, getLastProjectVersion(otherProjectId), agentWorkflow.getWorkflowId());

        assertThat(appPublishReviewFacade.review(projectId)).extracting(AppPublishReviewDTO::state)
            .containsExactly(State.PUBLISHED);
    }

    @Test
    void testAnAddedAgentIsAnUnpublishedChangeAndANewLabelAloneIsNot() {
        long otherProjectId = createProject("Support");
        ProjectWorkflow agentWorkflow = addAgent(otherProjectId, "Order helper");
        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(appId, AppNeeds.empty());

        publishProject();

        assertThat(hasUnpublishedChanges()).isFalse();

        AppNeeds needs = new AppNeeds(
            Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of(
                "helper", new AgentNeed(getProjectUuid(otherProjectId), agentWorkflow.getUuidAsString(), null)));

        appDraftFacade.updateNeeds(appId, needs);

        assertThat(hasUnpublishedChanges()).isTrue();

        publishProject();

        assertThat(hasUnpublishedChanges()).isFalse();

        renameAgent(otherProjectId, agentWorkflow.getUuidAsString(), "Sales helper");

        appDraftFacade.updateNeeds(appId, AppNeeds.empty());
        appDraftFacade.updateNeeds(appId, needs);

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        AppNeeds acceptedNeeds = Objects.requireNonNull(appDraft.acceptedNeeds());

        assertThat(acceptedNeeds.agents()
            .get("helper")
            .label()).isEqualTo("Sales helper");
        assertThat(hasUnpublishedChanges()).isFalse();
    }

    @Test
    void testPublishingThroughTheServiceWritesVersions() {
        long appId = createAcceptedByteChefApp("Requests");

        projectService.publishProject(projectId, null, false);

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(SOURCE);

        editDraft(appId, "edited");

        assertErrorType(
            () -> projectService.publishProject(projectId, null, false), AppErrorType.APP_DRAFT_NOT_ACCEPTED);
    }

    @Test
    void testPublishingForThePublicApiTakesTheKeys() {
        long appId = createAcceptedByteChefApp("Requests");

        editDraft(appId, "edited");

        assertErrorType(
            () -> projectFacade.publishProjectWithDraftWorkflows(projectId, null, false),
            AppErrorType.APP_DRAFT_NOT_ACCEPTED);

        projectFacade.publishProjectWithDraftWorkflows(
            projectId, null, false, new ProjectPublishOptions(Set.of(outdatedKey(appId))));

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(SOURCE);
    }

    @Test
    void testUnchangedAppGetsAVersionWithItsOwnFileEveryTime() {
        long appId = createAcceptedByteChefApp("Requests");

        clearInvocations(appFileStorage);

        publishProject();
        publishProject();

        verify(appFileStorage, times(2)).storeSource(any());

        assertThat(getAppVersion(appId, 2)
            .getSourceHash()).isEqualTo(getAppVersion(appId, 1).getSourceHash());

        appFacade.deleteApp(appId);
        projectFacade.deleteProjectVersion(projectId, 1);

        assertThat(readSource(getAppVersion(appId, 2))).isEqualTo(SOURCE);
    }

    @Test
    void testFailedPublishDeletesTheStoredSource() {
        long appId = createAcceptedByteChefApp("Requests");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        clearInvocations(appFileStorage);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            publishProject();

            verify(appFileStorage, never()).deleteSource(any());

            transactionStatus.setRollbackOnly();
        });

        verify(appFileStorage).storeSource(any());
        verify(appFileStorage).deleteSource(any());

        assertThat(appVersionService.hasAppVersions(appId)).isFalse();
    }

    @Test
    void testPublishWaitsForAnAcceptAndPublishesWhatItAccepted() throws Exception {
        long appId = createAcceptedByteChefApp("Requests");

        editDraft(appId, "edited");

        runWhileWaiting(
            () -> acceptDraft(appId), this::publishProject,
            () -> assertThat(appVersionService.hasAppVersions(appId)).isFalse());

        AppVersion appVersion = getAppVersion(appId, 1);

        assertThat(readSource(appVersion)).isEqualTo("edited");
        assertThat(appVersion.getSourceHash()).isEqualTo(appService.getApp(appId)
            .getAcceptedSourceHash());
    }

    @Test
    void testAcceptWaitsForAPublishAndDoesNotChangeItsVersion() throws Exception {
        long appId = createAcceptedByteChefApp("Requests");

        editDraft(appId, "edited");

        runWhileWaiting(
            () -> publishProject(Set.of(outdatedKey(appId))), () -> acceptDraft(appId),
            () -> assertThat(hasUnpublishedChanges()).isFalse());

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(SOURCE);
        assertThat(appDraftFacade.getDraft(appId)
            .accepted()).isTrue();
        assertThat(hasUnpublishedChanges()).isTrue();
    }

    @Test
    void testAcceptAndAPublishThatWaitsForTheAppBothFinish() throws Exception {
        long appId = createAcceptedByteChefApp("Requests");

        editDraft(appId, "edited");

        runWithAWaitingTransaction(
            pausingAnswer -> doAnswer(pausingAnswer).when(appService)
                .acceptNeeds(appId),
            () -> acceptDraft(appId), this::publishProject);

        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo("edited");
    }

    @Test
    void testDeletingAProjectLocksItsAppsInTheOrderOfTheirIds() throws Exception {
        long firstAppId = createByteChefApp("Second name");
        long secondAppId = createByteChefApp("First name");

        runWhileWaiting(
            () -> appService.lockApp(firstAppId), () -> projectFacade.deleteProject(projectId),
            () -> jdbcTemplate.queryForObject(
                "SELECT id FROM app WHERE id = ? FOR UPDATE NOWAIT", Long.class, secondAppId));

        assertThat(appService.getAllProjectApps(projectId)).isEmpty();
    }

    @Test
    void testUnreadableAcceptedSourceStopsThePublishWithoutItsLocation() {
        createAcceptedByteChefApp("Requests");

        doThrow(new FileStorageException("secret-location"))
            .when(appFileStorage)
            .readSource(any());

        assertThatThrownBy(this::publishProject)
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'Requests'")
            .hasMessageNotContaining("secret-location");
    }

    @Test
    void testProjectPublishIsEnoughToPublish() {
        long appId = createAcceptedByteChefApp("Requests");

        when(permissionService.hasResourceScope(any(), anyString(), startsWith("APP_"))).thenReturn(false);
        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), anyString(), any()))
            .thenReturn(false);

        assertThat(appPublishReviewFacade.review(projectId)).hasSize(1);

        publishProject();

        assertThat(appVersionService.hasAppVersions(appId)).isTrue();

        when(permissionService.hasResourceScope(any(), eq("Project"), eq("PROJECT_PUBLISH"))).thenReturn(false);

        assertThatThrownBy(() -> appPublishReviewFacade.review(projectId)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testReviewOfAProjectTheCallerCannotReachIsNotFound() {
        createAcceptedByteChefApp("Requests");

        when(permissionService.getMyWorkspaceScopes(anyLong())).thenReturn(Set.of());

        assertErrorType(() -> appPublishReviewFacade.review(projectId), AppErrorType.APP_PROJECT_NOT_FOUND);
    }

    @Test
    void testAppChangeIsAnUnpublishedChangeOfTheProject() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();

        assertThat(hasUnpublishedChanges()).isFalse();

        editDraft(appId, "edited");

        assertThat(hasUnpublishedChanges()).isFalse();

        acceptDraft(appId);

        assertThat(hasUnpublishedChanges()).isTrue();

        publishProject();

        assertThat(hasUnpublishedChanges()).isFalse();
    }

    @Test
    void testDeployToDevelopmentIgnoresWhatNobodyAccepted() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();

        long newAppId = createByteChefApp("New");

        deployProject();

        editDraft(appId, "edited");
        deployProject();

        assertThat(readDeployedSource(appId, 1)).isEqualTo(SOURCE);

        publishProject(Set.of(outdatedKey(appId)));
        deployProject();

        assertThat(readDeployedSource(appId, 2)).isEqualTo(SOURCE);
        assertThat(appInstanceService.fetchAppInstance(newAppId, projectDeploymentId)).isEmpty();
    }

    @Test
    void testDeployToDevelopmentRefusesAcceptedChangesThatAreNotPublished() {
        long appId = createAcceptedByteChefApp("Requests");
        long standaloneAppId = createAcceptedStandaloneApp("Portal");

        publishProject();
        deployProject();

        editDraft(appId, "edited");
        acceptDraft(appId);

        assertUnpublishedChanges();

        publishProject();
        deployProject();

        appDraftFacade.setCommit(standaloneAppId, "main", FIRST_COMMIT);

        assertUnpublishedChanges();

        publishProject();
        deployProject();

        appDraftFacade.updateNeeds(standaloneAppId, connectionNeeds("deleteMessage"));

        assertUnpublishedChanges();

        publishProject();
        deployProject();

        appFacade.deleteApp(appId);

        assertUnpublishedChanges();

        publishProject();
        deployProject();
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testChangedSchemaIsAnUnpublishedChange(boolean inputSchemaChanged) {
        long otherProjectId = createProject("Support");
        long appId = createStandaloneApp("Portal");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(otherProjectId, "Approve", CLOSED_SCHEMA);

        UUID otherProjectUuid = getProjectUuid(otherProjectId);
        Map<String, Object> schema = Map.of("type", "object");
        Map<String, Object> changedSchema = Map.of("type", "object", "title", "Request");

        appDraftFacade.updateNeeds(
            appId, workflowNeeds(otherProjectUuid, projectWorkflow.getUuidAsString(), schema, schema));

        publishProject();
        deployProject();

        assertThat(hasUnpublishedChanges()).isFalse();

        saveUnacceptedNeeds(
            appId,
            workflowNeeds(
                otherProjectUuid, projectWorkflow.getUuidAsString(), inputSchemaChanged ? changedSchema : schema,
                inputSchemaChanged ? schema : changedSchema));

        assertThat(appDraftFacade.getDraft(appId)
            .accepted()).isTrue();
        assertThat(hasUnpublishedChanges()).isTrue();
        assertUnpublishedChanges();

        publishProject();
        deployProject();

        assertThat(hasUnpublishedChanges()).isFalse();
    }

    @Test
    void testDeletingAProjectVersionDeletesItsAppVersions() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        publishProject();

        long appInstanceId = insertAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);
        AppDeployment appDeployment = createAppDeployment(appInstanceId, appId, 1, AppDeploymentStatus.READY);

        createAppDeployment(appInstanceId, appId, 2, AppDeploymentStatus.READY);
        clearInvocations(appFileStorage);

        projectFacade.deleteProjectVersion(projectId, 1);

        assertThat(appVersionService.fetchAppVersion(appId, 1)).isEmpty();
        assertThat(appVersionService.fetchAppVersion(appId, 2)).isPresent();
        assertErrorType(
            () -> appDeploymentService.getAppDeployment(appDeployment.getId()),
            AppErrorType.APP_DEPLOYMENT_NOT_FOUND);

        verify(appFileStorage).deleteSource(any());
    }

    @ParameterizedTest
    @EnumSource(value = AppDeploymentStatus.class, names = {
        "QUEUED", "BUILDING", "READY"
    })
    void testDeletingAProjectVersionThatAnAppStillUsesIsRefused(AppDeploymentStatus status) {
        long appId = createAcceptedStandaloneApp("Portal");

        publishProject();

        long appInstanceId = insertAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.VERCEL);
        AppDeployment appDeployment = createAppDeployment(appInstanceId, appId, 1, status);

        if (status == AppDeploymentStatus.READY) {
            appInstanceService.updateCurrentAppDeployment(appInstanceId, appDeployment.getId());
        }

        assertThatPublishIsRefused(
            () -> projectFacade.deleteProjectVersion(projectId, 1), AppErrorType.APP_VERSION_IN_USE, "'Portal'");
        assertThat(appVersionService.fetchAppVersion(appId, 1)).isPresent();
    }

    @Test
    void testRemovedAppGoesWithItsLastVersion() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        publishProject();
        appFacade.deleteApp(appId);

        projectFacade.deleteProjectVersion(projectId, 1);

        assertThat(appService.fetchApp(appId)).isPresent();

        projectFacade.deleteProjectVersion(projectId, 2);

        assertThat(appService.fetchApp(appId)).isEmpty();
    }

    @Test
    void testRemovedAppWithAnInstanceStaysWithoutVersions() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        insertAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);
        appFacade.deleteApp(appId);

        projectFacade.deleteProjectVersion(projectId, 1);

        assertThat(appService.fetchApp(appId)).isPresent();
    }

    private void assertPublishedSourceIsMissing(long appId) {
        ByteChefAppPublishSourceDTO publishSource = byteChefAppPublishFacade.getPublishSource(appId);

        assertThat(publishSource.publishedProjectVersion()).isEqualTo(1);
        assertThat(publishSource.publishedSource()).isNull();
        assertThat(publishSource.publishedSourceMissing()).isTrue();
        assertThat(publishSource.publishedNeeds()).isEqualTo(AppNeeds.empty());
        assertThat(publishSource.acceptedSource()).isEqualTo(OTHER_SOURCE);
        assertThat(publishSource.contentKey()).isEqualTo(unreadKey(appId));
    }

    private void assertThatNoSourceIsAcknowledged() {
        assertThat(getAuditEvents(AppAuditEvent.APP_SOURCE_ACKNOWLEDGED)).isEmpty();
    }

    private void assertThatSourcesAreAcknowledged(long... appIds) {
        List<Map<String, Object>> expectedData = Arrays.stream(appIds)
            .mapToObj(
                appId -> Map.<String, Object>of(
                    "appId", String.valueOf(appId), "projectId", projectId, "sha256", getAcceptedSourceHash(appId)))
            .toList();

        assertThat(getAuditEvents(AppAuditEvent.APP_SOURCE_ACKNOWLEDGED))
            .allSatisfy(auditEvent -> assertThat(auditEvent.getPrincipal()).isEqualTo("admin@localhost.com"))
            .map(AuditEvent::getData)
            .containsExactlyInAnyOrderElementsOf(expectedData);
    }

    private void assertThatNothingIsPublished(long appId) {
        Project project = projectService.getProject(projectId);

        assertThat(project.getLastProjectVersion()).isEqualTo(1);
        assertThat(appVersionService.hasAppVersions(appId)).isFalse();
        assertThat(isSourceUnread(appId)).isTrue();
        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT source_read FROM app_accepted_source WHERE app_id = ? AND sha256 = ?", Boolean.class, appId,
                getAcceptedSourceHash(appId))).isFalse();
    }

    private static void assertThatPublishIsRefused(
        ThrowingCallable throwingCallable, AppErrorType appErrorType, String messagePart) {

        assertErrorType(throwingCallable, appErrorType);
        assertThatThrownBy(throwingCallable).isInstanceOf(ConflictException.class)
            .hasMessageContaining(messagePart);
    }

    private void assertUnpublishedChanges() {
        assertThatThrownBy(this::deployProject).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(configurationException.getErrorKey())
                .isEqualTo(ProjectDeploymentErrorType.UNPUBLISHED_CHANGES.getErrorKey()));
    }

    private AppDeployment createAppDeployment(
        long appInstanceId, long appId, int projectVersion, AppDeploymentStatus status) {

        AppVersion appVersion = getAppVersion(appId, projectVersion);

        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(status);

        return appDeploymentService.create(appDeployment);
    }

    private void denyAppManage(long appId) {
        when(
            permissionService.hasResourceScopeInEnvironment(
                eq(appId), eq("App"), eq("APP_MANAGE"), eq(Environment.DEVELOPMENT))).thenReturn(false);
    }

    private void deployProject() {
        DeployProjectResultDTO deployProjectResult = projectDeploymentFacade.deployProject(
            projectId, projectDeploymentId, List.of(), List.of(), Map.of());

        assertThat(deployProjectResult.written()).isTrue();

        projectDeploymentId = deployProjectResult.projectDeploymentId();
    }

    private String readDeployedSource(long appId, int expectedProjectVersion) {
        AppInstance appInstance = appInstanceService.fetchAppInstance(appId, projectDeploymentId)
            .orElseThrow();

        assertThat(appInstance.getProjectVersion()).isEqualTo(expectedProjectVersion);

        return readSource(getAppVersion(appId, expectedProjectVersion));
    }

    private boolean hasUnpublishedChanges() {
        return projectVersionWorkflowChangeFacade.hasUnpublishedChanges(projectService.getProject(projectId));
    }

    private boolean isNeedsAcceptedAfterSource() {
        List<AppPublishReviewDTO> appPublishReviews = appPublishReviewFacade.review(projectId);

        assertThat(appPublishReviews).hasSize(1);

        AppPublishReviewDTO appPublishReview = appPublishReviews.getFirst();

        return appPublishReview.needsAcceptedAfterSource();
    }

    private void publishProject(Set<String> acknowledgedContentKeys) {
        projectFacade.publishProject(projectId, null, false, new ProjectPublishOptions(acknowledgedContentKeys));
    }

    private void publishUnread(Set<String> acknowledgedUnreadKeys) {
        projectFacade.publishProject(
            projectId, null, false, new ProjectPublishOptions(Set.of(), acknowledgedUnreadKeys));
    }

    private void saveCodeProject(ProjectPublishOptions projectPublishOptions) {
        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);
        ProjectDefinition projectDefinition = mock(ProjectDefinition.class);

        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(projectId))
            .thenReturn(Optional.of(mock(ProjectCodeWorkflow.class)));
        when(projectDefinition.getName()).thenReturn("Billing");
        when(projectDefinition.getDescription()).thenReturn(Optional.empty());

        ProjectCodeWorkflowFacade projectCodeWorkflowFacade = new ProjectCodeWorkflowFacadeImpl(
            applicationProperties, mock(CacheManager.class), projectService, mock(ProjectWorkflowService.class),
            projectFacade, projectCodeWorkflowService, mock(CodeWorkflowContainerService.class),
            mock(CodeWorkflowFileStorage.class), mock(ProjectCodeWorkflowDraftFacade.class), mock(TagService.class),
            projectDeploymentFacade, projectDeploymentService, mock(ProjectDeploymentWorkflowService.class),
            mock(ComponentConnectionFacade.class), mock(WorkflowService.class), mock(ProjectOwnershipService.class),
            permissionService);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (MockedStatic<ProjectHandlerLoader> projectHandlerLoader = mockStatic(ProjectHandlerLoader.class)) {
            projectHandlerLoader.when(() -> ProjectHandlerLoader.loadProjectHandler(any(), any(), any(), any()))
                .thenReturn((ProjectHandler) () -> projectDefinition);

            transactionTemplate.executeWithoutResult(
                transactionStatus -> projectCodeWorkflowFacade.save(
                    workspaceId, new byte[0], Language.JAVASCRIPT, projectPublishOptions));
        }
    }

    private void updateWorkflow(ProjectWorkflow projectWorkflow, String definition) {
        String workflowId = projectWorkflow.getWorkflowId();

        projectWorkflowFacade.updateWorkflow(
            workflowId, definition, projectWorkflowFacade.getProjectWorkflow(workflowId)
                .getVersion());
    }

    private static AppNeeds workflowNeeds(
        UUID projectUuid, String workflowUuid, Map<String, Object> inputSchema, Map<String, Object> outputSchema) {

        return new AppNeeds(
            Map.of("approve", new AppNeeds.WorkflowNeed(projectUuid, workflowUuid, inputSchema, outputSchema)),
            Map.of(), Map.of(), Map.of());
    }
}
