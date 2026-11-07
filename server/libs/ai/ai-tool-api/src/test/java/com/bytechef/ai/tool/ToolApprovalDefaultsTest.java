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

package com.bytechef.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ToolApprovalDefaultsTest {

    @Test
    void testAComponentToolThatReadsIsNotGated() {
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("getRows")).isFalse();
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("listChannels")).isFalse();
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("searchIssues")).isFalse();
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("search")).isFalse();
    }

    @Test
    void testAComponentToolThatWritesIsGated() {
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("sendMessage")).isTrue();
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("createIssue")).isTrue();
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("deleteRow")).isTrue();
    }

    @Test
    void testAComponentToolThatFindsOrCreatesIsGated() {
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("findOrCreateFolder")).isTrue();
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("getOrUpdateRecord")).isTrue();
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("findUpsertTarget")).isTrue();
    }

    @Test
    void testAComponentQueryToolIsGated() {
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("query")).isTrue();
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("queryTable")).isTrue();
    }

    @Test
    void testAComponentToolWhoseNameOnlyStartsWithAReadWordIsGated() {
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("getaway")).isTrue();
        assertThat(ToolApprovalDefaults.isComponentToolGatedByDefault("listen")).isTrue();
    }

    @Test
    void testADestructiveVerbGatesOnlyAsAWholeWord() {
        assertThat(ToolApprovalDefaults.isGatedByPrefix("deleteProject")).isTrue();
        assertThat(ToolApprovalDefaults.isGatedByPrefix("rollbackProjectDeployment")).isTrue();
        assertThat(ToolApprovalDefaults.isGatedByPrefix("deleted")).isFalse();
        assertThat(ToolApprovalDefaults.isGatedByPrefix("getProject")).isFalse();
    }

    @Test
    void testAReadVerbMarksTheToolReadOnly() {
        assertThat(ToolApprovalDefaults.isReadOnlyByPrefix("listProjects")).isTrue();
        assertThat(ToolApprovalDefaults.isReadOnlyByPrefix("query")).isTrue();
        assertThat(ToolApprovalDefaults.isReadOnlyByPrefix("createProject")).isFalse();
        assertThat(ToolApprovalDefaults.isReadOnlyByPrefix("getaway")).isFalse();
        assertThat(ToolApprovalDefaults.isReadOnlyByPrefix("findOrCreateFolder")).isFalse();
    }
}
