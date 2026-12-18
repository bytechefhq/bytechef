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

import com.bytechef.platform.configuration.domain.Environment;
import java.io.Serializable;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
public record ApiKeyBoundPrincipal(Environment environment, long workspaceId) implements Serializable {

    public static boolean isOutsideCurrentBinding(Supplier<OptionalLong> workspaceIdSupplier) {
        Optional<ApiKeyBoundPrincipal> apiKeyBoundPrincipal = fetchCurrent();

        if (apiKeyBoundPrincipal.isEmpty()) {
            return false;
        }

        ApiKeyBoundPrincipal boundPrincipal = apiKeyBoundPrincipal.get();

        return !boundPrincipal.admits(workspaceIdSupplier.get());
    }

    public static boolean isOutsideCurrentBinding(long workspaceId) {
        return isOutsideCurrentBinding(() -> OptionalLong.of(workspaceId));
    }

    public static Optional<ApiKeyBoundPrincipal> fetchCurrent() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        return fetch(securityContext.getAuthentication());
    }

    public static Optional<Environment> fetchCurrentEnvironment() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }

        if (authentication.getPrincipal() instanceof ApiKeyBoundPrincipalSource apiKeyBoundPrincipalSource) {
            return apiKeyBoundPrincipalSource.fetchApiKeyEnvironment();
        }

        if (authentication instanceof ApiKeyBoundPrincipalSource apiKeyBoundPrincipalSource) {
            return apiKeyBoundPrincipalSource.fetchApiKeyEnvironment();
        }

        return Optional.empty();
    }

    public static Optional<ApiKeyBoundPrincipal> fetch(@Nullable Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }

        if (authentication.getPrincipal() instanceof ApiKeyBoundPrincipalSource apiKeyBoundPrincipalSource) {
            return apiKeyBoundPrincipalSource.fetchApiKeyBoundPrincipal();
        }

        if (authentication instanceof ApiKeyBoundPrincipalSource apiKeyBoundPrincipalSource) {
            return apiKeyBoundPrincipalSource.fetchApiKeyBoundPrincipal();
        }

        return Optional.empty();
    }

    public boolean admits(OptionalLong resourceWorkspaceId) {
        return resourceWorkspaceId.isPresent() && resourceWorkspaceId.getAsLong() == workspaceId;
    }
}
