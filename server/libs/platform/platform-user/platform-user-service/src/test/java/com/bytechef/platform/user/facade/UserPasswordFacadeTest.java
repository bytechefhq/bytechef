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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.InvalidPasswordException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class UserPasswordFacadeTest {

    private static final String EMAIL = "user@example.com";
    private static final String PASSWORD = "Password1";
    private static final String RESET_KEY = "reset-key";
    private static final String TENANT_ID = "000001";

    private MailService mailService;
    private TenantService tenantService;
    private List<String> usedTenantIds;
    private User user;
    private UserPasswordFacade userPasswordFacade;
    private UserService userService;

    @BeforeEach
    void setUp() {
        mailService = mock(MailService.class);
        tenantService = mock(TenantService.class);
        usedTenantIds = new ArrayList<>();
        user = new User();
        userService = mock(UserService.class);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);

        userPasswordFacade = new UserPasswordFacadeImpl(mailService, tenantService, userService);
    }

    @Test
    void testChangePasswordWithAnInvalidNewPassword() {
        assertThatThrownBy(() -> userPasswordFacade.changePassword(PASSWORD, "short"))
            .isInstanceOf(InvalidPasswordException.class);

        verifyNoInteractions(userService);
    }

    @Test
    void testCompletePasswordResetRunsInTheTenantOfTheResetKey() {
        when(tenantService.getTenantIdByUserResetKey(RESET_KEY)).thenReturn(TENANT_ID);
        when(userService.completePasswordReset(PASSWORD, RESET_KEY)).thenAnswer(invocation -> {
            usedTenantIds.add(TenantContext.getCurrentTenantId());

            return Optional.of(user);
        });

        userPasswordFacade.completePasswordReset(RESET_KEY, PASSWORD);

        assertThat(usedTenantIds).containsExactly(TENANT_ID);
    }

    @Test
    void testCompletePasswordResetWithAKeyNoTenantHolds() {
        assertThatThrownBy(() -> userPasswordFacade.completePasswordReset(RESET_KEY, PASSWORD))
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AccountErrorType.USER_NOT_FOUND.getErrorKey()));

        verify(userService, never()).completePasswordReset(any(), any());
    }

    @Test
    void testRequestPasswordResetRunsInTheTenantOfTheEmail() {
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(userService.requestPasswordReset(EMAIL)).thenAnswer(invocation -> {
            usedTenantIds.add(TenantContext.getCurrentTenantId());

            return Optional.of(user);
        });

        userPasswordFacade.requestPasswordReset(EMAIL);

        assertThat(usedTenantIds).containsExactly(TENANT_ID);

        verify(mailService).sendPasswordResetMail(user);
    }

    @Test
    void testRequestPasswordResetWithAnUnknownEmailSendsNoMail() {
        userPasswordFacade.requestPasswordReset(EMAIL);

        verifyNoInteractions(mailService, userService);
    }
}
