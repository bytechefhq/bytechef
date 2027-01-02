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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.PersistentTokenService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mail.MailSendException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class UserAccountFacadeTest {

    private static final String EMAIL = "user@example.com";
    private static final String LOGIN = "user";
    private static final String SERIES = "series";

    private MailService mailService;
    private PersistentTokenService persistentTokenService;
    private ApplicationProperties.SignUp signUp;
    private TenantService tenantService;
    private User user;
    private UserAccountFacade userAccountFacade;
    private UserService userService;

    @BeforeEach
    void setUp() {
        mailService = mock(MailService.class);
        persistentTokenService = mock(PersistentTokenService.class);
        tenantService = mock(TenantService.class);
        userService = mock(UserService.class);

        user = new User();

        user.setId(1L);
        user.setLogin(LOGIN);

        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));
        when(userService.fetchUserByLogin(LOGIN)).thenReturn(Optional.of(user));

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken(LOGIN, "", List.of()));

        SecurityContextHolder.setContext(securityContext);

        ApplicationProperties applicationProperties = new ApplicationProperties();

        signUp = applicationProperties.getSignUp();

        userAccountFacade = new UserAccountFacadeImpl(
            applicationProperties, mock(AuthorityService.class), mailService, persistentTokenService, tenantService,
            userService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testInvalidateSessionDeletesOnlyTheCurrentUsersSession() {
        PersistentToken persistentToken = new PersistentToken();

        persistentToken.setSeries(SERIES);

        when(persistentTokenService.getUserPersistentTokens(1L)).thenReturn(List.of(persistentToken));

        userAccountFacade.invalidateSession("series-of-another-user");

        verify(persistentTokenService, never()).delete(any());

        userAccountFacade.invalidateSession(SERIES);

        verify(persistentTokenService).delete(SERIES);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SSO-1", "SAML", "LOCAL"
    })
    void testUnlinkProviderRefusesAnAccountWithoutASocialProvider(String authProvider) {
        user.setAuthProvider(authProvider);
        user.setPassword("x".repeat(60));

        assertThatThrownBy(() -> userAccountFacade.unlinkProvider(authProvider))
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED.getErrorKey()));

        verify(userService, never()).unlinkProvider(any());
    }

    @Test
    void testUnlinkProviderRefusesAManagedAccount() {
        user.setAuthProvider("GOOGLE");
        user.setIdentityProviderId(1L);
        user.setPassword("x".repeat(60));

        assertThat(userAccountFacade.getLinkedAccount()
            .managed()).isTrue();
        assertThatThrownBy(() -> userAccountFacade.unlinkProvider("GOOGLE"))
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED.getErrorKey()));

        verify(userService, never()).unlinkProvider(any());
    }

    @Test
    void testUnlinkProviderWithoutAPassword() {
        user.setAuthProvider("GOOGLE");

        assertThatThrownBy(() -> userAccountFacade.unlinkProvider("GOOGLE"))
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED.getErrorKey()));

        verify(userService, never()).unlinkProvider(any());
    }

    @Test
    void testUpdateAccountOfAMissingUser() {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(EMAIL);

        when(userService.fetchUserByLogin(LOGIN)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userAccountFacade.updateAccount(userDTO))
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AccountErrorType.USER_NOT_FOUND.getErrorKey()));

        verify(userService, never()).update(any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @CsvSource({
        "user@example.com, true", "User@Example.com, true", "other@example.com, false"
    })
    void testUpdateAccountOfAUserOfAnIdentityProvider(String email, boolean accepted) {
        user.setEmail(EMAIL);
        user.setIdentityProviderId(5L);

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(email);
        userDTO.setFirstName("Jane");

        when(userService.getUser(1L)).thenReturn(user);

        if (accepted) {
            userAccountFacade.updateAccount(userDTO);

            verify(userService).update("Jane", null, email, null, null);
        } else {
            assertThatThrownBy(() -> userAccountFacade.updateAccount(userDTO))
                .isInstanceOfSatisfying(
                    AccountResourceException.class,
                    exception -> assertThat(exception.getErrorKey())
                        .isEqualTo(AccountErrorType.EMAIL_MANAGED_BY_IDENTITY_PROVIDER.getErrorKey()));

            verify(userService, never()).fetchUserByEmail(any());
            verify(userService, never()).update(any(), any(), any(), any(), any());
        }
    }

    @Test
    void testUpdateAccountOfAnUnboundUserChangesTheEmail() {
        user.setEmail(EMAIL);

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail("other@example.com");

        when(userService.getUser(1L)).thenReturn(user);

        userAccountFacade.updateAccount(userDTO);

        verify(userService).update(null, null, "other@example.com", null, null);
    }

    @ParameterizedTest
    @CsvSource({
        "other@example.com, true", "User@Example.com, false"
    })
    void testUpdateAccountWithRequiredActivation(String email, boolean confirmationRequired) {
        signUp.setActivationRequired(true);

        user.setEmail(EMAIL);

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(email);
        userDTO.setFirstName("Jane");

        when(userService.getUser(1L)).thenReturn(user);
        when(userService.requestEmailChange(1L, "Jane", null, email, null, null)).thenReturn(user);

        userAccountFacade.updateAccount(userDTO);

        if (confirmationRequired) {
            verify(userService, never()).update(any(), any(), any(), any(), any());
            verify(mailService).sendEmailChangeConfirmationEmail(user);
            verify(mailService).sendEmailChangeNoticeEmail(user);
        } else {
            verify(userService, never()).requestEmailChange(anyLong(), any(), any(), any(), any(), any());
            verify(userService).update("Jane", null, email, null, null);
            verify(mailService, never()).sendEmailChangeConfirmationEmail(any());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testUpdateAccountCancelsOnlyItsOwnChangeWhenTheMailFails(boolean mailException) {
        signUp.setActivationRequired(true);

        user.setEmail(EMAIL);
        user.setPendingEmailKey("key");

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail("other@example.com");

        when(userService.requestEmailChange(1L, null, null, "other@example.com", null, null)).thenReturn(user);
        doThrow(mailException ? new MailSendException("refused") : new IllegalStateException("template"))
            .when(mailService)
            .sendEmailChangeConfirmationEmail(user);

        assertThatThrownBy(() -> userAccountFacade.updateAccount(userDTO))
            .isInstanceOf(mailException ? AccountResourceException.class : IllegalStateException.class);

        verify(userService).cancelEmailChange(1L, "key");
        verify(userService, never()).cancelEmailChange(anyLong());
        verify(mailService, never()).sendEmailChangeNoticeEmail(any());
    }

    @Test
    void testConfirmAndResendRefuseAnEmailOfAnotherTenant() {
        user.setEmail(EMAIL);
        user.setPendingEmail("other@example.com");

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.tenantIdsByUserEmailExist("other@example.com")).thenReturn(true);
        when(userService.getUser(1L)).thenReturn(user);

        assertThatThrownBy(() -> userAccountFacade.confirmEmailChange("key"))
            .isInstanceOf(EmailAlreadyUsedException.class);
        assertThatThrownBy(() -> userAccountFacade.resendEmailChange())
            .isInstanceOf(EmailAlreadyUsedException.class);

        verify(userService, never()).confirmEmailChange(anyLong(), any());
        verify(mailService, never()).sendEmailChangeConfirmationEmail(any());
    }

    @Test
    void testGetAccountTellsWhetherTheEmailIsManaged() {
        user.setAuthorities(Set.of());

        AdminUserDTO account = userAccountFacade.getAccount();

        assertThat(account.isEmailManaged()).isFalse();

        user.setIdentityProviderId(5L);

        account = userAccountFacade.getAccount();

        assertThat(account.isEmailManaged()).isTrue();
    }

    @Test
    void testUpdateAccountWithAnEmailOfAnotherTenant() {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(EMAIL);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.tenantIdsByUserEmailExist(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> userAccountFacade.updateAccount(userDTO))
            .isInstanceOf(EmailAlreadyUsedException.class);

        verify(userService, never()).update(any(), any(), any(), any(), any());

        user.setEmail(EMAIL);

        when(userService.getUsersBySimilarEmail(EMAIL)).thenReturn(List.of(user));
        when(userService.getUser(1L)).thenReturn(user);

        assertThat(userAccountFacade.updateAccount(userDTO)).isSameAs(user);

        verify(userService).update(null, null, EMAIL, null, null);
    }

    @Test
    void testUpdateAccountOfALookAlikeUserRefusesASimilarEmailOfAnotherTenant() {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail("sister@example.com");

        user.setEmail("s\u0131ster@example.com");

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsBySimilarUserEmail("sister@example.com"))
            .thenReturn(List.of("000001", "000002"));
        when(userService.getUsersBySimilarEmail("sister@example.com")).thenReturn(List.of(user));

        TenantContext.runWithTenantId(
            "000001",
            () -> assertThatThrownBy(() -> userAccountFacade.updateAccount(userDTO))
                .isInstanceOf(EmailAlreadyUsedException.class));

        verify(userService, never()).update(any(), any(), any(), any(), any());
    }

    @Test
    void testUpdateAccountOfALookAlikeUserIgnoresTheOwnTenant() {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail("sister@example.com");

        user.setEmail("s\u0131ster@example.com");

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsBySimilarUserEmail("sister@example.com")).thenReturn(List.of("000001"));
        when(userService.getUsersBySimilarEmail("sister@example.com")).thenReturn(List.of(user));

        TenantContext.runWithTenantId("000001", () -> userAccountFacade.updateAccount(userDTO));

        verify(userService).update(null, null, "sister@example.com", null, null);
    }

    @Test
    void testUpdateAccountRefusesAnEmailThatLooksLikeAnotherUsersEmail() {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail("s\u0131ster@example.com");

        when(userService.getUsersBySimilarEmail(userDTO.getEmail()))
            .thenReturn(List.of(createUser("sister", "sister@example.com")));

        assertThatThrownBy(() -> userAccountFacade.updateAccount(userDTO))
            .isInstanceOf(EmailAlreadyUsedException.class);

        verify(userService, never()).update(any(), any(), any(), any(), any());
    }

    @Test
    void testUpdateAccountRefusesTheEmailOfAUserWhoseLoginLooksLikeTheCurrentLogin() {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(EMAIL);

        when(userService.getUsersBySimilarEmail(EMAIL)).thenReturn(List.of(createUser("u\u017Fer", EMAIL)));

        assertThatThrownBy(() -> userAccountFacade.updateAccount(userDTO))
            .isInstanceOf(EmailAlreadyUsedException.class);
    }

    @Test
    void testUpdateAccountWithAnUnchangedEmailWorksWhenALookAlikeExists() {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail("User@example.com");

        user.setEmail(EMAIL);

        when(userService.getUsersBySimilarEmail("User@example.com"))
            .thenReturn(List.of(createUser("other", "u\u017Fer@example.com"), user));

        userAccountFacade.updateAccount(userDTO);

        verify(userService).update(null, null, "User@example.com", null, null);
    }

    private static User createUser(String login, String email) {
        User createdUser = new User();

        createdUser.setEmail(email);
        createdUser.setLogin(login);

        return createdUser;
    }
}
