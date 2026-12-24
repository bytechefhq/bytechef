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

package com.bytechef.platform.user.facade;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.exception.InvalidPasswordException;
import com.bytechef.platform.user.exception.OrganizationDeletionConfirmationException;
import com.bytechef.platform.user.exception.OrganizationDeletionNotAvailableException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.util.TenantIdUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
class OrganizationDeletionFacadeImpl implements OrganizationDeletionFacade {

    private static final Logger log = LoggerFactory.getLogger(OrganizationDeletionFacadeImpl.class);

    private final PasswordEncoder passwordEncoder;
    private final ApplicationProperties.Tenant tenant;
    private final ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    OrganizationDeletionFacadeImpl(
        ApplicationProperties applicationProperties, PasswordEncoder passwordEncoder,
        ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider, UserService userService) {

        this.passwordEncoder = passwordEncoder;
        this.tenant = applicationProperties.getTenant();
        this.tenantDeletionServiceProvider = tenantDeletionServiceProvider;
        this.userService = userService;
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Instant requestDeletion(@Nullable String confirmation, @Nullable String password) {
        String tenantId = TenantContext.getCurrentTenantId();
        TenantDeletionService tenantDeletionService = tenantDeletionServiceProvider.getIfAvailable();

        if (tenantDeletionService == null || !tenant.isDeletionAvailable() ||
            TenantContext.DEFAULT_TENANT_ID.equals(tenantId)) {

            throw new OrganizationDeletionNotAvailableException();
        }

        TenantIdUtils.requireDeletable(tenantId);

        User user = userService.getCurrentUser();

        validateConfirmation(user, confirmation);
        validatePassword(user, password);

        ApplicationProperties.Tenant.Deletion deletion = tenant.getDeletion();
        Instant now = Instant.now();

        Instant purgeAfter = now.plus(deletion.getGracePeriod());

        if (!tenantDeletionService.markPendingDeletion(tenantId, user.getLogin(), purgeAfter)) {
            return tenantDeletionService.fetchTenantDeletion(tenantId)
                .map(TenantDeletion::purgeAfter)
                .orElseThrow();
        }

        log.info("User {} requested the deletion of tenant {}, its data is purged after {}", user.getId(), tenantId,
            purgeAfter);

        return purgeAfter;
    }

    private static void validateConfirmation(User user, @Nullable String confirmation) {
        String email = user.getEmail();

        String expectedConfirmation = StringUtils.isBlank(email) ? user.getLogin() : email;

        if (StringUtils.isBlank(confirmation) ||
            !Strings.CI.equals(StringUtils.trim(confirmation), expectedConfirmation)) {

            throw new OrganizationDeletionConfirmationException();
        }
    }

    private void validatePassword(User user, @Nullable String password) {
        String authProvider = user.getAuthProvider();

        if (authProvider != null && !authProvider.equals(UserConstants.AUTH_PROVIDER_LOCAL)) {
            return;
        }

        if (password == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new InvalidPasswordException();
        }
    }
}
