/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.AppFacadeImpl;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacadeImpl;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.promotion.config.AppInstancePromotionIntTestConfiguration;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceService.CreatedAppInstance;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AppInstancePromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import({
    AppFacadeImpl.class, ByteChefAppPublishFacadeImpl.class, PostgreSQLContainerConfiguration.class
})
@PromotionIntTestSharedMocks
@Timeout(60)
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class ByteChefAppPublishPromotionIntTest {

    private static final long ASSET_FILE_ID = 7L;
    private static final String SOURCE = "export default function App() { return 'Requests'; }";

    @MockitoBean
    private ActionDefinitionService actionDefinitionService;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppFacade appFacade;

    @MockitoBean
    private AppFileStorage appFileStorage;

    @Autowired
    private EnvironmentPromotionContributor appInstancePromotionContributor;

    @MockitoSpyBean
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @MockitoBean
    private AssetFileFacade assetFileFacade;

    @Autowired
    private ByteChefAppPublishFacade byteChefAppPublishFacade;

    @MockitoBean
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RecordingPermissionService permissionService;

    @Autowired
    private ResourceGrantService resourceGrantService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private UserService userService;

    private long appId;
    private long appInstanceId;

    @BeforeEach
    void beforeEach() {
        permissionService.reset();

        reset(resourceGrantService);

        User user = new User();

        user.setId(1L);

        when(userService.getCurrentUser()).thenReturn(user);

        AssetFile assetFile = new AssetFile();

        assetFile.setId(ASSET_FILE_ID);
        assetFile.setSizeBytes(SOURCE.length());

        when(appFileStorage.storeSource(any())).thenReturn(new FileEntry("app.jsx", "base64:///app_sources/app.jsx"));
        when(assetFileFacade.downloadContent(ASSET_FILE_ID))
            .thenAnswer(invocation -> new ByteArrayInputStream(SOURCE.getBytes(StandardCharsets.UTF_8)));
        when(assetFileFacade.findByIdInWorkspace(anyLong(), anyLong())).thenReturn(assetFile);

        long workspaceId = createWorkspace();

        App app = new App();

        app.setName("requests-app");
        app.setOwnerUserId(1L);
        app.setVisibility(ResourceVisibility.WORKSPACE);
        app.setWorkspaceId(workspaceId);

        App createdApp = appService.create(app);

        appId = createdApp.getId();

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnvironment(Environment.DEVELOPMENT);
        appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);
        appInstance.setName("Requests");
        appInstance.setOwnerUserId(1L);
        appInstance.setWorkspaceId(workspaceId);

        CreatedAppInstance createdAppInstance = appInstanceService.create(appInstance);

        AppInstance createdInstance = createdAppInstance.appInstance();

        appInstanceId = createdInstance.getId();

        appService.updateSourceAssetFileId(appId, ASSET_FILE_ID);
        appService.updateAcceptedSourceHash(appId, sha256());

        publish("1.0");
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute("TRUNCATE TABLE app, workspace CASCADE");
    }

    @Test
    void testPublishDuringTheFirstPromotionDoesNotDeadlock() throws Exception {
        runDuringFirstPromotion(() -> publish("2.0"));

        List<AppInstance> appInstances = appInstanceService.getAppInstances(appId);

        assertThat(appInstances).extracting(AppInstance::getEnvironment)
            .containsExactly(Environment.DEVELOPMENT, Environment.STAGING);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppDeployment appDeployment = appDeploymentService.getAppDeployment(
            Objects.requireNonNull(appInstance.getCurrentAppDeploymentId()));
        AppVersion appVersion = appVersionService.getAppVersion(appDeployment.getAppVersionId());

        assertThat(appVersion.getName()).isEqualTo("2.0");
    }

    @Test
    void testDeleteDuringTheFirstPromotionDeletesItsTargetToo() throws Exception {
        runDuringFirstPromotion(() -> appFacade.deleteApp(appId));

        assertThat(appService.fetchApp(appId)).isEmpty();
        assertThat(appInstanceService.getAppInstances(appId)).isEmpty();

        verify(resourceGrantService, times(2)).deleteGrants(eq("AppInstance"), anyLong());
    }

    @Test
    void testFirstPromotionDuringADeleteAnswersLikeAMissingInstance() throws Exception {
        String destructiveChangesHash = getDestructiveChangesHash();
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        try (ExecutorService executorService = newExecutorService()) {
            Future<?> promotionFuture = transactionTemplate.execute(transactionStatus -> {
                appFacade.deleteApp(appId);

                Future<?> future = executorService.submit(() -> promote(destructiveChangesHash));

                awaitBlockedTransaction();

                return future;
            });

            assertThatThrownBy(() -> promotionFuture.get(30, TimeUnit.SECONDS))
                .cause()
                .isInstanceOfSatisfying(
                    ConfigurationException.class,
                    configurationException -> assertThat(configurationException.getErrorKey())
                        .isEqualTo(AppErrorType.APP_INSTANCE_NOT_FOUND.getErrorKey()));
        }
    }

    private void awaitBlockedTransaction() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);

        while (countBlockedTransactions() == 0) {
            assertThat(System.nanoTime()).isLessThan(deadline);

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }
    }

    private long countBlockedTransactions() {
        Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Long.class);

        return Objects.requireNonNull(count);
    }

    private long createWorkspace() {
        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES ('test-workspace', 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class);

        return Objects.requireNonNull(createdWorkspaceId);
    }

    private String getDestructiveChangesHash() {
        EnvironmentPromotionPreview environmentPromotionPreview = appInstancePromotionContributor.preview(
            appInstanceId, Environment.DEVELOPMENT, Environment.STAGING);

        return environmentPromotionPreview.destructiveChangesHash();
    }

    private static ExecutorService newExecutorService() {
        return new DelegatingSecurityContextExecutorService(Executors.newFixedThreadPool(2));
    }

    private void promote(String destructiveChangesHash) {
        appInstancePromotionContributor.promote(
            appInstanceId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), destructiveChangesHash);
    }

    private void publish(String versionName) {
        byteChefAppPublishFacade.publish(appInstanceId, versionName, sha256());
    }

    private void runDuringFirstPromotion(Runnable runnable) throws Exception {
        String destructiveChangesHash = getDestructiveChangesHash();
        CountDownLatch lineageLockedLatch = new CountDownLatch(1);

        doAnswer(invocation -> {
            invocation.callRealMethod();

            lineageLockedLatch.countDown();

            awaitBlockedTransaction();

            return null;
        }).when(appInstanceService)
            .lockLineage(any());

        try (ExecutorService executorService = newExecutorService()) {
            Future<?> promotionFuture = executorService.submit(() -> promote(destructiveChangesHash));

            assertThat(lineageLockedLatch.await(10, TimeUnit.SECONDS)).isTrue();

            Future<?> future = executorService.submit(runnable);

            promotionFuture.get(30, TimeUnit.SECONDS);
            future.get(30, TimeUnit.SECONDS);
        }
    }

    private static String sha256() {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(messageDigest.digest(SOURCE.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException(noSuchAlgorithmException);
        }
    }
}
