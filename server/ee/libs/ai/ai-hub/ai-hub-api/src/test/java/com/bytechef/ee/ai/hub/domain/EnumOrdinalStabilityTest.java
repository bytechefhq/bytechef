/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.security.domain.ResourceVisibility;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EnumOrdinalStabilityTest {

    @Test
    void testChatStatusOrdinalsAreStable() {
        Map<String, Integer> expected = new LinkedHashMap<>();

        expected.put("ACTIVE", 0);
        expected.put("ARCHIVED", 1);
        expected.put("DELETED", 2);

        assertOrdinalsMatch(AiHubChatStatus.values(), expected);
    }

    @Test
    void testChatKindOrdinalsAreStable() {
        Map<String, Integer> expected = new LinkedHashMap<>();

        expected.put("STANDARD", 0);
        expected.put("WORKFLOW_CHAT", 1);

        assertOrdinalsMatch(AiHubChatKind.values(), expected);
    }

    @Test
    void testChatParticipationOrdinalsAreStable() {
        Map<String, Integer> expected = new LinkedHashMap<>();

        expected.put("VIEW", 0);
        expected.put("PARTICIPATE", 1);

        assertOrdinalsMatch(AiHubChatParticipation.values(), expected);
    }

    @Test
    void testChatVisibilityOrdinalsAreStable() {
        Map<String, Integer> expected = new LinkedHashMap<>();

        expected.put("PRIVATE", 0);
        expected.put("WORKSPACE", 1);
        expected.put("ORGANIZATION", 2);

        assertOrdinalsMatch(ResourceVisibility.values(), expected);
    }

    @Test
    void testChatArtifactTypeOrdinalsAreStable() {
        Map<String, Integer> expected = new LinkedHashMap<>();

        expected.put("WORKFLOW", 0);
        expected.put("AI_AGENT", 1);
        expected.put("FILE", 2);
        expected.put("BINARY_FILE", 3);
        expected.put("DATA_TABLE", 4);
        expected.put("CODE_WORKFLOW", 5);
        expected.put("CUSTOM_COMPONENT", 6);
        expected.put("WORKFLOW_EXECUTION", 7);
        expected.put("PROJECT_DEPLOYMENT", 8);
        expected.put("API_COLLECTION", 9);
        expected.put("MCP_SERVER", 10);
        expected.put("A2A_SERVER", 11);
        expected.put("KNOWLEDGE_BASE", 12);
        expected.put("DATA_SYNC", 13);
        expected.put("PROJECT", 14);
        expected.put("API_CONNECTOR", 15);
        expected.put("COMPONENT_RULE", 16);

        assertOrdinalsMatch(AiHubChatArtifactType.values(), expected);
    }

    @Test
    void testChatArtifactActionOrdinalsAreStable() {
        Map<String, Integer> expected = new LinkedHashMap<>();

        expected.put("CREATED", 0);
        expected.put("REFERENCED", 1);
        expected.put("UPDATED", 2);

        assertOrdinalsMatch(AiHubChatArtifactAction.values(), expected);
    }

    @Test
    void testToolApprovalStatusOrdinalsAreStable() {
        Map<String, Integer> expected = new LinkedHashMap<>();

        expected.put("PENDING", 0);
        expected.put("APPROVED", 1);
        expected.put("REJECTED", 2);
        expected.put("EXPIRED", 3);
        expected.put("SUPERSEDED", 4);
        expected.put("FAILED", 5);

        assertOrdinalsMatch(AiHubToolApproval.Status.values(), expected);
    }

    @Test
    void testToolApprovalRuleModeOrdinalsAreStable() {
        Map<String, Integer> expected = new LinkedHashMap<>();

        expected.put("REQUIRE", 0);
        expected.put("EXEMPT", 1);

        assertOrdinalsMatch(AiHubToolApprovalRule.Mode.values(), expected);
    }

    private static <E extends Enum<E>> void assertOrdinalsMatch(E[] actualValues, Map<String, Integer> expected) {
        Map<String, Integer> actual = new LinkedHashMap<>();

        for (E value : actualValues) {
            actual.put(value.name(), value.ordinal());
        }

        assertThat(actual).containsExactlyEntriesOf(expected);
    }
}
