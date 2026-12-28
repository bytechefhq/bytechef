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

package com.bytechef.platform.workflow.execution.web.security.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * @author Ivica Cardic
 */
class ApprovalFormAuthorizeHttpRequestContributorTest {

    private final ApprovalFormAuthorizeHttpRequestContributor approvalFormAuthorizeHttpRequestContributor =
        new ApprovalFormAuthorizeHttpRequestContributor();

    @Test
    void testApprovalFormPathsDoNotNeedASignIn() {
        assertThat(isPermitted("/api/platform/internal/approval-form/v1.1792298229.payload.signature")).isTrue();
        assertThat(isPermitted("/api/platform/internal/approval-form/v1.1792298229.payload.signature/responses"))
            .isTrue();
    }

    @Test
    void testOtherPathsNeedASignIn() {
        assertThat(isPermitted("/api/platform/internal/approval-forms")).isFalse();
        assertThat(isPermitted("/api/platform/internal/jobs/1")).isFalse();
        assertThat(isPermitted("/api/automation/internal/approval-form/abc/responses")).isFalse();
    }

    private boolean isPermitted(String path) {
        List<String> patterns = approvalFormAuthorizeHttpRequestContributor.getApiPermitAllRequestMatcherPaths();

        PathContainer pathContainer = PathContainer.parsePath(path);

        return patterns.stream()
            .map(PathPatternParser.defaultInstance::parse)
            .anyMatch((PathPattern pathPattern) -> pathPattern.matches(pathContainer));
    }
}
