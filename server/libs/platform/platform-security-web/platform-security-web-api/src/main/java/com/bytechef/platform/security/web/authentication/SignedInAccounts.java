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

package com.bytechef.platform.security.web.authentication;

import com.bytechef.platform.security.util.SecurityUtils;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.RememberMeAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;

/**
 * @author Ivica Cardic
 */
public final class SignedInAccounts {

    private SignedInAccounts() {
    }

    public static Optional<String> fetchLogin(@Nullable Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }

        if (authentication instanceof UsernamePasswordAuthenticationToken ||
            authentication instanceof RememberMeAuthenticationToken) {

            return SecurityUtils.fetchCurrentUserLogin();
        }

        if (authentication instanceof OAuth2AuthenticationToken) {
            return Optional.ofNullable(authentication.getName());
        }

        return Optional.empty();
    }
}
