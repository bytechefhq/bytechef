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

package com.bytechef.platform.user.teardown;

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.tenant.teardown.TenantPurgeContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.apache.commons.lang3.Strings;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/**
 * Deletes the sign-up rows of a tenant's users. A sign-up is stored in the {@code public} schema before the tenant is
 * created, and stays there afterwards.
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnMultiTenant
public class SignUpUserTenantPurgeContributor implements TenantPurgeContributor {

    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public SignUpUserTenantPurgeContributor(TenantService tenantService, UserService userService) {
        this.tenantService = tenantService;
        this.userService = userService;
    }

    @Override
    public void purge(String tenantId) {
        for (User user : userService.getAllManagedUsers(Pageable.unpaged())) {
            TenantContext.runWithTenantId(TenantContext.DEFAULT_TENANT_ID, () -> deleteSignUpUser(user));
        }
    }

    /**
     * Keeps the row of a user who is also in another tenant, and a row that has only the login in common.
     */
    private void deleteSignUpUser(User user) {
        List<String> otherTenantIds = tenantService.getTenantIdsByUserLogin(user.getLogin());

        if (!otherTenantIds.isEmpty()) {
            return;
        }

        userService.fetchUserByLogin(user.getLogin())
            .filter(signUpUser -> Strings.CI.equals(signUpUser.getEmail(), user.getEmail()))
            .ifPresent(signUpUser -> userService.deleteSignUpUser(signUpUser.getLogin()));
    }
}
