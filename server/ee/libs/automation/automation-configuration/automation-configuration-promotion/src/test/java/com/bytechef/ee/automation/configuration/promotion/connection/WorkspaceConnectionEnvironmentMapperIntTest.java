/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionCandidate;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectDeploymentPromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class WorkspaceConnectionEnvironmentMapperIntTest {

    private static final String TEAM_SLACK = "Team Slack";

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ProjectDeploymentPromotionIntTestFixture fixture;

    @Autowired
    private WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper;

    private long sourceConnectionId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        workspaceId = fixture.setUp();

        sourceConnectionId = slackConnection(1, Environment.DEVELOPMENT, TEAM_SLACK);
    }

    @AfterEach
    void afterEach() {
        fixture.tearDown();
    }

    @Test
    void testSuggestMapsUnambiguousNameMatch() {
        long targetConnectionId = slackConnection(1, Environment.STAGING, TEAM_SLACK);

        slackConnection(1, Environment.STAGING, "Other");

        assertThat(
            workspaceConnectionEnvironmentMapper.suggest(workspaceId, Set.of(sourceConnectionId), Environment.STAGING))
                .containsExactly(Map.entry(sourceConnectionId, targetConnectionId));
    }

    @Test
    void testSuggestSkipsAmbiguousAndMissing() {
        long missingTargetSourceConnectionId =
            fixture.createConnection("github", 1, Environment.DEVELOPMENT, "GH");

        slackConnection(1, Environment.STAGING, TEAM_SLACK);
        slackConnection(1, Environment.STAGING, TEAM_SLACK);

        assertThat(
            workspaceConnectionEnvironmentMapper.suggest(
                workspaceId, Set.of(sourceConnectionId, missingTargetSourceConnectionId), Environment.STAGING))
                    .isEmpty();
    }

    @Test
    void testCandidatesListTheWorkspaceConnectionsOfTheTargetEnvironment() {
        long teamSlackConnectionId = slackConnection(1, Environment.STAGING, TEAM_SLACK);
        long otherConnectionId = slackConnection(1, Environment.STAGING, "Other");

        slackConnection(1, Environment.PRODUCTION, "Production Slack");

        assertThat(workspaceConnectionEnvironmentMapper.candidates(workspaceId, "slack", 1, Environment.STAGING))
            .containsExactly(
                new PromotionConnectionCandidate(teamSlackConnectionId, TEAM_SLACK),
                new PromotionConnectionCandidate(otherConnectionId, "Other"));
    }

    @Test
    void testCandidatesLookupListsTheTargetCandidatesOfTheGivenConnection() {
        long targetConnectionId = slackConnection(1, Environment.STAGING, TEAM_SLACK);

        Function<Connection, List<PromotionConnectionCandidate>> candidatesLookup =
            workspaceConnectionEnvironmentMapper.candidatesLookup(workspaceId, Environment.STAGING);

        assertThat(candidatesLookup.apply(connectionService.getConnection(sourceConnectionId)))
            .containsExactly(new PromotionConnectionCandidate(targetConnectionId, TEAM_SLACK));
    }

    @Test
    void testValidateRejectsWrongEnvironment() {
        long targetConnectionId = slackConnection(1, Environment.PRODUCTION, TEAM_SLACK);

        assertThatThrownBy(
            () -> workspaceConnectionEnvironmentMapper.validate(
                workspaceId, Environment.STAGING, Map.of(sourceConnectionId, targetConnectionId)))
                    .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testValidateRejectsInvisibleTarget() {
        long targetConnectionId = slackConnection(1, Environment.STAGING, TEAM_SLACK);

        fixture.hideFromWorkspace(targetConnectionId);

        assertThatThrownBy(
            () -> workspaceConnectionEnvironmentMapper.validate(
                workspaceId, Environment.STAGING, Map.of(sourceConnectionId, targetConnectionId)))
                    .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testValidateTreatsMissingAndInvisibleTargetsIndistinguishably() {
        long invisibleTargetConnectionId = slackConnection(1, Environment.STAGING, TEAM_SLACK);
        long missingTargetConnectionId = invisibleTargetConnectionId + 1000;

        fixture.hideFromWorkspace(invisibleTargetConnectionId);

        ConfigurationException missingTargetException = catchConfigurationException(
            () -> workspaceConnectionEnvironmentMapper.validate(
                workspaceId, Environment.STAGING, Map.of(sourceConnectionId, missingTargetConnectionId)));
        ConfigurationException invisibleTargetException = catchConfigurationException(
            () -> workspaceConnectionEnvironmentMapper.validate(
                workspaceId, Environment.STAGING, Map.of(sourceConnectionId, invisibleTargetConnectionId)));

        assertThat(missingTargetException.getMessage()).isEqualTo(invisibleTargetException.getMessage());
        assertThat(missingTargetException.getMessage())
            .doesNotContain("slack")
            .doesNotContain("STAGING")
            .doesNotContain(String.valueOf(invisibleTargetConnectionId))
            .doesNotContain(String.valueOf(missingTargetConnectionId));
    }

    @Test
    void testValidateAcceptsSameComponentDifferentNameTarget() {
        long targetConnectionId = slackConnection(1, Environment.STAGING, "Prod Slack");

        assertThat(
            workspaceConnectionEnvironmentMapper.validate(
                workspaceId, Environment.STAGING, Map.of(sourceConnectionId, targetConnectionId)))
                    .containsExactly(Map.entry(sourceConnectionId, targetConnectionId));
    }

    @Test
    void testValidateRejectsDifferentComponentTarget() {
        long targetConnectionId = fixture.createConnection("github", 1, Environment.STAGING, TEAM_SLACK);

        assertThatThrownBy(
            () -> workspaceConnectionEnvironmentMapper.validate(
                workspaceId, Environment.STAGING, Map.of(sourceConnectionId, targetConnectionId)))
                    .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testValidateRejectsDifferentConnectionVersionTarget() {
        long targetConnectionId = slackConnection(2, Environment.STAGING, TEAM_SLACK);

        assertThatThrownBy(
            () -> workspaceConnectionEnvironmentMapper.validate(
                workspaceId, Environment.STAGING, Map.of(sourceConnectionId, targetConnectionId)))
                    .isInstanceOf(ConfigurationException.class);
    }

    private long slackConnection(int connectionVersion, Environment environment, String connectionName) {
        return fixture.createConnection("slack", connectionVersion, environment, connectionName);
    }

    private static ConfigurationException catchConfigurationException(Runnable validation) {
        try {
            validation.run();
        } catch (ConfigurationException configurationException) {
            return configurationException;
        }

        throw new AssertionError("Expected a ConfigurationException to be thrown, but none was");
    }
}
