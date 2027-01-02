/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.ai.building.rule.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.automation.ai.building.rule.config.BuildingRuleIntTestConfiguration;
import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.exception.BuildingRuleErrorType;
import com.bytechef.automation.ai.building.rule.repository.BuildingRuleRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = BuildingRuleIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
class BuildingRuleServiceIntTest {

    @Autowired
    private BuildingRuleRepository buildingRuleRepository;

    @Autowired
    private BuildingRuleService buildingRuleService;

    @Autowired
    private BuildingRuleSettingsService buildingRuleSettingsService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long projectId;
    private long userId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        userId = insert(
            """
                INSERT INTO "user" (login, password_hash, activated, uuid, created_by, created_date, last_modified_by,
                    last_modified_date, version)
                VALUES ('building-rule-user', 'hash', true, gen_random_uuid(), 'system', now(), 'system', now(), 0)
                RETURNING id
                """);
        workspaceId = insert(
            """
                INSERT INTO workspace (name, created_date, created_by, last_modified_date, last_modified_by, version)
                VALUES ('building rule workspace', now(), 'system', now(), 'system', 0)
                RETURNING id
                """);
        projectId = insert(
            """
                INSERT INTO project (name, uuid, workspace_id, created_date, created_by, last_modified_date,
                    last_modified_by, version)
                VALUES ('building rule project', gen_random_uuid(), ?, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            workspaceId);
    }

    @AfterEach
    void afterEach() {
        buildingRuleRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM project WHERE id = ?", projectId);
        jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);
        jdbcTemplate.update("DELETE FROM \"user\" WHERE id = ?", userId);
        buildingRuleSettingsService.updateSuggestionsEnabled(true);
    }

    @Test
    void testCreateKeepsTheRulesOfEachOwnerApart() {
        buildingRuleService.create(BuildingRule.ofOrganization("organization rule"));
        buildingRuleService.create(BuildingRule.ofProject(projectId, "project rule"));
        buildingRuleService.create(BuildingRule.ofUser(userId, "user rule"));
        buildingRuleService.create(BuildingRule.ofWorkspace(workspaceId, "workspace rule"));

        assertThat(buildingRuleService.getOrganizationBuildingRules()).extracting(BuildingRule::getText)
            .containsExactly("organization rule");
        assertThat(buildingRuleService.getProjectBuildingRules(projectId)).extracting(BuildingRule::getText)
            .containsExactly("project rule");
        assertThat(buildingRuleService.getUserBuildingRules(userId)).extracting(BuildingRule::getText)
            .containsExactly("user rule");
        assertThat(buildingRuleService.getWorkspaceBuildingRules(workspaceId)).extracting(BuildingRule::getText)
            .containsExactly("workspace rule");
        assertThat(buildingRuleService.getProjectIds()).containsExactly(projectId);
        assertThat(buildingRuleService.getSharedBuildingRules()).extracting(BuildingRule::getText)
            .containsExactly("organization rule", "project rule", "workspace rule");
    }

    @Test
    void testCreateKeepsTheTextOnOneLine() {
        BuildingRule buildingRule = buildingRuleService.create(
            BuildingRule.ofOrganization("  Always add\n\n## Safety\r\n\tan  error handler \u2028now "));

        assertThat(buildingRule.getText()).isEqualTo("Always add ## Safety an error handler now");
    }

    @Test
    void testCreateRemovesInvisibleCharacters() {
        String hiddenText = new StringBuilder("Name\u200B every\u202E step")
            .appendCodePoint(0xE0068)
            .appendCodePoint(0xE0069)
            .append(" \u0646\u200C\u0647")
            .toString();

        BuildingRule buildingRule = buildingRuleService.create(BuildingRule.ofOrganization(hiddenText));

        assertThat(buildingRule.getText()).isEqualTo("Name every step \u0646\u200C\u0647");
    }

    @Test
    void testCreateRefusesABlankRule() {
        assertConfigurationException(
            () -> buildingRuleService.create(BuildingRule.ofOrganization(" \n ")),
            BuildingRuleErrorType.TEXT_REQUIRED);
    }

    @Test
    void testCreateRefusesATooLongRule() {
        String text = "a".repeat(BuildingRule.MAX_TEXT_LENGTH);

        BuildingRule buildingRule = buildingRuleService.create(BuildingRule.ofOrganization(text));

        assertThat(buildingRule.getText()).hasSize(BuildingRule.MAX_TEXT_LENGTH);
        assertConfigurationException(
            () -> buildingRuleService.create(BuildingRule.ofOrganization(text + "a")),
            BuildingRuleErrorType.TEXT_TOO_LONG);
    }

    @Test
    void testCreateRefusesMoreRulesThanAnOwnerMayHave() {
        for (int index = 0; index < BuildingRule.MAX_RULES_PER_OWNER; index++) {
            buildingRuleService.create(BuildingRule.ofUser(userId, "rule " + index));
        }

        assertConfigurationException(
            () -> buildingRuleService.create(BuildingRule.ofUser(userId, "one more")),
            BuildingRuleErrorType.TOO_MANY_BUILDING_RULES);
        assertThat(buildingRuleService.create(BuildingRule.ofOrganization("another owner"))
            .getId()).isNotNull();
    }

    @Test
    void testUpdateChangesOnlyTheText() {
        BuildingRule buildingRule = buildingRuleService.create(BuildingRule.ofProject(projectId, "before"));

        buildingRuleService.update(buildingRule.getId(), BuildingRule.ofProject(projectId, " after "));

        assertThat(buildingRuleService.fetchBuildingRule(buildingRule.getId())).hasValueSatisfying(
            updatedBuildingRule -> {
                assertThat(updatedBuildingRule.getText()).isEqualTo("after");
                assertThat(updatedBuildingRule.getScope()).isEqualTo(BuildingRule.Scope.PROJECT);
                assertThat(updatedBuildingRule.getProjectId()).isEqualTo(projectId);
            });
        assertConfigurationException(
            () -> buildingRuleService.update(buildingRule.getId(), BuildingRule.ofProject(projectId, "")),
            BuildingRuleErrorType.TEXT_REQUIRED);
    }

    @Test
    void testUpdateMovesTheRuleToAnotherOwner() {
        BuildingRule buildingRule = buildingRuleService.create(BuildingRule.ofProject(projectId, "rule"));

        buildingRuleService.update(buildingRule.getId(), BuildingRule.ofWorkspace(workspaceId, "rule"));

        assertThat(buildingRuleService.getProjectBuildingRules(projectId)).isEmpty();
        assertThat(buildingRuleService.getWorkspaceBuildingRules(workspaceId)).extracting(BuildingRule::getId)
            .containsExactly(buildingRule.getId());
    }

    @Test
    void testUpdateMovesNoRuleToAnOwnerWithoutRoom() {
        for (int index = 0; index < BuildingRule.MAX_RULES_PER_OWNER; index++) {
            buildingRuleService.create(BuildingRule.ofUser(userId, "rule " + index));
        }

        BuildingRule buildingRule = buildingRuleService.create(BuildingRule.ofOrganization("rule"));

        assertConfigurationException(
            () -> buildingRuleService.update(buildingRule.getId(), BuildingRule.ofUser(userId, "rule")),
            BuildingRuleErrorType.TOO_MANY_BUILDING_RULES);

        List<BuildingRule> buildingRules = buildingRuleService.getUserBuildingRules(userId);

        BuildingRule firstBuildingRule = buildingRules.getFirst();

        buildingRuleService.update(firstBuildingRule.getId(), BuildingRule.ofUser(userId, "changed"));

        assertThat(buildingRuleService.fetchBuildingRule(firstBuildingRule.getId())).map(BuildingRule::getText)
            .hasValue("changed");
    }

    @Test
    void testUpdateRefusesARuleThatIsGone() {
        assertConfigurationException(
            () -> buildingRuleService.update(-1, BuildingRule.ofOrganization("text")),
            BuildingRuleErrorType.BUILDING_RULE_NOT_FOUND);
    }

    @Test
    void testRulesGoAwayWithTheirOwner() {
        buildingRuleService.create(BuildingRule.ofOrganization("organization rule"));
        buildingRuleService.create(BuildingRule.ofProject(projectId, "project rule"));
        buildingRuleService.create(BuildingRule.ofUser(userId, "user rule"));
        buildingRuleService.create(BuildingRule.ofWorkspace(workspaceId, "workspace rule"));

        jdbcTemplate.update("DELETE FROM project WHERE id = ?", projectId);
        jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);
        jdbcTemplate.update("DELETE FROM \"user\" WHERE id = ?", userId);

        assertThat(buildingRuleRepository.findAll()).extracting(BuildingRule::getText)
            .containsExactly("organization rule");
    }

    @Test
    void testSuggestionsAreOnUntilAnAdminTurnsThemOff() {
        assertThat(buildingRuleSettingsService.isSuggestionsEnabled()).isTrue();

        buildingRuleSettingsService.updateSuggestionsEnabled(false);

        assertThat(buildingRuleSettingsService.isSuggestionsEnabled()).isFalse();

        buildingRuleSettingsService.updateSuggestionsEnabled(true);

        assertThat(buildingRuleSettingsService.isSuggestionsEnabled()).isTrue();
    }

    private long insert(String sql, Object... arguments) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql, Long.class, arguments));
    }

    private static void assertConfigurationException(
        ThrowingCallable throwingCallable, BuildingRuleErrorType buildingRuleErrorType) {

        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(throwingCallable)
            .satisfies(
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(buildingRuleErrorType.getErrorKey()));
    }
}
