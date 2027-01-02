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

package com.bytechef.platform.ai.skill.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.exception.ConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class GitHubLocationTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "acme/skills", "https://github.com/acme/skills", "github.com/acme/skills/", "https://github.com/acme/skills.git"
    })
    void testRepositoryForms(String repository) {
        assertThat(GitHubLocation.of(repository, null, null))
            .isEqualTo(new GitHubLocation("acme", "skills", null, ""));
    }

    @Test
    void testFolderAddress() {
        assertThat(GitHubLocation.of("https://github.com/acme/skills/tree/main/support/refunds", null, null))
            .isEqualTo(new GitHubLocation("acme", "skills", "main", "support/refunds"));
    }

    @Test
    void testEncodedFolderAddress() {
        assertThat(GitHubLocation.of("https://github.com/acme/skills/tree/v1+2/refund%20rules/a+b", null, null))
            .isEqualTo(new GitHubLocation("acme", "skills", "v1+2", "refund rules/a+b"));
        assertThat(GitHubLocation.of("https://github.com/acme/skills/tree/feature%2Fx/a", null, null))
            .isEqualTo(new GitHubLocation("acme", "skills", "feature/x", "a"));
    }

    @Test
    void testFolderAddressWithABranchThatHasASlash() {
        assertThat(GitHubLocation.of("https://github.com/acme/skills/tree/feature/x/a/b", "feature/x", null))
            .isEqualTo(new GitHubLocation("acme", "skills", "feature/x", "a/b"));
        assertThat(GitHubLocation.of("https://github.com/acme/skills/tree/feature/x", "feature/x", null))
            .isEqualTo(new GitHubLocation("acme", "skills", "feature/x", ""));
    }

    @Test
    void testEncodedUnsafeFolderAddress() {
        assertThatThrownBy(
            () -> GitHubLocation.of("https://github.com/acme/skills/tree/main/a/%2e%2e/b", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GitHubLocation.of("https://github.com/acme/skills/tree/main/%zz", null, null))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testGivenBranchAndPathWin() {
        assertThat(GitHubLocation.of("https://github.com/acme/skills/tree/main/a", "feature/x", "/b/"))
            .isEqualTo(new GitHubLocation("acme", "skills", "feature/x", "b"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "acme", "acme/skills/extra", "https://gitlab.com/acme/skills", "https://github.com.evil.com/acme/skills",
        "acme/..", "../skills", "acme/sk ills", "acme/skills?x=1", "http://127.0.0.1/acme/skills"
    })
    void testInvalidRepositories(String repository) {
        assertThatThrownBy(() -> GitHubLocation.of(repository, null, null))
            .isInstanceOf(ConfigurationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a..b", "main?x=1", "/main", "main/", "a b", "main#x", "main%2f"
    })
    void testInvalidBranches(String branch) {
        assertThatThrownBy(() -> GitHubLocation.of("acme/skills", branch, null))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testInvalidPathAndCommit() {
        assertThatThrownBy(() -> GitHubLocation.of("acme/skills", null, "a/../b"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GitHubLocation.validateCommitSha("main"))
            .isInstanceOf(ConfigurationException.class);
    }
}
