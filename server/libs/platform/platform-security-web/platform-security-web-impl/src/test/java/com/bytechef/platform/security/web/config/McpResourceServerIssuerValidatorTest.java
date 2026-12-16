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

package com.bytechef.platform.security.web.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.bytechef.config.ApplicationProperties.Oauth2.ResourceServer.Issuer;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class McpResourceServerIssuerValidatorTest {

    @Test
    void testAcceptsNoIssuers() {
        assertThatCode(() -> McpResourceServerIssuerValidator.validate(List.of())).doesNotThrowAnyException();
    }

    @Test
    void testAcceptsValidIssuers() {
        Issuer selfIssuer = issuer("https://as.bytechef.test", true, null);
        Issuer externalIssuer = issuer("https://idp.customer.test", false, "bytechef-mcp");

        List<Issuer> issuers = List.of(selfIssuer, externalIssuer);

        assertThatCode(() -> McpResourceServerIssuerValidator.validate(issuers)).doesNotThrowAnyException();
    }

    @Test
    void testRejectsIssuerWithoutUri() {
        List<Issuer> issuers = List.of(issuer(null, false, null));

        assertThatIllegalStateException()
            .isThrownBy(() -> McpResourceServerIssuerValidator.validate(issuers))
            .withMessageContaining("issuers[0].uri");
    }

    @Test
    void testRejectsIssuerWithBlankUri() {
        List<Issuer> issuers = List.of(
            issuer("https://as.bytechef.test", true, null), issuer(" ", false, null));

        assertThatIllegalStateException()
            .isThrownBy(() -> McpResourceServerIssuerValidator.validate(issuers))
            .withMessageContaining("issuers[1].uri");
    }

    @Test
    void testRejectsSelfIssuerWithAudience() {
        List<Issuer> issuers = List.of(
            issuer("https://as.bytechef.test", true, "bytechef-mcp"));

        assertThatIllegalStateException()
            .isThrownBy(() -> McpResourceServerIssuerValidator.validate(issuers))
            .withMessageContaining("issuers[0]");
    }

    @Test
    void testRejectsSelfIssuerWithoutTenantClaim() {
        List<Issuer> issuers = List.of(
            issuer("https://as.bytechef.test", true, null, " "));

        assertThatIllegalStateException()
            .isThrownBy(() -> McpResourceServerIssuerValidator.validate(issuers))
            .withMessageContaining("issuers[0].tenant-claim");
    }

    @Test
    void testAcceptsExternalIssuerWithoutTenantClaim() {
        List<Issuer> issuers = List.of(
            issuer("https://idp.customer.test", false, "bytechef-mcp", null));

        assertThatCode(() -> McpResourceServerIssuerValidator.validate(issuers)).doesNotThrowAnyException();
    }

    private static Issuer issuer(String uri, boolean self, String audience) {
        return issuer(uri, self, audience, "tenant_id");
    }

    private static Issuer issuer(String uri, boolean self, String audience, String tenantClaim) {
        Issuer issuer = new Issuer();

        issuer.setUri(uri);
        issuer.setSelf(self);
        issuer.setAudience(audience);
        issuer.setTenantClaim(tenantClaim);

        return issuer;
    }
}
