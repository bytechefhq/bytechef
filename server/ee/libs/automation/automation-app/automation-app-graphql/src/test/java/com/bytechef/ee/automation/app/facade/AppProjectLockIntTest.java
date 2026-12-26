/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.ee.automation.app.contributor.AppProjectContentContributor;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import(PostgreSQLContainerConfiguration.class)
class AppProjectLockIntTest extends AbstractAppProjectIntTest {

    @Autowired
    private AppProjectContentContributor appProjectContentContributor;

    @ParameterizedTest
    @EnumSource(ProjectOperation.class)
    void testOperationThatWritesTheProjectLocksItBeforeTheApp(ProjectOperation projectOperation) throws Exception {
        long appId = createAcceptedByteChefApp("Requests");

        publishProject();

        Map<String, byte[]> files = appProjectContentContributor.exportProjectContent(projectId, 1);

        Runnable runnable = switch (projectOperation) {
            case CREATE -> () -> createApp("Portal", AppKind.STANDALONE);
            case DELETE -> () -> appFacade.deleteApp(appId);
            case DELETE_PROJECT -> () -> projectFacade.deleteProject(projectId);
            case DELETE_PROJECT_VERSION -> () -> projectFacade.deleteProjectVersion(projectId, 1);
            case IMPORT -> () -> appProjectContentContributor.importProjectContent(projectId, workspaceId, files);
            case PUBLISH -> this::publishProject;
            case PULL -> () -> appProjectContentContributor.pullProjectContent(projectId, files);
            case RENAME -> () -> appFacade.updateApp(appId, "Orders", null, null, null);
            case RESTORE -> () -> projectFacade.restoreProjectVersion(projectId, 1);
        };

        runWhileWaiting(
            () -> appService.lockProject(projectId), runnable,
            () -> jdbcTemplate.queryForObject(
                "SELECT id FROM app WHERE id = ? FOR UPDATE NOWAIT", Long.class, appId));
    }

    @ParameterizedTest
    @EnumSource(AppOperation.class)
    void testOperationOnTheAppOnlyDoesNotWaitForTheProject(AppOperation appOperation) {
        long appId = createAcceptedByteChefApp("Requests");
        long standaloneAppId = createAcceptedStandaloneApp("Portal");

        AssetFile assetFile = assetFileFacade.createFromUpload(
            workspaceId, Environment.DEVELOPMENT.ordinal(), "Other.jsx", "text/jsx", toInputStream("other"));

        long savedAppId = createAcceptedByteChefApp("Orders");

        byteChefAppSourceFacade.saveSource(savedAppId, "saved", getAcceptedSourceHash(savedAppId));

        editDraft(appId, "edited");

        Runnable runnable = switch (appOperation) {
            case ACCEPT -> () -> acceptDraft(appId);
            case COMMIT -> () -> appDraftFacade.setCommit(standaloneAppId, "main", FIRST_COMMIT);
            case DESCRIPTION -> () -> appFacade.updateApp(appId, null, "Other", null, null);
            case NEEDS -> () -> appDraftFacade.updateNeeds(standaloneAppId, connectionNeeds("deleteMessage"));
            case SAVE_SOURCE -> () -> byteChefAppSourceFacade.saveSource(
                savedAppId, "saved again", getAcceptedSourceHash(savedAppId));
            case SOURCE -> () -> byteChefAppSourceFacade.setDraft(appId, assetFile.getId());
            case UNDO_SOURCE -> () -> byteChefAppSourceFacade.undo(savedAppId, getAcceptedSourceHash(savedAppId));
        };

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            transactionTemplate.executeWithoutResult(transactionStatus -> {
                appService.lockProject(projectId);

                Future<?> future = executorService.submit(new DelegatingSecurityContextRunnable(runnable));

                assertThat(future).succeedsWithin(10, TimeUnit.SECONDS);
            });
        }
    }

    private enum AppOperation {

        ACCEPT, COMMIT, DESCRIPTION, NEEDS, SAVE_SOURCE, SOURCE, UNDO_SOURCE
    }

    private enum ProjectOperation {

        CREATE, DELETE, DELETE_PROJECT, DELETE_PROJECT_VERSION, IMPORT, PUBLISH, PULL, RENAME, RESTORE
    }
}
