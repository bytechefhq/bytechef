/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubToolApprovalDefaultsTest {

    @Test
    void testAComponentToolThatReadsIsNotGated() {
        assertThat(AiHubToolApprovalDefaults.isComponentToolGatedByDefault("getRows")).isFalse();
        assertThat(AiHubToolApprovalDefaults.isComponentToolGatedByDefault("listChannels")).isFalse();
        assertThat(AiHubToolApprovalDefaults.isComponentToolGatedByDefault("searchIssues")).isFalse();
        assertThat(AiHubToolApprovalDefaults.isComponentToolGatedByDefault("search")).isFalse();
    }

    @Test
    void testAComponentToolThatWritesIsGated() {
        assertThat(AiHubToolApprovalDefaults.isComponentToolGatedByDefault("sendMessage")).isTrue();
        assertThat(AiHubToolApprovalDefaults.isComponentToolGatedByDefault("createIssue")).isTrue();
        assertThat(AiHubToolApprovalDefaults.isComponentToolGatedByDefault("deleteRow")).isTrue();
    }

    @Test
    void testAComponentToolWhoseNameOnlyStartsWithAReadWordIsGated() {
        assertThat(AiHubToolApprovalDefaults.isComponentToolGatedByDefault("getaway")).isTrue();
        assertThat(AiHubToolApprovalDefaults.isComponentToolGatedByDefault("listen")).isTrue();
    }
}
