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

import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.exception.BuildingRuleErrorType;
import com.bytechef.automation.ai.building.rule.repository.BuildingRuleRepository;
import com.bytechef.exception.ConfigurationException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class BuildingRuleServiceImpl implements BuildingRuleService {

    private static final Pattern INVISIBLE_PATTERN = Pattern.compile("[\\p{Cf}&&[^\\x{200C}\\x{200D}]]");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("[\\s\\p{Z}\\p{Cc}]+");

    private final BuildingRuleRepository buildingRuleRepository;

    @SuppressFBWarnings("EI")
    public BuildingRuleServiceImpl(BuildingRuleRepository buildingRuleRepository) {
        this.buildingRuleRepository = buildingRuleRepository;
    }

    @Override
    public BuildingRule create(BuildingRule buildingRule) {
        buildingRule.setText(normalizeText(buildingRule.getText()));

        verifyOwnerHasRoom(buildingRule);

        return buildingRuleRepository.save(buildingRule);
    }

    @Override
    public void delete(long id) {
        buildingRuleRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BuildingRule> fetchBuildingRule(long id) {
        return buildingRuleRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BuildingRule> getOrganizationBuildingRules() {
        return buildingRuleRepository.findAllByScopeOrderById(BuildingRule.Scope.ORGANIZATION.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public List<BuildingRule> getProjectBuildingRules(long projectId) {
        return buildingRuleRepository.findAllByProjectIdOrderById(projectId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> getProjectIds() {
        return buildingRuleRepository.findAllProjectIds();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BuildingRule> getSharedBuildingRules() {
        return buildingRuleRepository.findAllByScopeNotOrderById(BuildingRule.Scope.USER.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public List<BuildingRule> getUserBuildingRules(long userId) {
        return buildingRuleRepository.findAllByUserIdOrderById(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BuildingRule> getWorkspaceBuildingRules(long workspaceId) {
        return buildingRuleRepository.findAllByWorkspaceIdOrderById(workspaceId);
    }

    @Override
    public BuildingRule update(long id, BuildingRule buildingRule) {
        BuildingRule currentBuildingRule = buildingRuleRepository.findById(id)
            .orElseThrow(
                () -> new ConfigurationException(
                    "The rule does not exist anymore.", BuildingRuleErrorType.BUILDING_RULE_NOT_FOUND));

        currentBuildingRule.setText(normalizeText(buildingRule.getText()));

        if (!currentBuildingRule.isSameOwner(buildingRule)) {
            verifyOwnerHasRoom(buildingRule);

            currentBuildingRule.setOwner(buildingRule);
        }

        return buildingRuleRepository.save(currentBuildingRule);
    }

    private List<BuildingRule> getOwnerBuildingRules(BuildingRule buildingRule) {
        return switch (buildingRule.getScope()) {
            case USER -> getUserBuildingRules(Objects.requireNonNull(buildingRule.getUserId(), "userId"));
            case PROJECT -> getProjectBuildingRules(Objects.requireNonNull(buildingRule.getProjectId(), "projectId"));
            case WORKSPACE -> getWorkspaceBuildingRules(
                Objects.requireNonNull(buildingRule.getWorkspaceId(), "workspaceId"));
            case ORGANIZATION -> getOrganizationBuildingRules();
        };
    }

    private void verifyOwnerHasRoom(BuildingRule buildingRule) {
        List<BuildingRule> ownerBuildingRules = getOwnerBuildingRules(buildingRule);

        if (ownerBuildingRules.size() >= BuildingRule.MAX_RULES_PER_OWNER) {
            throw new ConfigurationException(
                "There can be at most %d rules here. Delete or combine some of them first.".formatted(
                    BuildingRule.MAX_RULES_PER_OWNER),
                BuildingRuleErrorType.TOO_MANY_BUILDING_RULES);
        }
    }

    private static String normalizeText(String text) {
        Matcher invisibleMatcher = INVISIBLE_PATTERN.matcher(text);

        Matcher matcher = WHITESPACE_PATTERN.matcher(invisibleMatcher.replaceAll(""));

        String normalizedText = matcher.replaceAll(" ")
            .strip();

        if (normalizedText.isEmpty()) {
            throw new ConfigurationException("Write the rule first.", BuildingRuleErrorType.TEXT_REQUIRED);
        }

        if (normalizedText.length() > BuildingRule.MAX_TEXT_LENGTH) {
            throw new ConfigurationException(
                "A rule can have at most %d characters.".formatted(BuildingRule.MAX_TEXT_LENGTH),
                BuildingRuleErrorType.TEXT_TOO_LONG);
        }

        return normalizedText;
    }
}
