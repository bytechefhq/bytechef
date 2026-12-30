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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;

/**
 * @author Ivica Cardic
 */
class SignUpUserTenantPurgeContributorTest {

    private final TenantService tenantService = mock(TenantService.class);
    private final UserService userService = mock(UserService.class);
    private final SignUpUserTenantPurgeContributor signUpUserTenantPurgeContributor =
        new SignUpUserTenantPurgeContributor(tenantService, userService);

    @Test
    void testPurgeDeletesOnlySignUpsOfTheTenant() {
        when(userService.getAllManagedUsers(any())).thenAnswer(invocation -> {
            assertThat(TenantContext.getCurrentTenantId()).isEqualTo("000001");

            return new PageImpl<>(
                List.of(
                    user("founder", "founder@example.com"), user("invited", "invited@example.com"),
                    user("admin", "other@example.com"), user("shared", "shared@example.com")));
        });
        when(tenantService.getTenantIdsByUserLogin("shared")).thenReturn(List.of("000002"));
        when(userService.fetchUserByLogin("founder")).thenReturn(Optional.of(user("founder", "Founder@example.com")));
        when(userService.fetchUserByLogin("admin")).thenReturn(Optional.of(user("admin", "admin@localhost.com")));

        List<String> deletedLogins = new ArrayList<>();

        doAnswer(invocation -> {
            assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);

            deletedLogins.add(invocation.getArgument(0));

            return null;
        }).when(userService)
            .deleteSignUpUser(any());

        TenantContext.runWithTenantId("000001", () -> signUpUserTenantPurgeContributor.purge("000001"));

        assertThat(deletedLogins).containsExactly("founder");

        verify(userService).deleteSignUpUser("founder");
    }

    private static User user(String login, String email) {
        User user = new User();

        user.setEmail(email);
        user.setLogin(login);

        return user;
    }
}
