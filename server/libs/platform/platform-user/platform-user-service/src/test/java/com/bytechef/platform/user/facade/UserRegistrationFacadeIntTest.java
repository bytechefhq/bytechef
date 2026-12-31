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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.config.UserIntTestConfiguration;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.dto.TenantUserDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.InvalidEmailException;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.webhook.SignUpWebhook;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = UserIntTestConfiguration.class)
class UserRegistrationFacadeIntTest {

    private static final String EMAIL = "sister@example.com";
    private static final String EMAIL_WITH_DOTLESS_I = "s\u0131ster@example.com";
    private static final String OTHER_EMAIL = "brother@example.com";
    private static final String PASSWORD = "Password1";

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private SignUpWebhook signUpWebhook;

    @Autowired
    private UserRegistrationFacade userRegistrationFacade;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        userRepository.deleteAll();

        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setActivationRequired(true);
        signUp.setEnabled(true);

        when(signUpWebhook.isEmailDomainValid(anyString())).thenReturn(true);
    }

    @AfterEach
    void afterEach() {
        userRepository.deleteAll();
    }

    @Test
    void testFirstPersonBecomesAdministrator() {
        TenantUserDTO tenantUserDTO = userRegistrationFacade.signInSocialUser(
            new SocialUserDTO("GOOGLE", "google-1", EMAIL, "First", "Last", null), true);

        assertThat(tenantUserDTO.tenantId()).isEqualTo(TenantContext.getCurrentTenantId());

        User user = getOnlyUser();

        assertThat(user.getAuthProvider()).isEqualTo("GOOGLE");
        assertThat(user.getEmail()).isEqualTo(EMAIL);
        assertThat(user.getProviderId()).isEqualTo("google-1");
        assertThat(user.isActivated()).isTrue();
        assertThat(countActiveAdministrators()).isEqualTo(1);
    }

    @Test
    void testFirstPersonWithoutANameIsRegistered() {
        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GITHUB", EMAIL), true);

        User user = getOnlyUser();

        assertThat(user.getFirstName()).isNull();
        assertThat(user.getLastName()).isNull();
        assertThat(user.isActivated()).isTrue();
    }

    @Test
    void testValuesThatAreTooLongDoNotStopARegistration() {
        String nameStart = "x".repeat(49);

        userRegistrationFacade.signInSocialUser(
            new SocialUserDTO(
                "GOOGLE", "google-1", EMAIL, "y".repeat(51), nameStart + "\uD83D\uDE00",
                "https://example.com/" + "z".repeat(256)),
            true);

        User user = getOnlyUser();

        assertThat(user.getFirstName()).isEqualTo("y".repeat(50));
        assertThat(user.getImageUrl()).isNull();
        assertThat(user.getLastName()).isEqualTo(nameStart);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testPictureUrlThatIsTooLongKeepsTheStoredPicture(boolean linked) {
        String imageUrl = "https://example.com/picture";

        userRegistrationFacade.signInSocialUser(
            new SocialUserDTO("GOOGLE", "google-1", EMAIL, "First", "Last", imageUrl), true);

        if (!linked) {
            userService.unlinkProvider(getOnlyUser().getLogin());
        }

        userRegistrationFacade.signInSocialUser(
            new SocialUserDTO(
                "GOOGLE", "google-1", EMAIL, "First", "Last", "https://example.com/" + "z".repeat(256)),
            false);

        User user = getOnlyUser();

        assertThat(user.getImageUrl()).isEqualTo(imageUrl);
        assertThat(user.getProviderId()).isEqualTo("google-1");
    }

    @Test
    void testEmailThatIsTooLongForALoginIsRefused() {
        assertThatThrownBy(
            () -> userRegistrationFacade.signInSocialUser(
                createSocialUserDTO("GOOGLE", "x".repeat(39) + "@example.com"), true))
                    .isInstanceOf(InvalidEmailException.class);

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void testActivePersonSignsInAndKeepsThePassword() {
        userRegistrationFacade.activateRegistration(registerUser(EMAIL));

        String password = getOnlyUser().getPassword();

        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), false);

        User user = getOnlyUser();

        assertThat(user.getAuthProvider()).isEqualTo("GOOGLE");
        assertThat(user.getPassword()).isEqualTo(password);
    }

    @Test
    void testRegisteredPersonSignsInAgain() {
        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true);
        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true);
        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), false);

        assertThat(countActiveAdministrators()).isEqualTo(1);
        assertThat(userRepository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = OTHER_EMAIL)
    void testLinkedPersonSignsInWithoutTheStoredEmail(String email) {
        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true);

        TenantUserDTO tenantUserDTO = userRegistrationFacade.signInSocialUser(
            createSocialUserDTO("GOOGLE", email), false);

        assertThat(tenantUserDTO.user()
            .getEmail()).isEqualTo(EMAIL);
        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test
    void testSecondPersonIsRefused() {
        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true);

        assertAccountError(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GITHUB", OTHER_EMAIL), true),
            AccountErrorType.ORGANIZATION_ALREADY_EXISTS);

        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test
    void testPendingRegistrationIsRefusedOnceSomeoneIsActive() {
        String activationKey = registerUser(OTHER_EMAIL);

        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true);

        assertAccountError(
            () -> userRegistrationFacade.activateRegistration(activationKey),
            AccountErrorType.ORGANIZATION_ALREADY_EXISTS);
        assertAccountError(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GITHUB", OTHER_EMAIL), false),
            AccountErrorType.ORGANIZATION_ALREADY_EXISTS);

        assertThat(countActiveAdministrators()).isEqualTo(1);
    }

    @Test
    void testUnknownActivationKeyIsNotFoundOnceSomeoneIsActive() {
        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true);

        assertAccountError(
            () -> userRegistrationFacade.activateRegistration("unknown-key"), AccountErrorType.USER_NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testOnlyPendingRegistrationIsActivated(boolean registration) {
        registerUser(EMAIL);

        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), registration);

        assertThat(getOnlyUser().isActivated()).isTrue();
        assertThat(countActiveAdministrators()).isEqualTo(1);
    }

    @Test
    void testInvitedPersonIsActivatedOnceSomeoneIsActive() {
        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true);

        registerUser(OTHER_EMAIL);

        jdbcTemplate.update("UPDATE \"user\" SET invited = true WHERE email = ?", OTHER_EMAIL);

        TenantUserDTO tenantUserDTO = userRegistrationFacade.signInSocialUser(
            createSocialUserDTO("GITHUB", OTHER_EMAIL), false);

        assertThat(tenantUserDTO.user()
            .isActivated()).isTrue();
    }

    @Test
    void testOnlyTheFirstPersonRegistersWhenSignUpIsDisabled() {
        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setEnabled(false);

        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true);

        assertAccountError(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GITHUB", OTHER_EMAIL), true),
            AccountErrorType.SIGN_UP_DISABLED);

        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test
    void testSignInDoesNotRegister() {
        assertAccountError(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), false),
            AccountErrorType.ACCOUNT_NOT_FOUND);

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void testUnverifiedEmailIsRefused() {
        assertAccountError(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", null), true),
            AccountErrorType.EMAIL_NOT_VERIFIED);

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void testLookAlikeEmailIsRefused() {
        userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true);

        assertThatThrownBy(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GITHUB", EMAIL_WITH_DOTLESS_I), true))
                .isInstanceOf(IllegalStateException.class);

        assertThat(getOnlyUser().getAuthProvider()).isEqualTo("GOOGLE");
    }

    @Test
    void testWebhookRefusalCreatesNothing() {
        when(signUpWebhook.isEmailDomainValid(EMAIL)).thenReturn(false);

        assertThatThrownBy(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true))
                .isInstanceOf(InvalidEmailException.class);

        when(signUpWebhook.isEmailDomainValid(EMAIL)).thenThrow(new ResourceAccessException("Webhook is down"));

        assertThatThrownBy(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true))
                .isInstanceOf(ResourceAccessException.class);

        assertThat(userRepository.count()).isZero();
    }

    @RepeatedTest(5)
    void testGoogleAndGitHubRegistrationsAtOnce() throws Exception {
        assertOneSucceeds(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true),
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GITHUB", OTHER_EMAIL), true));
    }

    @RepeatedTest(5)
    void testEmailAndGoogleRegistrationsAtOnce() throws Exception {
        String activationKey = registerUser(OTHER_EMAIL);

        assertOneSucceeds(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), true),
            () -> {
                userRegistrationFacade.activateRegistration(activationKey);

                return null;
            });
    }

    @RepeatedTest(5)
    void testTwoEmailActivationsAtOnce() throws Exception {
        String firstActivationKey = registerUser(EMAIL);
        String secondActivationKey = registerUser(OTHER_EMAIL);

        assertOneSucceeds(
            () -> {
                userRegistrationFacade.activateRegistration(firstActivationKey);

                return null;
            },
            () -> {
                userRegistrationFacade.activateRegistration(secondActivationKey);

                return null;
            });
    }

    private static void assertAccountError(ThrowingCallable throwingCallable, AccountErrorType accountErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey()).isEqualTo(accountErrorType.getErrorKey()));
    }

    private void assertOneSucceeds(Callable<?> firstCallable, Callable<?> secondCallable) throws Exception {
        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> futures = List.of(
                executorService.submit(() -> succeeds(cyclicBarrier, firstCallable)),
                executorService.submit(() -> succeeds(cyclicBarrier, secondCallable)));

            assertThat(List.of(futures.get(0)
                .get(),
                futures.get(1)
                    .get())).containsExactlyInAnyOrder(true, false);
        }

        assertThat(countActiveAdministrators()).isEqualTo(1);
        assertThat(userService.countActiveUsers()).isEqualTo(1);
    }

    private int countActiveAdministrators() {
        return userRepository.findActiveUserIdsByAuthorityName(AuthorityConstants.ADMIN)
            .size();
    }

    private static SocialUserDTO createSocialUserDTO(String authProvider, String email) {
        return new SocialUserDTO(authProvider, authProvider + "-1", email, null, null, null);
    }

    private User getOnlyUser() {
        assertThat(userRepository.count()).isEqualTo(1);

        return userRepository.findAll()
            .iterator()
            .next();
    }

    private String registerUser(String email) {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(email);
        userDTO.setLogin(email);

        return userService.registerUser(userDTO, PASSWORD)
            .getActivationKey();
    }

    private static boolean succeeds(CyclicBarrier cyclicBarrier, Callable<?> callable) throws Exception {
        cyclicBarrier.await();

        try {
            callable.call();

            return true;
        } catch (AccountResourceException accountResourceException) {
            assertThat(accountResourceException.getErrorKey())
                .isEqualTo(AccountErrorType.ORGANIZATION_ALREADY_EXISTS.getErrorKey());

            return false;
        }
    }
}
