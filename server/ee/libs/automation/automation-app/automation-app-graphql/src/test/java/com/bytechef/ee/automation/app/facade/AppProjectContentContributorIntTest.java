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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.git.GitWorkflowRepository.GitWorkflows;
import com.bytechef.atlas.configuration.repository.git.operations.GitWorkflowOperations.GitInfo;
import com.bytechef.automation.assetfile.file.storage.AssetFileFileStorage;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectVersionWorkflowChangeFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowSource;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.contributor.AppProjectContentContributor;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppCategoryDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.configuration.domain.ProjectGitConfiguration;
import com.bytechef.ee.automation.configuration.dto.ProjectPullResultDTO;
import com.bytechef.ee.automation.configuration.facade.ProjectGitFacade;
import com.bytechef.ee.platform.configuration.dto.GitConfigurationDTO;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.dto.WorkflowDTO;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppProjectContentContributorIntTest extends AbstractAppProjectIntTest {

    private static final String FILE_AGENT_UUID = "2b6a1c3d-58a4-4c1f-9a4d-1f1c2d3e4f51";
    private static final String BROKEN_TEXT = "broken-draft-text";

    @Autowired
    private AppProjectContentContributor appProjectContentContributor;

    @MockitoSpyBean
    private AssetFileFileStorage assetFileFileStorage;

    @Autowired
    private ProjectGitFacade projectGitFacade;

    @Autowired
    private ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade;

    @Test
    void testRestoreBringsBackSourceNeedsAndCommitAccepted() {
        long appId = createAcceptedByteChefApp("Requests");
        long standaloneAppId = createAcceptedStandaloneApp("Portal");

        appDraftFacade.setCommit(standaloneAppId, "main", FIRST_COMMIT);

        publishProject();

        editDraft(appId, OTHER_SOURCE);
        acceptDraft(appId);
        appDraftFacade.updateNeeds(standaloneAppId, connectionNeeds("deleteMessage"));
        appDraftFacade.setCommit(standaloneAppId, "release", SECOND_COMMIT);

        publishProject();

        editDraft(appId, "nobody accepted this");
        saveUnacceptedNeeds(standaloneAppId, connectionNeeds("sendMessage", "deleteMessage", "readMessage"));

        restoreProject(1);

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.accepted()).isTrue();
        assertThat(readDraft(appId)).isEqualTo(SOURCE);

        AppDraftDTO standaloneAppDraft = appDraftFacade.getDraft(standaloneAppId);

        assertThat(standaloneAppDraft.accepted()).isTrue();
        assertThat(standaloneAppDraft.needs()).isEqualTo(connectionNeeds("sendMessage"));
        assertThat(standaloneAppDraft.acceptedNeeds()).isEqualTo(connectionNeeds("sendMessage"));
        assertThat(standaloneAppDraft.gitRef()).isEqualTo("main");
        assertThat(standaloneAppDraft.gitCommitSha()).isEqualTo(FIRST_COMMIT);
        assertThat(standaloneAppDraft.acceptedGitCommitSha()).isEqualTo(FIRST_COMMIT);

        assertThat(publishProject()).isEqualTo(3);
        assertThat(readSource(getAppVersion(appId, 3))).isEqualTo(SOURCE);
        assertThat(getAppVersion(standaloneAppId, 3)
            .getGitCommitSha()).isEqualTo(FIRST_COMMIT);

        projectFacade.deleteProjectVersion(projectId, 1);

        assertThat(appDraftFacade.getDraft(appId)
            .accepted()).isTrue();
        assertThat(publishProject()).isEqualTo(4);
    }

    @Test
    void testRestoreRemovesAppsTheVersionDoesNotHave() {
        publishProject();

        long publishedAppId = createAcceptedByteChefApp("Published");

        publishProject();

        long unpublishedAppId = createByteChefApp("Unpublished");
        long unpublishedAppWithInstanceId = createStandaloneApp("Portal");

        insertAppInstance(unpublishedAppWithInstanceId, Environment.DEVELOPMENT, AppHostingTarget.VERCEL);

        restoreProject(1);

        assertThat(appService.getProjectApps(projectId)).isEmpty();
        assertThat(appService.fetchApp(unpublishedAppId)).isEmpty();

        for (long appId : List.of(publishedAppId, unpublishedAppWithInstanceId)) {
            App app = appService.getApp(appId);

            assertThat(app.isInDraft()).isFalse();
        }

        assertThat(readSource(getAppVersion(publishedAppId, 2))).isEqualTo(SOURCE);
    }

    @Test
    void testRestoreBringsBackARemovedApp() {
        long appId = createAcceptedByteChefApp("Requests");
        long takenAppId = createAcceptedByteChefApp("Orders");

        publishProject();

        appFacade.deleteApp(appId);
        appFacade.deleteApp(takenAppId);

        long newAppId = createAcceptedByteChefApp("Orders");

        publishProject();
        appFacade.updateApp(newAppId, "Other", null, null, null);
        restoreProject(1);

        assertThat(getDraftAppNames()).containsExactly("Orders", "Requests");
        assertThat(readDraft(appId)).isEqualTo(SOURCE);

        restoreProject(2);

        assertThat(getDraftAppNames()).containsExactly("Other");

        appFacade.updateApp(newAppId, "Orders", null, null, null);

        restoreProject(1);

        assertThat(getDraftAppNames()).containsExactly("Orders", "Requests");
    }

    @Test
    void testRemovedAppWhoseNameIsTakenComesBackUnderAnotherName() {
        long appId = createAcceptedByteChefApp("Orders");
        long otherAppId = createAcceptedByteChefApp("Requests");

        publishProject();

        appFacade.deleteApp(appId);
        appFacade.updateApp(otherAppId, "Orders", null, null, null);

        restoreProject(1);

        App app = appService.getApp(appId);

        assertThat(app.getName()).isEqualTo("Orders (2)");
        assertThat(app.isInDraft()).isTrue();
        assertThat(getDraftAppNames()).containsExactly("Orders", "Orders (2)");
    }

    @Test
    void testRestoreNeedsWorkflowEditOnly() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        appFacade.deleteApp(appId);

        when(permissionService.hasResourceScope(any(), anyString(), startsWith("APP_"))).thenReturn(false);
        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), startsWith("APP_"), any()))
            .thenReturn(false);

        restoreProject(1);

        assertThat(getDraftAppNames()).containsExactly("Requests");
    }

    @Test
    void testCountOfAppsLeavingTheDraftNeedsWhatRestoringNeeds() {
        createAcceptedByteChefApp("Requests");
        publishProject();
        createAcceptedByteChefApp("Orders");
        publishProject();
        createStandaloneApp("Portal");

        when(permissionService.getMyWorkspaceScopes(anyLong())).thenReturn(Set.of());
        when(permissionService.hasResourceScope(any(), anyString(), startsWith("APP_"))).thenReturn(false);

        assertThat(appPublishReviewFacade.countAppsLeavingDraft(projectId, 1)).isEqualTo(2);
        assertThat(appPublishReviewFacade.countAppsLeavingDraft(projectId, 2)).isEqualTo(1);

        restoreProject(1);

        assertThat(getDraftAppNames()).containsExactly("Requests");
        assertThat(appPublishReviewFacade.countAppsLeavingDraft(projectId, 1)).isZero();

        when(permissionService.hasResourceScope(any(), eq("Project"), eq("WORKFLOW_EDIT"))).thenReturn(false);

        assertThatThrownBy(() -> appPublishReviewFacade.countAppsLeavingDraft(projectId, 1))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> restoreProject(1)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testRestoreLeavesNoUnpublishedChange() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        editDraft(appId, OTHER_SOURCE);
        acceptDraft(appId);

        assertThat(hasUnpublishedChanges()).isTrue();

        restoreProject(1);

        assertThat(hasUnpublishedChanges()).isFalse();
    }

    @Test
    void testRestoredPublishedSourceIsRead() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        saveSource(appId, OTHER_SOURCE);

        assertThat(isSourceUnread(appId)).isTrue();

        jdbcTemplate.update("UPDATE app_accepted_source SET source_read = FALSE WHERE app_id = ?", appId);

        restoreProject(1);

        assertThat(readDraft(appId)).isEqualTo(SOURCE);
        assertThat(isSourceUnread(appId)).isFalse();
    }

    @Test
    void testRestoredSourceNobodyReadIsUnread() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        editDraft(appId, "a person wrote this");
        acceptDraft(appId);
        publishProject();

        jdbcTemplate.update("UPDATE app_accepted_source SET source_read = FALSE WHERE app_id = ?", appId);

        assertThat(isSourceUnread(appId)).isFalse();

        restoreProject(1);

        assertThat(readDraft(appId)).isEqualTo(SOURCE);
        assertThat(isSourceUnread(appId)).isTrue();
    }

    @Test
    void testRemovedAppKeepsUnread() {
        long appId = createAcceptedByteChefApp("Requests");
        String uuid = getUuid(appId);

        publishProject();
        saveSource(appId, OTHER_SOURCE);
        appFacade.deleteApp(appId);

        assertThat(isSourceUnread(appId)).isTrue();

        importContent(appFiles("Requests", appJson(UUID.fromString(uuid), "Requests"), OTHER_SOURCE));
        acceptDraft(appId);

        assertThat(getAcceptedSourceHash(appId)).isNotNull();
        assertThat(isSourceUnread(appId)).isTrue();
    }

    @Test
    void testImportOfTheAcceptedSourceKeepsUnread() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        String acceptedSourceHash = getAcceptedSourceHash(appId);

        editDraft(appId, "edited");
        importContent(appFiles("Requests", appJson(UUID.fromString(getUuid(appId)), "Requests"), OTHER_SOURCE));

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.sourceAccepted()).isTrue();
        assertThat(appDraft.acceptedSourceSha256()).isEqualTo(acceptedSourceHash);
        assertThat(appDraft.sourceUnread()).isTrue();
    }

    @Test
    void testDuplicateDoesNotAcceptUnreadSource() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        ProjectDTO duplicatedProject = projectFacade.duplicateProject(projectId);

        App duplicatedApp = getDraftApp(Objects.requireNonNull(duplicatedProject.id()));

        assertThat(readDraft(duplicatedApp.getId())).isEqualTo(OTHER_SOURCE);
        assertThat(duplicatedApp.getAcceptedSourceHash()).isNull();
        assertThat(isSourceUnread(appId)).isTrue();
    }

    @Test
    void testSaveSourceRequiresAssetFileEdit() {
        long appId = createAcceptedByteChefApp("Requests");
        String acceptedSourceHash = getAcceptedSourceHash(appId);

        when(permissionService.hasResourceScope(any(), anyString(), eq("ASSET_FILE_EDIT"))).thenReturn(false);

        assertThatThrownBy(() -> saveSource(appId, OTHER_SOURCE)).isInstanceOf(AccessDeniedException.class);

        assertThat(readDraft(appId)).isEqualTo(SOURCE);
        assertThat(getAcceptedSourceHash(appId)).isEqualTo(acceptedSourceHash);
        assertThat(isSourceUnread(appId)).isFalse();
    }

    @Test
    void testDuplicateIsANewAppNobodyAccepted() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        long appId = createByteChefApp("Requests");

        appFacade.updateApp(appId, null, null, new AppCategoryDTO(null, "Sales"), true);
        appDraftFacade.updateNeeds(appId, workflowNeeds(projectWorkflow));
        acceptDraft(appId);

        ProjectDTO duplicatedProject = projectFacade.duplicateProject(projectId);

        long duplicatedProjectId = Objects.requireNonNull(duplicatedProject.id());

        App app = appService.getApp(appId);
        App duplicatedApp = getDraftApp(duplicatedProjectId);

        assertThat(duplicatedApp.getName()).isEqualTo("Requests");
        assertThat(duplicatedApp.getDescription()).isEqualTo("Requests description");
        assertThat(duplicatedApp.getCategoryId()).isEqualTo(app.getCategoryId());
        assertThat(duplicatedApp.isPortalDiscoverable()).isFalse();
        assertThat(duplicatedApp.getUuid()).isNotEqualTo(app.getUuid());
        assertThat(duplicatedApp.getSourceAssetFileId()).isNotEqualTo(app.getSourceAssetFileId());
        assertThat(duplicatedApp.getAcceptedNeeds()).isNull();
        assertThat(duplicatedApp.getAcceptedSourceHash()).isNull();
        assertThat(readDraft(duplicatedApp.getId())).isEqualTo(SOURCE);

        WorkflowNeed duplicatedWorkflowNeed = getWorkflowNeed(duplicatedApp);

        assertThat(duplicatedWorkflowNeed.projectUuid()).isEqualTo(getProjectUuid(duplicatedProjectId));
        assertThat(duplicatedWorkflowNeed.workflowUuid()).isEqualTo(getWorkflowUuid(duplicatedProjectId))
            .isNotEqualTo(projectWorkflow.getUuidAsString());
    }

    @Test
    void testExportAndImportRoundTrip() throws IOException {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        long appId = createByteChefApp("Requests / Approvals");
        long standaloneAppId = createAcceptedStandaloneApp("Portal");

        appDraftFacade.updateNeeds(appId, workflowNeeds(projectWorkflow));
        acceptDraft(appId);
        appDraftFacade.setCommit(standaloneAppId, "main", FIRST_COMMIT);

        long appInstanceId = insertAppInstance(standaloneAppId, Environment.DEVELOPMENT, AppHostingTarget.VERCEL);

        jdbcTemplate.update(
            "UPDATE app_instance SET url = 'https://portal.example.com', secret_key_hash = ? WHERE id = ?",
            "f".repeat(64), appInstanceId);

        byte[] projectData = projectFacade.exportProject(projectId, null);

        Map<String, String> files = unzip(projectData);

        assertThat(files.keySet()
            .stream()
            .filter(path -> path.startsWith("apps/")))
                .containsExactlyInAnyOrder(
                    "apps/Requests _ Approvals/app.json", "apps/Requests _ Approvals/App.tsx",
                    "apps/Portal/app.json");
        assertThat(files.get("apps/Requests _ Approvals/App.tsx")).isEqualTo(SOURCE);

        Map<String, ?> appFile = JsonUtils.readMap(files.get("apps/Portal/app.json"));

        assertThat(appFile.get("exportVersion")).isEqualTo(1);
        assertThat(appFile.get("uuid")).isEqualTo(getUuid(standaloneAppId));

        String secretKeyHash = jdbcTemplate.queryForObject(
            "SELECT secret_key_hash FROM app_instance WHERE id = ?", String.class, appInstanceId);

        for (Map.Entry<String, String> entry : files.entrySet()) {
            if (entry.getKey()
                .startsWith("apps/")) {

                assertThat(entry.getValue()).doesNotContain(
                    "portal.example.com", String.valueOf(secretKeyHash), "connectionId", "dataTableId",
                    "projectDeployment");
            }
        }

        long importedProjectId = projectFacade.importProject(projectData, workspaceId);

        List<App> importedApps = appService.getProjectApps(importedProjectId);

        assertThat(importedApps).extracting(App::getName)
            .containsExactly("Portal", "Requests / Approvals");
        assertThat(importedApps).extracting(App::getUuid)
            .containsExactly(getUuid(standaloneAppId), getUuid(appId));
        assertThat(importedApps).extracting(App::getKind)
            .containsExactly(AppKind.STANDALONE, AppKind.BYTECHEF);
        assertThat(importedApps).allSatisfy(importedApp -> {
            assertThat(importedApp.getAcceptedNeeds()).isNull();
            assertThat(importedApp.getAcceptedSourceHash()).isNull();
            assertThat(importedApp.getGitCommitSha()).isNull();
            assertThat(importedApp.getOwnerUserId()).isEqualTo(USER_ID);
        });

        App importedStandaloneApp = importedApps.getFirst();
        App importedApp = importedApps.getLast();

        assertThat(importedStandaloneApp.getNeeds()).isEqualTo(connectionNeeds("sendMessage"));
        assertThat(readDraft(importedApp.getId())).isEqualTo(SOURCE);

        WorkflowNeed importedWorkflowNeed = getWorkflowNeed(importedApp);

        assertThat(importedWorkflowNeed.projectUuid()).isEqualTo(getProjectUuid(importedProjectId));
        assertThat(importedWorkflowNeed.workflowUuid()).isEqualTo(getWorkflowUuid(importedProjectId));
    }

    @Test
    void testExportAndImportKeepTheTableNeedOfAStandaloneApp() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        long appId = createStandaloneApp("Portal");

        TableNeed tableNeed = new TableNeed(
            "Requests", Map.of("title", ColumnType.STRING, "customer", ColumnType.LINK),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null, List.of("title"), Map.of(),
            Map.of("customer", new LinkNeed("Customers", Map.of("name", ColumnType.STRING), "name")));

        AppNeeds connectionNeeds = connectionNeeds("sendMessage");
        AppNeeds workflowNeeds = workflowNeeds(projectWorkflow);

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                workflowNeeds.workflows(), Map.of("requests", tableNeed), connectionNeeds.connections(), Map.of()));

        TableNeed storedNeed = appDraft.needs()
            .tables()
            .get("requests");

        long importedProjectId = projectFacade.importProject(projectFacade.exportProject(projectId, null), workspaceId);

        List<App> importedApps = appService.getProjectApps(importedProjectId);

        assertThat(importedApps).hasSize(1);

        App importedApp = importedApps.getFirst();

        AppNeeds importedNeeds = Objects.requireNonNull(importedApp.getNeeds());

        TableNeed importedNeed = importedNeeds.tables()
            .get("requests");

        assertThat(importedApp.getKind()).isEqualTo(AppKind.STANDALONE);
        assertThat(importedApp.getAcceptedNeeds()).isNull();
        assertThat(importedNeed).isEqualTo(storedNeed);
        assertThat(AppNeedRules.hash(importedNeed)).isEqualTo(AppNeedRules.hash(storedNeed));
        assertThat(importedNeeds.connections()).isEqualTo(connectionNeeds.connections());
        assertThat(importedNeeds.workflows()).containsOnlyKeys("approve");
    }

    @ParameterizedTest
    @EnumSource(AppKind.class)
    void testExportAndImportKeepAFileColumn(AppKind appKind) {
        long appId = appKind == AppKind.BYTECHEF ? createByteChefApp("Requests") : createStandaloneApp("Requests");

        AppNeeds needs = new AppNeeds(
            Map.of(),
            Map.of(
                "requests",
                new TableNeed(
                    "requests", Map.of("title", ColumnType.STRING, "photo", ColumnType.FILE),
                    Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null, List.of("photo"),
                    Map.of())),
            Map.of(), Map.of());

        saveUnacceptedNeeds(appId, needs);
        acceptDraft(appId);

        App app = appService.getApp(appId);

        assertThat(app.getAcceptedNeeds()).isEqualTo(needs);

        long importedProjectId = projectFacade.importProject(projectFacade.exportProject(projectId, null), workspaceId);

        App importedApp = getDraftApp(importedProjectId);

        assertThat(importedApp.getKind()).isEqualTo(appKind);
        assertThat(importedApp.getNeeds()).isEqualTo(needs);
        assertThat(importedApp.getAcceptedNeeds()).isNull();
    }

    @Test
    void testExportOfAPublishedVersionHoldsWhatThatVersionHolds() throws IOException {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        editDraft(appId, OTHER_SOURCE);
        appFacade.deleteApp(appId);
        createByteChefApp("New");

        Map<String, String> files = unzip(projectFacade.exportProject(projectId, 1));

        assertThat(files).containsEntry("apps/Requests/App.tsx", SOURCE)
            .doesNotContainKey("apps/New/app.json");
    }

    @Test
    void testAppsWhoseDirectoriesCollideAreExportedApart() throws IOException {
        createByteChefApp("a/b");
        createByteChefApp("A:B");
        createByteChefApp("..");

        Map<String, String> files = unzip(projectFacade.exportProject(projectId, null));

        assertThat(files.keySet()
            .stream()
            .filter(path -> path.startsWith("apps/"))
            .map(path -> path.split("/")[1])
            .distinct()
            .toList()).hasSize(3)
                .doesNotContain("..");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "apps/../app.json", "apps/x/../app.json", "apps/./app.json", "apps//app.json", "apps/x\\y/app.json",
        "apps/x/..", "apps/x\u0000/app.json"
    })
    void testImportRefusesPathTricks(String path) {
        Map<String, byte[]> files = new LinkedHashMap<>(appFiles("Good", appJson(UUID.randomUUID(), "Good"), SOURCE));

        files.put(path, toBytes(appJson(UUID.randomUUID(), "Bad")));

        assertErrorType(() -> importContent(files), AppErrorType.APP_FILE_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "2", "0", "null", "\"1\"", "{}"
    })
    void testImportRefusesAnUnknownExportVersion(String exportVersion) {
        String json = appJson(UUID.randomUUID(), "Requests")
            .replace("\"exportVersion\": 1", "\"exportVersion\": " + exportVersion);

        assertThatThrownBy(() -> importContent(appFiles("Requests", json, SOURCE)))
            .hasMessageContaining("exportVersion");
        assertErrorType(() -> importContent(appFiles("Requests", json, SOURCE)), AppErrorType.APP_FILE_INVALID);
    }

    @Test
    void testImportRefusesInvalidFiles() {
        UUID uuid = UUID.randomUUID();
        String json = appJson(uuid, "Requests");

        for (String invalidJson : List.of(
            "not json", "[]", "null", json.replace(uuid.toString(), "not-a-uuid"),
            json.replace("\"BYTECHEF\"", "\"OTHER\""), json.replace("\"Requests\"", "\" \""),
            json.replace("\"needs\": {}", "\"needs\": {\"workflows\": {\"approve\": null}}"),
            json.replace("\"needs\": {}", "\"needs\": {\"tables\": {\"stock\": {\"tableName\": null}}}"),
            json.replace("\"needs\": {}", "\"needs\": []"))) {

            assertErrorType(
                () -> importContent(appFiles("Requests", invalidJson, SOURCE)), AppErrorType.APP_FILE_INVALID);
        }

        assertErrorType(
            () -> importContent(
                appFiles(
                    "Requests",
                    json.replace(
                        "\"needs\": {}",
                        "\"needs\": {\"apiCollections\": {\"orders\": {\"name\": \"Orders\"}}}"),
                    SOURCE)),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> importContent(Map.of("apps/Requests/App.tsx", toBytes(SOURCE))), AppErrorType.APP_FILE_INVALID);
        assertErrorType(
            () -> importContent(appFiles("Portal", json.replace("\"BYTECHEF\"", "\"STANDALONE\""), SOURCE)),
            AppErrorType.APP_FILE_INVALID);

        Map<String, byte[]> filesWithTheSameUuid = new LinkedHashMap<>(appFiles("First", json, SOURCE));

        filesWithTheSameUuid.putAll(appFiles("Second", json, SOURCE));

        assertErrorType(() -> importContent(filesWithTheSameUuid), AppErrorType.APP_FILE_INVALID);
        assertThat(appService.getAllProjectApps(projectId)).isEmpty();
    }

    @Test
    void testImportLimitsSizes() {
        String json = appJson(UUID.randomUUID(), "Requests");

        assertErrorType(
            () -> importContent(appFiles("Requests", json, "x".repeat(262145))), AppErrorType.SOURCE_TOO_LARGE);
        assertErrorType(
            () -> importContent(appFiles("Requests", json + " ".repeat(262145), SOURCE)),
            AppErrorType.APP_FILE_INVALID);
        assertErrorType(
            () -> importContent(
                Map.of(
                    "apps/Requests/app.json", toBytes(json), "apps/Requests/App.tsx", new byte[] {
                        (byte) 0xC3, 0x28
                    })),
            AppErrorType.SOURCE_INVALID);

        importContent(appFiles("Requests", json, "x".repeat(262144)));

        assertThat(getDraftAppNames()).containsExactly("Requests");
    }

    @Test
    void testImportedAppWhoseNameIsTakenGetsANumber() {
        createByteChefApp("Requests");

        Map<String, byte[]> files = new LinkedHashMap<>(
            appFiles("Requests", appJson(UUID.randomUUID(), "Requests"), SOURCE));

        files.putAll(appFiles("Requests copy", appJson(UUID.randomUUID(), "Requests"), SOURCE));

        importContent(files);

        assertThat(getDraftAppNames()).containsExactly("Requests", "Requests (2)", "Requests (3)");

        importContent(files);

        assertThat(getDraftAppNames()).containsExactly("Requests", "Requests (2)", "Requests (3)");
    }

    @Test
    void testImportBringsBackARemovedAppNotAccepted() {
        long appId = createAcceptedByteChefApp("Requests");
        String uuid = getUuid(appId);

        publishProject();
        appFacade.deleteApp(appId);
        clearInvocations(appFileStorage);

        importContent(appFiles("Requests", appJson(UUID.fromString(uuid), "Requests"), SOURCE));

        App app = appService.getApp(appId);

        assertThat(app.isInDraft()).isTrue();
        assertThat(app.getAcceptedNeeds()).isNull();
        assertThat(app.getAcceptedSourceFile()).isNull();
        assertThat(appDraftFacade.getDraft(appId)
            .accepted()).isFalse();
        assertThat(appProjectContentContributor.isProjectContentPublishable(projectId)).isTrue();

        verify(appFileStorage).deleteSource(any());

        assertThat(hasUnpublishedChanges()).isTrue();

        publishProject();

        assertThat(appVersionService.fetchAppVersion(appId, 2)).isEmpty();
        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(SOURCE);
    }

    @Test
    void testReturningAndRestoringAnAppAreAudited() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();
        appFacade.deleteApp(appId);
        restoreProject(1);

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_RETURNED, appId, Map.of("name", "Requests", "projectId", projectId));
        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_DRAFT_RESTORED, appId, Map.of("projectId", projectId, "projectVersion", 1));

        appFacade.deleteApp(appId);
        clearInvocations(appAuditPublisher);

        importContent(appFiles("Requests", appJson(UUID.fromString(getUuid(appId)), "Orders"), SOURCE));

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_RETURNED, appId, Map.of("name", "Orders", "projectId", projectId));
        verify(appAuditPublisher, never()).publish(eq(AppAuditEvent.APP_DRAFT_RESTORED), anyLong(), any());
    }

    @Test
    void testImportLimitsTheNumberOfApps() {
        String json = appJson(UUID.randomUUID(), "Requests");
        Map<String, byte[]> files = new LinkedHashMap<>();

        for (int number = 1; number <= 500; number++) {
            files.putAll(appFiles("App %d".formatted(number), json, null));
        }

        assertThatThrownBy(() -> importContent(files)).hasMessageContaining("uuid of another app");

        files.putAll(appFiles("App 501", json, null));

        assertThatThrownBy(() -> importContent(files)).hasMessageContaining("at most 500 apps, not 501");
        assertErrorType(() -> importContent(files), AppErrorType.APP_FILE_INVALID);
        assertThat(appService.getAllProjectApps(projectId)).isEmpty();
    }

    @Test
    void testImportReadsTheAppsOfTheProjectOnce() {
        createByteChefApp("Requests");
        clearInvocations(appService);

        importContent(numberedAppFiles(5));

        verify(appService).getProjectApps(projectId);
    }

    @Test
    void testPullMatchesByUuidAndDoesNotPublishAChangedApp() {
        long appId = createAcceptedByteChefApp("Requests");
        String uuid = getUuid(appId);

        ProjectPullResultDTO blockedResult = pull(
            appFiles("Approvals", appJson(UUID.fromString(uuid), "Approvals"), OTHER_SOURCE));

        assertThat(blockedResult.published()).isFalse();
        assertThat(blockedResult.publishBlockers())
            .containsExactly("App 'Approvals': The source changed since the app was accepted");
        assertThat(getDraftAppNames()).containsExactly("Approvals");

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.accepted()).isFalse();
        assertThat(readDraft(appId)).isEqualTo(OTHER_SOURCE);
        assertThat(getDraftProjectVersion()).isEqualTo(1);

        App app = appService.getApp(appId);

        assertThat(app.getAcceptedSourceHash()).isNotNull();

        acceptDraft(appId);

        ProjectPullResultDTO publishedResult = pull(
            appFiles("Approvals", appJson(UUID.fromString(uuid), "Approvals"), OTHER_SOURCE));

        assertThat(publishedResult.published()).isTrue();
        assertThat(getDraftProjectVersion()).isEqualTo(2);
        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(OTHER_SOURCE);
    }

    @Test
    void testPullDoesNotPublishUnreadSource() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        ProjectPullResultDTO projectPullResult = pull(
            appFiles("Requests", appJson(UUID.fromString(getUuid(appId)), "Requests"), OTHER_SOURCE));

        assertThat(projectPullResult.published()).isFalse();
        assertThat(projectPullResult.publishBlockers()).singleElement()
            .satisfies(publishBlocker -> assertThat(publishBlocker)
                .startsWith("App 'Requests': Nobody has read the accepted source")
                .contains("from Studio or the chat")
                .doesNotContain("which you do not have"));
        assertThat(appDraftFacade.getDraft(appId)
            .accepted()).isTrue();
        assertThat(isSourceUnread(appId)).isTrue();
        assertThat(getDraftProjectVersion()).isEqualTo(1);
        assertThat(appVersionService.hasAppVersions(appId)).isFalse();

        when(
            permissionService.hasResourceScopeInEnvironment(
                eq(appId), eq("App"), eq("APP_MANAGE"), eq(Environment.DEVELOPMENT))).thenReturn(false);

        assertThat(appProjectContentContributor.getProjectContentPublishBlockers(projectId)).singleElement()
            .asString()
            .contains("which you do not have for: 'Requests'");
    }

    @Test
    void testPullOfTheAcceptedContentKeepsTheAcceptance() {
        long appId = createAcceptedByteChefApp("Requests");
        long standaloneAppId = createAcceptedStandaloneApp("Portal");

        Map<String, byte[]> files = appProjectContentContributor.exportProjectContent(projectId, 1);

        editDraft(appId, "nobody accepted this");
        saveUnacceptedNeeds(standaloneAppId, connectionNeeds("sendMessage", "deleteMessage"));

        pull(files);

        assertThat(appDraftFacade.getDraft(appId)
            .accepted()).isTrue();
        assertThat(appDraftFacade.getDraft(standaloneAppId)
            .accepted()).isTrue();
        assertThat(getDraftProjectVersion()).isEqualTo(2);
        assertThat(appVersionService.getProjectAppVersions(projectId, 1)).hasSize(2);
    }

    @Test
    void testPullAndAWaitingPublishBothFinish() throws Exception {
        long appId = createAcceptedByteChefApp("Requests");

        editDraft(appId, "edited");

        ProjectPublishOptions projectPublishOptions = new ProjectPublishOptions(Set.of(outdatedKey(appId)));

        stubPull(
            appFiles("Requests", appJson(UUID.fromString(getUuid(appId)), "Requests"), OTHER_SOURCE), "Pulled");

        runWithAWaitingTransaction(
            pausingAnswer -> doAnswer(pausingAnswer).when(appService)
                .fetchApp(anyLong(), anyString()),
            () -> projectGitFacade.pullProjectFromGit(projectId),
            () -> projectFacade.publishProject(projectId, null, false, projectPublishOptions));

        assertThat(getDraftProjectVersion()).isEqualTo(2);
        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(SOURCE);
        assertThat(readDraft(appId)).isEqualTo(OTHER_SOURCE);
        assertThat(getDraftWorkflowLabels()).containsExactly("Pulled");
    }

    @Test
    void testPublishAndAWaitingPullBothFinish() throws Exception {
        long appId = createAcceptedByteChefApp("Requests");

        stubPull(
            appFiles("Requests", appJson(UUID.fromString(getUuid(appId)), "Requests"), OTHER_SOURCE), "Pulled");

        runWithAWaitingTransaction(
            pausingAnswer -> doAnswer(pausingAnswer).when(appFileStorage)
                .storeSource(any()),
            () -> publishAcknowledged(appId), () -> projectGitFacade.pullProjectFromGit(projectId));

        assertThat(getDraftProjectVersion()).isEqualTo(2);
        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(SOURCE);
        assertThat(readDraft(appId)).isEqualTo(OTHER_SOURCE);
    }

    @Test
    void testPullAndAWaitingDeleteAppBothFinish() throws Exception {
        long appId = createAcceptedByteChefApp("Requests");

        stubPull(
            appFiles("Requests", appJson(UUID.fromString(getUuid(appId)), "Requests"), OTHER_SOURCE), "Pulled");

        runWithAWaitingTransaction(
            pausingAnswer -> doAnswer(pausingAnswer).when(appService)
                .fetchApp(anyLong(), anyString()),
            () -> projectGitFacade.pullProjectFromGit(projectId), () -> appFacade.deleteApp(appId));

        assertThat(getDraftAppNames()).isEmpty();
        assertThat(getDraftWorkflowLabels()).containsExactly("Pulled");
    }

    @Test
    void testDeleteAppAndAWaitingPullBothFinish() throws Exception {
        long appId = createAcceptedByteChefApp("Requests");

        stubPull(
            appFiles("Requests", appJson(UUID.fromString(getUuid(appId)), "Requests"), OTHER_SOURCE), "Pulled");

        runWithAWaitingTransaction(
            pausingAnswer -> doAnswer(pausingAnswer).when(appService)
                .delete(appId),
            () -> appFacade.deleteApp(appId), () -> projectGitFacade.pullProjectFromGit(projectId));

        assertThat(getDraftAppNames()).containsExactly("Requests");
        assertThat(appService.fetchApp(appId)).isEmpty();
    }

    @Test
    void testPulledNeedsAreNotAccepted() {
        long appId = createAcceptedStandaloneApp("Portal");

        appDraftFacade.setCommit(appId, "main", FIRST_COMMIT);

        Map<String, byte[]> files = appProjectContentContributor.exportProjectContent(projectId, 1);

        String json = new String(files.get("apps/Portal/app.json"), StandardCharsets.UTF_8);

        pull(Map.of("apps/Portal/app.json", toBytes(json.replace("sendMessage", "deleteMessage"))));

        App app = appService.getApp(appId);

        assertThat(app.getNeeds()).isEqualTo(connectionNeeds("deleteMessage"));
        assertThat(app.getAcceptedNeeds()).isEqualTo(connectionNeeds("sendMessage"));
        assertThat(app.getAcceptedGitCommitSha()).isEqualTo(FIRST_COMMIT);
        assertThat(getDraftProjectVersion()).isEqualTo(1);
    }

    @Test
    void testPulledNewAppIsLeftOutOfThePublishedVersion() {
        long appId = createAcceptedByteChefApp("Requests");

        pull(appFiles("New", appJson(UUID.randomUUID(), "New"), SOURCE));

        assertThat(getDraftAppNames()).containsExactly("New", "Requests");
        assertThat(getDraftProjectVersion()).isEqualTo(2);
        assertThat(appVersionService.getProjectAppVersions(projectId, 1)).singleElement()
            .satisfies(appVersion -> assertThat(appVersion.getAppId()).isEqualTo(appId));
    }

    @Test
    void testPullOfAnAppWithoutItsWorkflowDoesNotPublish() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        long appId = createByteChefApp("Requests");

        appDraftFacade.updateNeeds(appId, workflowNeeds(projectWorkflow));
        acceptDraft(appId);

        Map<String, byte[]> files = appProjectContentContributor.exportProjectContent(projectId, 1);

        projectWorkflowFacade.deleteWorkflow(projectWorkflow.getWorkflowId());

        pull(files);

        assertThat(getDraftProjectVersion()).isEqualTo(1);
    }

    @Test
    void testPushHoldsThePublishedCopyOfAChangedApp() {
        long appId = createAcceptedByteChefApp("Requests");

        createByteChefApp("New");
        editDraft(appId, OTHER_SOURCE);

        assertThat(readContent(1, "apps/Requests/App.tsx")).isEqualTo(OTHER_SOURCE);

        Map<String, byte[]> pushedFiles = publishWithGit(
            new ProjectPublishOptions(Set.of(outdatedKey(appId))));

        assertThat(new String(pushedFiles.get("apps/Requests/App.tsx"), StandardCharsets.UTF_8)).isEqualTo(SOURCE);
        assertThat(pushedFiles).containsKey("apps/New/app.json");
    }

    @ParameterizedTest
    @EnumSource(BrokenDraft.class)
    void testBrokenDraftDoesNotStopAPublishWithGit(BrokenDraft brokenDraft, CapturedOutput capturedOutput) {
        long appId = createAcceptedByteChefApp("Requests");
        long brokenAppId = createByteChefApp("New");

        breakDraft(brokenAppId, brokenDraft);

        Map<String, byte[]> pushedFiles = publishWithGit(ProjectPublishOptions.DEFAULT);

        assertThat(pushedFiles).containsOnlyKeys(
            "apps/New/app.json", "apps/Requests/App.tsx", "apps/Requests/app.json");
        assertThat(readSource(getAppVersion(appId, 1))).isEqualTo(SOURCE);
        assertThat(capturedOutput.getOut())
            .contains("The source draft of app %d is left out".formatted(brokenAppId))
            .doesNotContain(BROKEN_TEXT);

        pull(pushedFiles);

        assertThat(getDraftAppNames()).containsExactly("New", "Requests");
        assertThat(getDraftProjectVersion()).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(BrokenDraft.class)
    void testBrokenDraftOfAnAcceptedAppStopsAnExportAndADuplicate(BrokenDraft brokenDraft) {
        long appId = createAcceptedByteChefApp("Requests");

        breakDraft(appId, brokenDraft);

        assertThatCarryingFails(brokenDraft.appErrorType);
    }

    @Test
    void testBrokenDraftOfAPublishedAppWithoutAnAcceptanceStopsAnExportAndADuplicate() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();

        appFacade.deleteApp(appId);
        importContent(appFiles("Requests", appJson(UUID.fromString(getUuid(appId)), "Requests"), SOURCE));

        assertThat(appService.getApp(appId)
            .getAcceptedNeeds()).isNull();

        breakDraft(appId, BrokenDraft.MISSING_FILE);

        assertThatCarryingFails(AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testDeletedDraftOfAnAcceptedAppStopsAnExportAndADuplicate() {
        long appId = createAcceptedByteChefApp("Requests");

        App app = appService.getApp(appId);

        assetFileFacade.delete(app.getSourceAssetFileId());

        assertThat(appService.getApp(appId)
            .getSourceAssetFileId()).isNull();
        assertThatCarryingFails(AppErrorType.SOURCE_FILE_NOT_FOUND);
        assertThatThrownBy(() -> projectFacade.exportProject(projectId, null)).hasMessageContaining("'Requests'");
    }

    @Test
    void testAppThatCameBackWithoutASourceDoesNotStopAPublishWithGit() {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();

        App app = appService.getApp(appId);

        appFacade.deleteApp(appId);
        assetFileFacade.delete(app.getSourceAssetFileId());
        importContent(appFiles("Requests", appJson(UUID.fromString(getUuid(appId)), "Requests"), null));

        App returnedApp = appService.getApp(appId);

        assertThat(returnedApp.isInDraft()).isTrue();
        assertThat(returnedApp.getSourceAssetFileId()).isNull();

        Map<String, byte[]> pushedFiles = publishWithGit(ProjectPublishOptions.DEFAULT);

        assertThat(pushedFiles).containsOnlyKeys("apps/Requests/app.json");
    }

    @ParameterizedTest
    @EnumSource(BrokenDraft.class)
    void testBrokenDraftDoesNotStopAnExportOrADuplicate(BrokenDraft brokenDraft) throws IOException {
        long appId = createByteChefApp("Requests");

        breakDraft(appId, brokenDraft);

        Map<String, String> files = unzip(projectFacade.exportProject(projectId, null));

        assertThat(files).containsKey("apps/Requests/app.json")
            .doesNotContainKey("apps/Requests/App.tsx");

        ProjectDTO duplicatedProject = projectFacade.duplicateProject(projectId);

        App duplicatedApp = getDraftApp(Objects.requireNonNull(duplicatedProject.id()));

        assertThat(duplicatedApp.getName()).isEqualTo("Requests");
        assertThat(duplicatedApp.getSourceAssetFileId()).isNull();
    }

    @Test
    void testCodeProjectCarriesItsApps() throws IOException {
        long appId = createAcceptedByteChefApp("Requests");

        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(anyLong()))
            .thenReturn(Optional.of(new CodeWorkflowInfo("JAVASCRIPT")));
        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowSource(anyLong()))
            .thenReturn(Optional.of(new CodeWorkflowSource("JAVASCRIPT", "code")));

        publishProject();
        editDraft(appId, OTHER_SOURCE);
        restoreProject(1);

        assertThat(readDraft(appId)).isEqualTo(SOURCE);
        assertThat(appDraftFacade.getDraft(appId)
            .accepted()).isTrue();

        verify(projectCodeWorkflowInfoSupplier).restoreCodeWorkflowSource(projectId, 1);

        ProjectDTO duplicatedProject = projectFacade.duplicateProject(projectId);

        App duplicatedApp = getDraftApp(Objects.requireNonNull(duplicatedProject.id()));

        assertThat(readDraft(duplicatedApp.getId())).isEqualTo(SOURCE);
        assertThat(duplicatedApp.getAcceptedNeeds()).isNull();

        long importedProjectId = projectFacade.importProject(
            projectFacade.exportProject(projectId, null), workspaceId);

        App importedApp = getDraftApp(importedProjectId);

        assertThat(importedApp.getUuid()).isEqualTo(getUuid(appId));
        assertThat(importedApp.getAcceptedNeeds()).isNull();
    }

    @Test
    void testImportedZipWithAPathTrickCreatesNothing() throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();

        files.put("project.json", toBytes("{\"name\": \"Imported\"}"));
        files.put("apps/../app.json", toBytes(appJson(UUID.randomUUID(), "Bad")));

        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try (ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {
            for (Map.Entry<String, byte[]> entry : files.entrySet()) {
                zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));
                zipOutputStream.write(entry.getValue());
                zipOutputStream.closeEntry();
            }
        }

        assertErrorType(
            () -> projectFacade.importProject(byteArrayOutputStream.toByteArray(), workspaceId),
            AppErrorType.APP_FILE_INVALID);
        assertThat(projectService.fetchProject("Imported", workspaceId)).isEmpty();

        verify(assetFileFileStorage, never()).storeFile(anyString(), any(ByteArrayInputStream.class));
    }

    @Test
    void testDuplicateMapsTheAgent() {
        ProjectWorkflow agentWorkflow = addAgent(projectId, "Order helper");
        long duplicateProjectId = createProject("Copy");
        ProjectWorkflow duplicateAgentWorkflow = addAgent(duplicateProjectId, "Order helper");

        createStandaloneAppWithAgent(projectId, agentWorkflow);

        appProjectContentContributor.onProjectDuplicated(projectId, duplicateProjectId);

        assertThat(getDraftAgentNeed(duplicateProjectId)).isEqualTo(
            new AgentNeed(
                getProjectUuid(duplicateProjectId), duplicateAgentWorkflow.getUuidAsString(), "Order helper"));
        assertThat(duplicateAgentWorkflow.getUuidAsString()).isNotEqualTo(agentWorkflow.getUuidAsString());
    }

    @Test
    void testDuplicateKeepsTheOldAgentWhenTwoHaveItsTitle() {
        ProjectWorkflow agentWorkflow = addAgent(projectId, "Order helper");
        long duplicateProjectId = createProject("Copy");

        addAgent(duplicateProjectId, "Order helper");
        addAgent(duplicateProjectId, "Order helper");
        createStandaloneAppWithAgent(projectId, agentWorkflow);

        appProjectContentContributor.onProjectDuplicated(projectId, duplicateProjectId);

        AgentNeed agentNeed = getDraftAgentNeed(duplicateProjectId);

        assertThat(agentNeed.projectUuid()).isEqualTo(getProjectUuid(duplicateProjectId));
        assertThat(agentNeed.workflowUuid()).isEqualTo(agentWorkflow.getUuidAsString());

        App duplicatedApp = getDraftApp(duplicateProjectId);

        appService.acceptNeeds(duplicatedApp.getId());

        assertThat(appPublishReviewFacade.review(duplicateProjectId)).extracting(AppPublishReviewDTO::state)
            .containsExactly(AppPublishReviewDTO.State.AGENT_MISSING);
    }

    @Test
    void testDuplicateKeepsTheAgentOfAnotherProject() {
        long otherProjectId = createProject("Support");
        ProjectWorkflow agentWorkflow = addAgent(otherProjectId, "Order helper");
        long duplicateProjectId = createProject("Copy");

        addAgent(duplicateProjectId, "Order helper");
        createStandaloneAppWithAgent(otherProjectId, agentWorkflow);

        appProjectContentContributor.onProjectDuplicated(projectId, duplicateProjectId);

        assertThat(getDraftAgentNeed(duplicateProjectId)).isEqualTo(
            new AgentNeed(getProjectUuid(otherProjectId), agentWorkflow.getUuidAsString(), "Order helper"));
    }

    @Test
    void testDuplicateKeepsEveryKindOfNeed() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        ProjectWorkflow agentWorkflow = addAgent(projectId, "Order helper");
        long duplicateProjectId = createProject("Copy");

        addCallableWorkflow(duplicateProjectId, "Approve", CLOSED_SCHEMA);
        addAgent(duplicateProjectId, "Order helper");

        TableNeed tableNeed = new TableNeed(
            "items", Map.of("name", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null, List.of(),
            Map.of());
        Map<String, ApiCollectionNeed> apiCollections = Map.of(
            "orders", new ApiCollectionNeed("orders", List.of("GET /orders")));
        AppNeeds connectionNeeds = connectionNeeds("sendMessage");
        AppNeeds workflowNeeds = workflowNeeds(projectWorkflow);
        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                workflowNeeds.workflows(), Map.of("items", tableNeed), connectionNeeds.connections(), apiCollections,
                Map.of(
                    "helper",
                    new AgentNeed(getProjectUuid(projectId), agentWorkflow.getUuidAsString(), null))));

        appProjectContentContributor.onProjectDuplicated(projectId, duplicateProjectId);

        App duplicatedApp = getDraftApp(duplicateProjectId);

        AppNeeds duplicatedNeeds = duplicatedApp.getNeeds();

        assertThat(duplicatedNeeds.workflows()).containsOnlyKeys("approve");
        assertThat(duplicatedNeeds.tables()).isEqualTo(Map.of("items", tableNeed));
        assertThat(duplicatedNeeds.connections()).isEqualTo(connectionNeeds.connections());
        assertThat(duplicatedNeeds.apiCollections()).isEqualTo(apiCollections);
        assertThat(duplicatedNeeds.agents()).containsOnlyKeys("helper");
    }

    @Test
    void testRestoreKeepsTheAgent() {
        ProjectWorkflow agentWorkflow = addAgent(projectId, "Order helper");
        long appId = createStandaloneAppWithAgent(projectId, agentWorkflow);

        publishProject();

        appDraftFacade.updateNeeds(appId, AppNeeds.empty());

        restoreProject(1);

        assertThat(getDraftAgentNeed(projectId)).isEqualTo(
            new AgentNeed(getProjectUuid(projectId), agentWorkflow.getUuidAsString(), "Order helper"));
    }

    @Test
    void testExportAndImportOfAnAgentOfAnotherProject() {
        long otherProjectId = createProject("Support");
        ProjectWorkflow agentWorkflow = addAgent(otherProjectId, "Order helper");

        createStandaloneAppWithAgent(otherProjectId, agentWorkflow);

        long importedProjectId = projectFacade.importProject(
            projectFacade.exportProject(projectId, null), workspaceId);

        assertThat(getDraftAgentNeed(importedProjectId)).isEqualTo(
            new AgentNeed(getProjectUuid(otherProjectId), agentWorkflow.getUuidAsString(), "Order helper"));
        assertThat(getDraftApp(importedProjectId).getAcceptedNeeds()).isNull();
    }

    @Test
    void testImportTakesTheLabelOfAnAgentOfAnotherProjectFromTheAgent() {
        long otherProjectId = createProject("Support");
        ProjectWorkflow agentWorkflow = addAgent(otherProjectId, "Order helper");

        createStandaloneAppWithAgent(otherProjectId, agentWorkflow);

        byte[] projectFile = projectFacade.exportProject(projectId, null);

        renameAgent(otherProjectId, agentWorkflow.getUuidAsString(), "Refund helper");

        assertThat(getDraftAgentNeed(projectFacade.importProject(projectFile, workspaceId))).isEqualTo(
            new AgentNeed(getProjectUuid(otherProjectId), agentWorkflow.getUuidAsString(), "Refund helper"));

        when(permissionService.hasWorkspaceScopeForProject(anyLong(), eq("AGENT_VIEW"))).thenReturn(false);

        assertThat(getDraftAgentNeed(projectFacade.importProject(projectFile, workspaceId))).isEqualTo(
            new AgentNeed(getProjectUuid(otherProjectId), agentWorkflow.getUuidAsString(), "Order helper"));
    }

    @Test
    void testImportMapsTheAgent() {
        ProjectWorkflow agentWorkflow = addAgent(projectId, "Order helper");

        importContent(agentFiles("Order helper"));

        assertThat(getDraftAgentNeed(projectId)).isEqualTo(
            new AgentNeed(getProjectUuid(projectId), agentWorkflow.getUuidAsString(), "Order helper"));
    }

    @Test
    void testImportKeepsTheOldAgentWhenTwoHaveItsTitle() {
        addAgent(projectId, "Order helper");
        addAgent(projectId, "Order helper");

        importContent(agentFiles("Order helper"));

        AgentNeed agentNeed = getDraftAgentNeed(projectId);

        assertThat(agentNeed.workflowUuid()).isEqualTo(FILE_AGENT_UUID);

        App app = getDraftApp(projectId);

        appService.acceptNeeds(app.getId());

        assertThat(appPublishReviewFacade.review(projectId)).extracting(AppPublishReviewDTO::state)
            .containsExactly(AppPublishReviewDTO.State.AGENT_MISSING);
    }

    @Test
    void testGitPullKeepsTheAgent() {
        ProjectWorkflow agentWorkflow = addAgent(projectId, "Order helper");

        createStandaloneAppWithAgent(projectId, agentWorkflow);

        Map<String, byte[]> files = appProjectContentContributor.exportProjectContent(
            projectId, getDraftProjectVersion());

        pull(files);

        assertThat(getDraftAgentNeed(projectId)).isEqualTo(
            new AgentNeed(getProjectUuid(projectId), agentWorkflow.getUuidAsString(), "Order helper"));
    }

    @Test
    void testImportKeepsEveryKindOfNeed() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        ProjectWorkflow agentWorkflow = addAgent(projectId, "Order helper");
        AppNeeds workflowNeeds = workflowNeeds(projectWorkflow);
        AppNeeds connectionNeeds = connectionNeeds("sendMessage");
        TableNeed tableNeed = new TableNeed(
            "items", Map.of("name", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null, List.of(),
            Map.of());
        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                workflowNeeds.workflows(), Map.of("items", tableNeed), connectionNeeds.connections(),
                Map.of("orders", new ApiCollectionNeed("orders", List.of("GET /orders"))),
                Map.of(
                    "helper",
                    new AgentNeed(getProjectUuid(projectId), agentWorkflow.getUuidAsString(), null))));

        App app = getDraftApp(projectId);

        AppNeeds needs = app.getNeeds();

        Map<String, byte[]> files = appProjectContentContributor.exportProjectContent(
            projectId, getDraftProjectVersion());

        appDraftFacade.updateNeeds(appId, AppNeeds.empty());

        importContent(files);

        App importedApp = getDraftApp(projectId);

        assertThat(importedApp.getNeeds()).isEqualTo(needs);
    }

    private static Map<String, byte[]> agentFiles(String title) {
        String json = """
            {"exportVersion": 1, "uuid": "%s", "name": "Portal", "kind": "STANDALONE", "needs": {"agents": { \
            "helper": {"workflowUuid": "%s", "workflowLabel": "%s"}}}}""".formatted(
            UUID.randomUUID(), FILE_AGENT_UUID, title);

        return appFiles("Portal", json, null);
    }

    private long createStandaloneAppWithAgent(long agentProjectId, ProjectWorkflow agentWorkflow) {
        long appId = createStandaloneApp("Portal");

        AgentNeed agentNeed = new AgentNeed(
            getProjectUuid(agentProjectId), agentWorkflow.getUuidAsString(), null);

        appDraftFacade.updateNeeds(
            appId, new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), Map.of("helper", agentNeed)));

        return appId;
    }

    private AgentNeed getDraftAgentNeed(long appProjectId) {
        App app = getDraftApp(appProjectId);

        AppNeeds needs = app.getNeeds();

        return Objects.requireNonNull(needs.agents()
            .get("helper"));
    }

    private static Map<String, byte[]> appFiles(String directory, String json, @Nullable String source) {
        Map<String, byte[]> files = new LinkedHashMap<>();

        files.put("apps/%s/app.json".formatted(directory), toBytes(json));

        if (source != null) {
            files.put("apps/%s/App.tsx".formatted(directory), toBytes(source));
        }

        return files;
    }

    private static String appJson(UUID uuid, String name) {
        return """
            {"exportVersion": 1, "uuid": "%s", "name": "%s", "kind": "BYTECHEF", "needs": {}}""".formatted(uuid, name);
    }

    private void assertThatCarryingFails(AppErrorType appErrorType) {
        assertErrorType(() -> projectFacade.exportProject(projectId, null), appErrorType);
        assertErrorType(() -> projectFacade.duplicateProject(projectId), appErrorType);
        assertThat(projectService.getProjects()).hasSize(1);
    }

    private void breakDraft(long appId, BrokenDraft brokenDraft) {
        App app = appService.getApp(appId);

        long assetFileId = Objects.requireNonNull(app.getSourceAssetFileId());

        switch (brokenDraft) {
            case INVALID_TEXT -> {
                byte[] text = toBytes(BROKEN_TEXT);

                byte[] invalidText = Arrays.copyOf(text, text.length + 1);

                invalidText[text.length] = (byte) 0xC3;

                assetFileFacade.updateContent(assetFileId, "text/jsx", new ByteArrayInputStream(invalidText));
            }
            case MISSING_FILE -> jdbcTemplate.update(
                "UPDATE asset_file SET file = replace(file, 'base64://', 'missing://') WHERE id = ?", assetFileId);
            default -> editDraft(appId, BROKEN_TEXT + "x".repeat(262144));
        }
    }

    private App getDraftApp(long appProjectId) {
        List<App> apps = appService.getProjectApps(appProjectId);

        assertThat(apps).hasSize(1);

        return apps.getFirst();
    }

    private List<String> getDraftAppNames() {
        return appService.getProjectApps(projectId)
            .stream()
            .map(App::getName)
            .toList();
    }

    private List<String> getDraftWorkflowLabels() {
        return projectWorkflowFacade.getProjectWorkflows(projectId)
            .stream()
            .map(WorkflowDTO::getLabel)
            .toList();
    }

    private int getDraftProjectVersion() {
        Project project = projectService.getProject(projectId);

        return project.getLastProjectVersion();
    }

    private static WorkflowNeed getWorkflowNeed(App app) {
        AppNeeds needs = app.getNeeds();

        return Objects.requireNonNull(needs.workflows()
            .get("approve"));
    }

    private String getWorkflowUuid(long workflowProjectId) {
        return projectWorkflowFacade.getProjectWorkflows(workflowProjectId)
            .getFirst()
            .getWorkflowUuid();
    }

    private boolean hasUnpublishedChanges() {
        return projectVersionWorkflowChangeFacade.hasUnpublishedChanges(projectService.getProject(projectId));
    }

    private void importContent(Map<String, byte[]> files) {
        appProjectContentContributor.importProjectContent(projectId, workspaceId, files);
    }

    private static ProjectGitConfiguration newProjectGitConfiguration() {
        ProjectGitConfiguration projectGitConfiguration = new ProjectGitConfiguration();

        projectGitConfiguration.setBranch("main");
        projectGitConfiguration.setEnabled(true);

        return projectGitConfiguration;
    }

    private static Map<String, byte[]> numberedAppFiles(int count) {
        Map<String, byte[]> files = new LinkedHashMap<>();

        for (int number = 1; number <= count; number++) {
            String name = "App %d".formatted(number);

            files.putAll(appFiles(name, appJson(UUID.randomUUID(), name), null));
        }

        return files;
    }

    private Map<String, byte[]> publishWithGit(ProjectPublishOptions projectPublishOptions) {
        Map<String, byte[]> pushedFiles = new LinkedHashMap<>();

        when(
            projectGitService.save(
                any(), any(), any(), anyString(), anyString(), anyString(), anyString(), anyString()))
                    .thenAnswer(invocation -> {
                        pushedFiles.putAll(invocation.getArgument(1));

                        return "commit";
                    });

        stubGit();
        when(projectGitConfigurationService.fetchProjectGitConfiguration(projectId))
            .thenReturn(Optional.of(newProjectGitConfiguration()));

        projectFacade.publishProject(projectId, "Release", true, projectPublishOptions);

        return pushedFiles;
    }

    private void publishAcknowledged(long appId) {
        projectFacade.publishProject(
            projectId, null, false,
            new ProjectPublishOptions(Set.of(outdatedKey(appId))));
    }

    private ProjectPullResultDTO pull(Map<String, byte[]> files) {
        stubPull(files);

        return projectGitFacade.pullProjectFromGit(projectId);
    }

    private String readContent(int projectVersion, String path) {
        Map<String, byte[]> files = appProjectContentContributor.exportProjectContent(projectId, projectVersion);

        return new String(files.get(path), StandardCharsets.UTF_8);
    }

    private String readDraft(long appId) {
        App app = appService.getApp(appId);

        try (var inputStream = assetFileFacade.downloadContent(app.getSourceAssetFileId())) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ioException) {
            throw new IllegalStateException(ioException);
        }
    }

    private void restoreProject(int projectVersion) {
        projectFacade.restoreProjectVersion(projectId, projectVersion);
    }

    private void stubGit() {
        Workspace workspace = new Workspace();

        workspace.setId(workspaceId);

        when(workspaceService.getProjectWorkspace(projectId)).thenReturn(workspace);
        when(gitConfigurationFacade.getGitConfiguration(workspaceId))
            .thenReturn(new GitConfigurationDTO("https://git.example.com/repository.git", "user", "password"));
        when(projectGitConfigurationService.getProjectGitConfiguration(projectId))
            .thenReturn(newProjectGitConfiguration());
    }

    private void stubPull(Map<String, byte[]> files, String... workflowLabels) {
        stubGit();

        List<Workflow> workflows = Arrays.stream(workflowLabels)
            .map(workflowLabel -> new Workflow(
                "{\"label\": \"%s\", \"tasks\": []}".formatted(workflowLabel), Workflow.Format.JSON))
            .toList();

        when(projectGitService.getWorkflows(anyString(), anyString(), anyString(), anyString(), any()))
            .thenReturn(new GitWorkflows(workflows, new GitInfo("commit", "message"), files));
    }

    private static byte[] toBytes(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

    private static Map<String, String> unzip(byte[] projectData) throws IOException {
        Map<String, String> files = new LinkedHashMap<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(projectData))) {
            for (ZipEntry zipEntry = zipInputStream.getNextEntry(); zipEntry != null; zipEntry =
                zipInputStream.getNextEntry()) {

                files.put(zipEntry.getName(), new String(zipInputStream.readAllBytes(), StandardCharsets.UTF_8));
            }
        }

        return files;
    }

    private enum BrokenDraft {

        INVALID_TEXT(AppErrorType.SOURCE_INVALID), MISSING_FILE(AppErrorType.SOURCE_FILE_NOT_FOUND),
        TOO_LARGE(AppErrorType.SOURCE_TOO_LARGE);

        private final AppErrorType appErrorType;

        BrokenDraft(AppErrorType appErrorType) {
            this.appErrorType = appErrorType;
        }
    }
}
