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

package com.bytechef.platform.security.web.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CliVersionFilterTest {

    private static final int SECURITY_FILTER_CHAIN_ORDER = -100;

    private static final String CLI_VERSION_HEADER = "X-ByteChef-Cli-Version";

    private CliVersionFilter cliVersionFilter;
    private MockFilterChain filterChain;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.getCli()
            .setMinimumVersion("1.2.0");

        cliVersionFilter = new CliVersionFilter(applicationProperties);
        filterChain = new MockFilterChain();
        request = new MockHttpServletRequest("GET", "/api/automation/v1/projects");
        response = new MockHttpServletResponse();
    }

    @Test
    void testOlderVersionIsRefusedWith426() throws Exception {
        request.addHeader(CLI_VERSION_HEADER, "1.1.9");

        cliVersionFilter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.UPGRADE_REQUIRED.value());
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString()).contains(
            "This ByteChef server needs the bytechef CLI 1.2.0 or later; you have 1.1.9. " +
                "Update it with `brew upgrade bytechef`.");
        assertThat(filterChain.getRequest()).isNull();
    }

    @Test
    void testRunsBeforeTheSecurityFilterChain() {
        Order order = CliVersionFilter.class.getAnnotation(Order.class);

        assertThat(order).isNotNull();
        assertThat(order.value()).isLessThan(SECURITY_FILTER_CHAIN_ORDER);
    }

    @Test
    void testSnapshotOfOlderVersionIsRefusedWith426() throws Exception {
        request.addHeader(CLI_VERSION_HEADER, "1.1.9-SNAPSHOT");

        cliVersionFilter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.UPGRADE_REQUIRED.value());
    }

    @Test
    void testSupportedVersionPasses() throws Exception {
        request.addHeader(CLI_VERSION_HEADER, "1.2.0-SNAPSHOT");

        cliVersionFilter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(filterChain.getRequest()).isNotNull();
    }

    @Test
    void testNewerVersionWithFewerPartsPasses() throws Exception {
        request.addHeader(CLI_VERSION_HEADER, "1.10");

        cliVersionFilter.doFilter(request, response, filterChain);

        assertThat(filterChain.getRequest()).isNotNull();
    }

    @Test
    void testRequestWithoutVersionHeaderPasses() throws Exception {
        cliVersionFilter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(filterChain.getRequest()).isNotNull();
    }

    @Test
    void testUnparseableVersionHeaderPasses() throws Exception {
        request.addHeader(CLI_VERSION_HEADER, "not-a-version");

        cliVersionFilter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(filterChain.getRequest()).isNotNull();
    }
}
