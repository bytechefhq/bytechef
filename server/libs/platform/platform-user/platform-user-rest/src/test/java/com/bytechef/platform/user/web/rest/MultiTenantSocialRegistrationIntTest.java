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

package com.bytechef.platform.user.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.dto.TenantUserDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.web.rest.MultiTenantAccountControllerIntTest.MultiTenantAccountControllerConfiguration;
import com.bytechef.platform.user.web.rest.config.UserIntTestConfiguration;
import com.bytechef.platform.user.web.rest.config.UserIntTestConfigurationSharedMocks;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        UserIntTestConfiguration.class, MultiTenantAccountControllerConfiguration.class
    }, properties = {
        "bytechef.tenant.mode=multi", "bytechef.edition=EE", "spring.main.allow-bean-definition-overriding=true"
    })
@UserIntTestConfigurationSharedMocks
class MultiTenantSocialRegistrationIntTest {

    private static final String EMAIL = "sister@example.com";
    private static final String EMAIL_WITH_DOTLESS_I = "s\u0131ster@example.com";
    private static final String EMAIL_WITH_KELVIN_SIGN = "\u212Aelvin@example.com";
    private static final String OTHER_EMAIL = "brother@example.com";
    private static final String PASSWORD = "Password1";

    @Autowired
    private ApplicationProperties applicationProperties;

    @MockitoBean
    private MailService mailService;

    @Autowired
    private TenantService tenantService;

    @Autowired
    private UserRegistrationFacade userRegistrationFacade;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        deleteAll();
    }

    @AfterEach
    void afterEach() {
        deleteAll();
    }

    @Test
    void testEveryNewPersonGetsATenantOfTheirOwn() {
        TenantUserDTO firstTenantUserDTO = register("GOOGLE", EMAIL);
        TenantUserDTO secondTenantUserDTO = register("GITHUB", OTHER_EMAIL);

        assertThat(tenantService.getTenantIds())
            .containsExactlyInAnyOrder(firstTenantUserDTO.tenantId(), secondTenantUserDTO.tenantId());
        assertThat(countActiveAdministrators(firstTenantUserDTO.tenantId())).isEqualTo(1);
        assertThat(countActiveAdministrators(secondTenantUserDTO.tenantId())).isEqualTo(1);
        assertThat(getUsers(firstTenantUserDTO.tenantId())).extracting(User::getEmail)
            .containsExactly(EMAIL);
        assertThat(getUsers(secondTenantUserDTO.tenantId())).extracting(User::getEmail)
            .containsExactly(OTHER_EMAIL);
        assertThat(userRepository.count()).isZero();
    }

    @Test
    void testRegisteredPersonSignsInToTheSameTenant() {
        String tenantId = register("GOOGLE", EMAIL).tenantId();

        assertThat(register("GOOGLE", EMAIL).tenantId()).isEqualTo(tenantId);
        assertThat(signIn("GOOGLE", null).tenantId()).isEqualTo(tenantId);
        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testActivePersonWithAPasswordIsRefused(boolean registration) {
        userRegistrationFacade.activateRegistration(registerWithEmail());

        String tenantId = tenantService.getTenantIds()
            .getFirst();
        User user = getUsers(tenantId).getFirst();

        assertAccountError(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GOOGLE", EMAIL), registration),
            AccountErrorType.ACCOUNT_NOT_LINKED);

        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
        assertThat(getUsers(tenantId)).extracting(User::getAuthProvider, User::getPassword, User::getProviderId)
            .containsExactly(tuple("LOCAL", user.getPassword(), null));
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testActivePersonLinkedToAnotherProviderIsRefused(boolean registration) {
        String tenantId = register("GOOGLE", EMAIL).tenantId();

        assertAccountError(
            () -> userRegistrationFacade.signInSocialUser(createSocialUserDTO("GITHUB", EMAIL), registration),
            AccountErrorType.ACCOUNT_NOT_LINKED);

        assertThat(getUsers(tenantId)).extracting(User::getAuthProvider)
            .containsExactly("GOOGLE");
    }

    @Test
    void testEmailChangedToTheEmailOfAnotherPersonIsRefused() {
        String tenantId = register("GOOGLE", EMAIL).tenantId();

        TenantContext.runWithTenantId(tenantId, () -> {
            User user = userRepository.findAll()
                .getFirst();

            user.setEmail(OTHER_EMAIL);

            userRepository.save(user);
        });

        assertAccountError(() -> register("GITHUB", OTHER_EMAIL), AccountErrorType.ACCOUNT_NOT_LINKED);

        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
    }

    @ParameterizedTest
    @CsvSource({
        OTHER_EMAIL + ",false", OTHER_EMAIL + ",true", "unknown@example.com,false", "unknown@example.com,true"
    })
    void testLinkedPersonWithAnotherEmailReachesTheirOwnTenant(String email, boolean registration) {
        String tenantId = register("GOOGLE", EMAIL).tenantId();

        register("GITHUB", OTHER_EMAIL);

        TenantUserDTO tenantUserDTO = userRegistrationFacade.signInSocialUser(
            createSocialUserDTO("GOOGLE", email), registration);

        assertThat(tenantUserDTO.tenantId()).isEqualTo(tenantId);
        assertThat(tenantUserDTO.user()
            .getEmail()).isEqualTo(EMAIL);
        assertThat(tenantService.getTenantIds()).hasSize(2);
    }

    @ParameterizedTest
    @CsvSource({
        "false,false", "false,true", "true,false", "true,true"
    })
    void testWaitingPersonIsActivatedInTheirTenant(boolean invited, boolean registration) {
        String tenantId = register("GOOGLE", EMAIL).tenantId();

        saveUser(tenantId, OTHER_EMAIL, "activation-key", invited);

        TenantUserDTO tenantUserDTO = userRegistrationFacade.signInSocialUser(
            createSocialUserDTO("GITHUB", OTHER_EMAIL), registration);

        assertThat(tenantUserDTO.tenantId()).isEqualTo(tenantId);
        assertThat(tenantUserDTO.user()
            .isActivated()).isTrue();
        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
    }

    @Test
    void testDeactivatedPersonIsRefused() {
        String tenantId = register("GOOGLE", EMAIL).tenantId();

        saveUser(tenantId, OTHER_EMAIL, null, true);

        assertThatThrownBy(() -> register("GITHUB", OTHER_EMAIL)).isInstanceOf(RuntimeException.class)
            .isNotInstanceOf(AccountResourceException.class);

        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
    }

    @Test
    void testEmailUsedInTwoTenantsIsRefused() {
        String firstTenantId = register("GOOGLE", EMAIL).tenantId();
        String secondTenantId = register("GITHUB", OTHER_EMAIL).tenantId();

        saveUser(firstTenantId, "shared@example.com", "first-key", true);
        saveUser(secondTenantId, "shared@example.com", "second-key", true);

        assertThatThrownBy(
            () -> userRegistrationFacade.signInSocialUser(
                new SocialUserDTO("GOOGLE", "shared", "shared@example.com", null, null, null), true))
                    .isInstanceOf(IllegalStateException.class);

        assertThat(tenantService.getTenantIds()).hasSize(2);
    }

    @Test
    void testLookAlikeEmailIsRefused() {
        String tenantId = register("GOOGLE", EMAIL).tenantId();

        assertThatThrownBy(() -> register("GITHUB", EMAIL_WITH_DOTLESS_I)).isInstanceOf(IllegalStateException.class);

        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
    }

    @Test
    void testEmailThatCannotBeStoredLeavesNoTenant() {
        assertThatThrownBy(() -> register("GOOGLE", EMAIL_WITH_KELVIN_SIGN))
            .hasRootCauseInstanceOf(IllegalStateException.class);

        assertThat(tenantService.getTenantIds()).isEmpty();
    }

    @Test
    void testRefusalsSayWhyAndCreateNothing() {
        assertAccountError(() -> signIn("GOOGLE", EMAIL), AccountErrorType.ACCOUNT_NOT_FOUND);
        assertAccountError(() -> register("GOOGLE", null), AccountErrorType.EMAIL_NOT_VERIFIED);

        setSignUpEnabled(false);

        assertAccountError(() -> register("GOOGLE", EMAIL), AccountErrorType.SIGN_UP_DISABLED);

        assertThat(tenantService.getTenantIds()).isEmpty();
    }

    @Test
    void testExistingPersonSignsInWhenSignUpIsDisabled() {
        String tenantId = register("GOOGLE", EMAIL).tenantId();

        setSignUpEnabled(false);

        assertThat(signIn("GOOGLE", EMAIL).tenantId()).isEqualTo(tenantId);
    }

    @Test
    void testOldActivationLinkCreatesNoSecondTenant() {
        String activationKey = registerWithEmail();
        String tenantId = register("GOOGLE", EMAIL).tenantId();

        userRegistrationFacade.activateRegistration(activationKey);

        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
        assertThat(getUsers(tenantId)).extracting(User::getAuthProvider)
            .containsExactly("GOOGLE");
    }

    @Test
    void testRegistrationsOfOneEmailAtOnceCreateOneTenant() throws Exception {
        AtomicInteger refusalCount = new AtomicInteger();

        runAtOnce(
            () -> registerUnlessLinked("GOOGLE", refusalCount), () -> registerUnlessLinked("GITHUB", refusalCount));

        assertThat(refusalCount).hasValue(1);

        assertOneTenantWithOneAdministrator();
    }

    @Test
    void testEmailActivationAndGoogleRegistrationAtOnceCreateOneTenant() throws Exception {
        String activationKey = registerWithEmail();
        AtomicInteger refusalCount = new AtomicInteger();

        runAtOnce(() -> registerUnlessLinked("GOOGLE", refusalCount), () -> {
            userRegistrationFacade.activateRegistration(activationKey);

            return null;
        });

        assertOneTenantWithOneAdministrator();

        String tenantId = tenantService.getTenantIds()
            .getFirst();

        assertThat(getUsers(tenantId)).extracting(User::getAuthProvider)
            .containsExactly(refusalCount.get() == 0 ? "GOOGLE" : "LOCAL");
    }

    @Test
    void testSignedInPersonLinksUnlinksAndLinksAgain() {
        userRegistrationFacade.activateRegistration(registerWithEmail());

        String tenantId = tenantService.getTenantIds()
            .getFirst();

        for (int i = 0; i < 2; i++) {
            link("GOOGLE", tenantId, EMAIL);

            assertThat(signIn("GOOGLE", OTHER_EMAIL).tenantId()).isEqualTo(tenantId);

            TenantContext.runWithTenantId(tenantId, () -> userService.unlinkProvider(EMAIL));
        }

        assertAccountError(() -> signIn("GOOGLE", EMAIL), AccountErrorType.ACCOUNT_NOT_LINKED);

        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
    }

    @Test
    void testIdentityLinkedInAnotherTenantIsRefused() {
        register("GOOGLE", EMAIL);

        String tenantId = createTenantWithActiveUser(OTHER_EMAIL);

        assertAccountError(
            () -> link("GOOGLE", tenantId, OTHER_EMAIL), AccountErrorType.IDENTITY_ALREADY_LINKED);

        assertThat(getUsers(tenantId)).extracting(User::getAuthProvider)
            .containsExactly("LOCAL");
    }

    @Test
    void testPeopleOfTwoTenantsLinkingOneIdentityAtOnce() throws Exception {
        String firstTenantId = createTenantWithActiveUser(EMAIL);
        String secondTenantId = createTenantWithActiveUser(OTHER_EMAIL);
        AtomicInteger refusalCount = new AtomicInteger();

        runAtOnce(
            () -> linkUnlessLinked(firstTenantId, EMAIL, refusalCount),
            () -> linkUnlessLinked(secondTenantId, OTHER_EMAIL, refusalCount));

        assertThat(refusalCount).hasValue(1);
        assertThat(tenantService.getTenantIdsByUserProvider("GOOGLE", "GOOGLE-1")).hasSize(1);
    }

    private static void assertAccountError(ThrowingCallable throwingCallable, AccountErrorType accountErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey()).isEqualTo(accountErrorType.getErrorKey()));
    }

    private void assertOneTenantWithOneAdministrator() {
        List<String> tenantIds = tenantService.getTenantIds();

        assertThat(tenantIds).hasSize(1);
        assertThat(getUsers(tenantIds.getFirst())).hasSize(1);
        assertThat(countActiveAdministrators(tenantIds.getFirst())).isEqualTo(1);
    }

    private int countActiveAdministrators(String tenantId) {
        return TenantContext.callWithTenantId(
            tenantId, () -> userRepository.findActiveUserIdsByAuthorityName(AuthorityConstants.ADMIN)
                .size());
    }

    private static SocialUserDTO createSocialUserDTO(String authProvider, @Nullable String email) {
        return new SocialUserDTO(authProvider, authProvider + "-1", email, null, null, null);
    }

    private String createTenantWithActiveUser(String email) {
        String tenantId = tenantService.createTenant();

        saveUser(tenantId, email, null, false);

        TenantContext.runWithTenantId(tenantId, () -> {
            User user = userRepository.findAll()
                .getFirst();

            user.setActivated(true);

            userRepository.save(user);
        });

        return tenantId;
    }

    private void deleteAll() {
        for (String tenantId : tenantService.getTenantIds()) {
            tenantService.deleteTenant(tenantId);
        }

        userRepository.deleteAll();

        setSignUpEnabled(true);
    }

    private List<User> getUsers(String tenantId) {
        return TenantContext.callWithTenantId(tenantId, () -> List.copyOf(userRepository.findAll()));
    }

    private TenantUserDTO link(String authProvider, String tenantId, String login) {
        return userRegistrationFacade.linkSocialUser(createSocialUserDTO(authProvider, EMAIL), tenantId, login);
    }

    private @Nullable TenantUserDTO linkUnlessLinked(String tenantId, String login, AtomicInteger refusalCount) {
        try {
            return link("GOOGLE", tenantId, login);
        } catch (AccountResourceException accountResourceException) {
            assertThat(accountResourceException.getErrorKey())
                .isEqualTo(AccountErrorType.IDENTITY_ALREADY_LINKED.getErrorKey());

            refusalCount.incrementAndGet();

            return null;
        }
    }

    private TenantUserDTO register(String authProvider, @Nullable String email) {
        return userRegistrationFacade.signInSocialUser(createSocialUserDTO(authProvider, email), true);
    }

    private @Nullable TenantUserDTO registerUnlessLinked(String authProvider, AtomicInteger refusalCount) {
        try {
            return register(authProvider, EMAIL);
        } catch (AccountResourceException accountResourceException) {
            assertThat(accountResourceException.getErrorKey())
                .isEqualTo(AccountErrorType.ACCOUNT_NOT_LINKED.getErrorKey());

            refusalCount.incrementAndGet();

            return null;
        }
    }

    private String registerWithEmail() {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(EMAIL);
        userDTO.setLogin(EMAIL);

        return userService.registerUser(userDTO, PASSWORD)
            .getActivationKey();
    }

    private static void runAtOnce(Callable<?> firstCallable, Callable<?> secondCallable) throws Exception {
        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            List<Future<Object>> futures = List.of(
                executorService.submit(() -> {
                    cyclicBarrier.await();

                    return firstCallable.call();
                }),
                executorService.submit(() -> {
                    cyclicBarrier.await();

                    return secondCallable.call();
                }));

            for (Future<Object> future : futures) {
                future.get();
            }
        }
    }

    private void saveUser(String tenantId, String email, @Nullable String activationKey, boolean invited) {
        User user = new User();

        user.setActivated(false);
        user.setActivationKey(activationKey);
        user.setEmail(email);
        user.setInvited(invited);
        user.setLogin(email);
        user.setPassword("x".repeat(60));

        TenantContext.runWithTenantId(tenantId, () -> userRepository.save(user));
    }

    private void setSignUpEnabled(boolean enabled) {
        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setEnabled(enabled);
    }

    private TenantUserDTO signIn(String authProvider, @Nullable String email) {
        return userRegistrationFacade.signInSocialUser(createSocialUserDTO(authProvider, email), false);
    }
}
