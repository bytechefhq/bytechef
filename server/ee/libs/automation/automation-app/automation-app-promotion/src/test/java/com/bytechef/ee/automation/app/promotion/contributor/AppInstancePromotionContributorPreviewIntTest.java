/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.contributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.promotion.config.AppInstancePromotionIntTestConfiguration;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlanner;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.repository.ConnectionRepository;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AppInstancePromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class AppInstancePromotionContributorPreviewIntTest {

    private static final String ACTION_NAME = "createLead";
    private static final String BINDING_KEY = "crm";
    private static final String COMPONENT_NAME = "hubspot";
    private static final String CONNECTION_NAME = "hubspot-account";
    private static final int CONNECTION_VERSION = 1;
    private static final String PROMOTION_IN_PROGRESS_WARNING = "A promotion of this instance is in progress";

    @Autowired
    private AppConnectionService appConnectionService;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private EnvironmentPromotionContributor appInstancePromotionContributor;

    @Autowired
    private AppInstancePromotionService appInstancePromotionService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private ConnectionRepository connectionRepository;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private RecordingPermissionService permissionService;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    @Autowired
    private WorkspaceConnectionService workspaceConnectionService;

    private long appId;
    private long productionConnectionId;
    private AppInstance source;
    private long stagingConnectionId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        permissionService.reset();

        reset(workspaceConnectionFacade);

        when(workspaceConnectionFacade.getConnections(anyLong(), anyString(), any(), any(), any()))
            .thenAnswer(invocation -> {
                String componentName = invocation.getArgument(1);
                Integer connectionVersion = invocation.getArgument(2);
                Long environmentId = invocation.getArgument(3);

                List<ConnectionDTO> connectionDTOs = new ArrayList<>();

                for (Connection connection : connectionRepository.findAll()) {
                    if (!Objects.equals(connection.getComponentName(), componentName)) {
                        continue;
                    }

                    if (connectionVersion != null && connection.getConnectionVersion() != connectionVersion) {
                        continue;
                    }

                    if (environmentId != null && connection.getEnvironmentId() != environmentId) {
                        continue;
                    }

                    connectionDTOs.add(new ConnectionDTO(true, Map.of(), null, connection, Map.of(), List.of()));
                }

                return connectionDTOs;
            });

        workspaceId = createWorkspace();
        appId = createApp("crm");

        stagingConnectionId = createConnection(Environment.STAGING);
        productionConnectionId = createConnection(Environment.PRODUCTION);

        source = createAppInstance("CRM", Environment.STAGING);

        appConnectionService.bind(
            source, BINDING_KEY, stagingConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute("TRUNCATE TABLE app, connection, workspace CASCADE");
    }

    @Test
    void testPreviewOfANewTargetCreatesOnly() {
        AppVersion appVersion = createAppVersion("1.0");

        deploy(source, appVersion);

        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION);

        assertThat(preview.resourceType()).isEqualTo(AppInstancePromotionContributor.RESOURCE_TYPE);
        assertThat(preview.sourceId()).isEqualTo(source.getId());
        assertThat(preview.sourceEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(preview.targetEnvironment()).isEqualTo(Environment.PRODUCTION);
        assertThat(preview.existingTargetId()).isNull();
        assertThat(preview.existingTargetName()).isNull();
        assertThat(changeLines(preview)).containsExactlyInAnyOrder(
            "CREATE APP_CONNECTION crm",
            "CREATE APP_CONNECTION_OPERATION crm#" + ACTION_NAME,
            "UPDATE APP_VERSION " + appVersion.getId(),
            "UPDATE APP_INSTANCE_TARGET " + AppInstancePromotionPlanner.NEW_TARGET_KEY);

        List<PromotionChange> bindingChanges = preview.changes()
            .stream()
            .filter(change -> !isSynthetic(change))
            .toList();

        assertThat(bindingChanges).extracting(PromotionChange::kind)
            .containsOnly(Kind.CREATE);

        assertThat(preview.connections()).singleElement()
            .satisfies(connectionMapping -> {
                assertThat(connectionMapping.sourceConnectionId()).isEqualTo(stagingConnectionId);
                assertThat(connectionMapping.suggestedTargetConnectionId()).isEqualTo(productionConnectionId);
                assertThat(connectionMapping.usedBy()).containsExactly(BINDING_KEY);
            });
    }

    @Test
    void testPreviewOfAnUnchangedLinkedTargetReportsOnlySynthetics() {
        AppVersion appVersion = createAppVersion("1.0");

        deploy(source, appVersion);

        AppInstance target = createLinkedTarget();

        appConnectionService.bind(
            target, BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION);

        assertThat(preview.existingTargetId()).isEqualTo(target.getId());
        assertThat(preview.existingTargetName()).isEqualTo(target.getName());
        assertThat(changeLines(preview)).containsExactlyInAnyOrder(
            "UPDATE APP_VERSION " + appVersion.getId(), "UPDATE APP_INSTANCE_TARGET " + target.getId());
        assertThat(preview.warnings()).isEmpty();

        List<PromotionConnectionMapping> connections = preview.connections();

        assertThat(connections).singleElement()
            .extracting(PromotionConnectionMapping::suggestedTargetConnectionId)
            .isEqualTo(productionConnectionId);
    }

    @Test
    void testPreviewUsesTheSourceCurrentDeploymentVersion() {
        AppVersion deployedAppVersion = createAppVersion("1.0");

        createAppVersion("2.0");

        deploy(source, deployedAppVersion);

        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION);

        assertThat(changesOfType(preview, AppInstancePromotionPlanner.APP_VERSION)).singleElement()
            .satisfies(change -> {
                assertThat(change.key()).isEqualTo(String.valueOf(deployedAppVersion.getId()));
                assertThat(change.name()).isEqualTo("1.0");
            });
    }

    @Test
    void testPreviewUsesTheAppVersionIdParameter() {
        AppVersion deployedAppVersion = createAppVersion("1.0");
        AppVersion pickedAppVersion = createAppVersion("2.0");

        deploy(source, deployedAppVersion);

        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION,
            Map.of(AppInstancePromotionContributor.APP_VERSION_ID_PARAMETER,
                String.valueOf(pickedAppVersion.getId())));

        assertThat(changesOfType(preview, AppInstancePromotionPlanner.APP_VERSION)).singleElement()
            .satisfies(change -> {
                assertThat(change.key()).isEqualTo(String.valueOf(pickedAppVersion.getId()));
                assertThat(change.name()).isEqualTo("2.0");
            });
    }

    @Test
    void testPreviewRefusesAnAppVersionOfAnotherApp() {
        long otherAppId = createApp("billing");

        AppVersion otherAppVersion = createAppVersion(otherAppId, "1.0");

        assertThatThrownBy(() -> appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION,
            Map.of(AppInstancePromotionContributor.APP_VERSION_ID_PARAMETER,
                String.valueOf(otherAppVersion.getId()))))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(AppErrorType.APP_VERSION_NOT_FOUND.getErrorKey());
    }

    @Test
    void testPreviewWithoutAnyVersionIsRefused() {
        assertThatThrownBy(() -> appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION))
                .isInstanceOf(ConfigurationException.class)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AppErrorType.APP_PROMOTION_VERSION_REQUIRED.getErrorKey());
    }

    @Test
    void testPreviewWarnsAboutAnOpenPromotion() {
        AppVersion appVersion = createAppVersion("1.0");

        deploy(source, appVersion);

        AppInstance target = createLinkedTarget();

        AppInstancePromotion appInstancePromotion = new AppInstancePromotion();

        appInstancePromotion.setAppVersionId(appVersion.getId());
        appInstancePromotion.setChanges(Map.of());
        appInstancePromotion.setSourceAppInstanceId(source.getId());
        appInstancePromotion.setStatus(AppInstancePromotionStatus.DEPLOYING);
        appInstancePromotion.setTargetAppInstanceId(target.getId());

        appInstancePromotionService.create(appInstancePromotion);

        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION);

        assertThat(preview.warnings()).contains(PROMOTION_IN_PROGRESS_WARNING);
    }

    @Test
    void testPreviewHashEqualsTheHashOfItsChanges() {
        AppVersion appVersion = createAppVersion("1.0");

        deploy(source, appVersion);

        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION);

        String targetConnectionFingerprint =
            AppInstancePromotionPlanner.APP_CONNECTION + "|" + BINDING_KEY + "|" + productionConnectionId;

        assertThat(preview.changes()).allMatch(PromotionChange::destructive);
        assertThat(preview.destructiveChangesHash()).isEqualTo(
            PromotionChangeHashes.destructiveChangesHash(preview.changes(), List.of(targetConnectionFingerprint)));
    }

    @Test
    void testPreviewRefusesWithoutConnectionEditOnAWidenedBinding() {
        AppVersion appVersion = createAppVersion("1.0");

        deploy(source, appVersion);

        AppInstance target = createLinkedTarget();

        appConnectionService.bind(target, BINDING_KEY, productionConnectionId, List.of(), List.of(), false, List.of());

        doReturn(false).when(permissionService)
            .hasResourceScope(productionConnectionId, "Connection", "CONNECTION_EDIT");

        assertThatThrownBy(() -> appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testPreviewOfANewTargetDoesNotPromoteABindingWithoutConnectionEditOnTheSuggestedConnection() {
        AppVersion appVersion = createAppVersion("1.0");

        deploy(source, appVersion);

        doReturn(false).when(permissionService)
            .hasResourceScope(productionConnectionId, "Connection", "CONNECTION_EDIT");

        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION);

        assertThat(changeLines(preview)).containsExactlyInAnyOrder(
            "UPDATE APP_VERSION " + appVersion.getId(),
            "UPDATE APP_INSTANCE_TARGET " + AppInstancePromotionPlanner.NEW_TARGET_KEY);
        assertThat(preview.warnings()).containsExactly(
            "Binding crm is not promoted: connection " + CONNECTION_NAME + " is not mapped to a connection in " +
                "Production");
        assertThat(preview.connections()).singleElement()
            .satisfies(connectionMapping -> {
                assertThat(connectionMapping.suggestedTargetConnectionId()).isNull();
                assertThat(connectionMapping.targetCandidates()).isEmpty();
            });
    }

    @Test
    void testPreviewIsDeniedWithoutAppViewOnTheSource() {
        AppVersion appVersion = createAppVersion("1.0");

        deploy(source, appVersion);

        doReturn(false).when(permissionService)
            .hasResourceScope(source.getId(), "AppInstance", "APP_VIEW");

        assertThatThrownBy(() -> appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION,
            Map.of(AppInstancePromotionContributor.APP_VERSION_ID_PARAMETER, String.valueOf(appVersion.getId()))))
                .isInstanceOf(AccessDeniedException.class);
    }

    private long createApp(String name) {
        App app = new App();

        app.setName(name);
        app.setOwnerUserId(1L);
        app.setVisibility(ResourceVisibility.WORKSPACE);
        app.setWorkspaceId(workspaceId);

        App createdApp = appService.create(app);

        return createdApp.getId();
    }

    private AppInstance createAppInstance(String name, Environment environment) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnvironment(environment);
        appInstance.setHostingTarget(AppHostingTarget.SELF_HOSTED);
        appInstance.setName(name);
        appInstance.setOwnerUserId(1L);
        appInstance.setWorkspaceId(workspaceId);

        AppInstanceService.CreatedAppInstance createdAppInstance = appInstanceService.create(appInstance);

        return createdAppInstance.appInstance();
    }

    private AppVersion createAppVersion(String name) {
        return createAppVersion(appId, name);
    }

    private AppVersion createAppVersion(long versionAppId, String name) {
        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(versionAppId);
        appVersion.setName(name);

        return appVersionService.create(appVersion);
    }

    private long createConnection(Environment environment) {
        Connection connection = connectionService.create(
            AuthorizationType.BASIC_AUTH, COMPONENT_NAME, CONNECTION_VERSION, environment.ordinal(), CONNECTION_NAME,
            Map.of("username", "user"), PlatformType.AUTOMATION);

        long connectionId = Objects.requireNonNull(connection.getId(), "id");

        workspaceConnectionService.create(connectionId, workspaceId);

        return connectionId;
    }

    private AppInstance createLinkedTarget() {
        AppInstance target = createAppInstance("CRM", Environment.PRODUCTION);

        return appInstanceService.updateLineage(target.getId(), source.getLineageUuid());
    }

    private long createWorkspace() {
        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES ('test-workspace', 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class);

        return Objects.requireNonNull(createdWorkspaceId, "id");
    }

    private void deploy(AppInstance appInstance, AppVersion appVersion) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstance.getId());
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.EXTERNAL);
        appDeployment.setStatus(AppDeploymentStatus.READY);

        AppDeployment createdAppDeployment = appDeploymentService.create(appDeployment);

        appInstanceService.updateCurrentAppDeployment(appInstance.getId(), createdAppDeployment.getId());
    }

    private static List<String> changeLines(EnvironmentPromotionPreview preview) {
        return preview.changes()
            .stream()
            .map(change -> change.kind() + " " + change.assetType() + " " + change.key())
            .toList();
    }

    private static List<PromotionChange> changesOfType(EnvironmentPromotionPreview preview, String assetType) {
        return preview.changes()
            .stream()
            .filter(change -> Objects.equals(change.assetType(), assetType))
            .toList();
    }

    private static boolean isSynthetic(PromotionChange change) {
        String assetType = change.assetType();

        return assetType.equals(AppInstancePromotionPlanner.APP_VERSION) ||
            assetType.equals(AppInstancePromotionPlanner.APP_INSTANCE_TARGET);
    }
}
