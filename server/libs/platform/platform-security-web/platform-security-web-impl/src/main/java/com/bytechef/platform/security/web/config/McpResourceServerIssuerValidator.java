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

import com.bytechef.config.ApplicationProperties.Oauth2.ResourceServer.Issuer;
import java.util.List;
import org.apache.commons.lang3.StringUtils;

/**
 * @author Ivica Cardic
 */
final class McpResourceServerIssuerValidator {

    private McpResourceServerIssuerValidator() {
    }

    static void validate(List<Issuer> issuers) {
        for (int index = 0; index < issuers.size(); index++) {
            Issuer issuer = issuers.get(index);

            if (StringUtils.isBlank(issuer.getUri())) {
                throw new IllegalStateException(
                    "bytechef.oauth2.resource-server.issuers[" + index + "].uri must not be blank");
            }

            if (issuer.isSelf() && StringUtils.isBlank(issuer.getTenantClaim())) {
                throw new IllegalStateException(
                    "bytechef.oauth2.resource-server.issuers[" + index + "].tenant-claim must not be blank when self " +
                        "is true");
            }

            if (issuer.isSelf() && StringUtils.isNotBlank(issuer.getAudience())) {
                throw new IllegalStateException(
                    "bytechef.oauth2.resource-server.issuers[" + index + "] must not set audience when self is true");
            }
        }
    }
}
