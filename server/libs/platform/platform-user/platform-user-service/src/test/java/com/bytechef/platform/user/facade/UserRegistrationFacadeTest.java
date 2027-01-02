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
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.exception.InvalidEmailException;
import com.bytechef.platform.user.exception.InvalidPasswordException;
import com.bytechef.platform.user.exception.LoginAlreadyUsedException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.webhook.SignUpWebhook;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class UserRegistrationFacadeTest {

    private static final String ACTIVATION_KEY = "activation-key";
    private static final String EMAIL = "newuser@example.com";
    private static final String LOGIN = "newuser";
    private static final String PASSWORD = "Password1";
    private static final String TENANT_ID = "000001";

    private ApplicationProperties applicationProperties;
    private MailService mailService;
    private SignUpWebhook signUpWebhook;
    private TenantService tenantService;
    private User user;
    private InMemoryLockProvider lockProvider;
    private UserRegistrationFacade userRegistrationFacade;
    private UserService userService;

    @BeforeEach
    void setUp() {
        applicationProperties = new ApplicationProperties();

        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setActivationRequired(true);
        signUp.setEnabled(true);

        lockProvider = new InMemoryLockProvider();
        mailService = mock(MailService.class);
        signUpWebhook = mock(SignUpWebhook.class);
        tenantService = mock(TenantService.class);
        userService = mock(UserService.class);

        user = new User();

        user.setActivationKey(ACTIVATION_KEY);
        user.setEmail(EMAIL);

        when(signUpWebhook.isEmailDomainValid(EMAIL)).thenReturn(true);
        when(tenantService.createTenant()).thenReturn(TENANT_ID);
        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(userService.isRegistrationPending(ACTIVATION_KEY)).thenReturn(true);
        when(userService.activateRegistration(eq(ACTIVATION_KEY), any())).thenAnswer(invocation -> {
            Consumer<User> activatedUserConsumer = invocation.getArgument(1);

            activatedUserConsumer.accept(user);

            return Optional.of(user);
        });

        userRegistrationFacade = new UserRegistrationFacadeImpl(
            applicationProperties, mailService, signUpWebhook, tenantService,
            new UserRegistrationLock(lockProvider), userService);
    }

    @Test
    void testAcceptInvitationRunsInTheTenantOfTheInvitation() {
        List<String> tenantIds = new ArrayList<>();

        when(tenantService.getTenantIdByUserActivationKey(ACTIVATION_KEY)).thenReturn(TENANT_ID);
        when(userService.activateInvitation(ACTIVATION_KEY, PASSWORD)).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return Optional.of(user);
        });

        userRegistrationFacade.acceptInvitation(ACTIVATION_KEY, PASSWORD);

        assertThat(tenantIds).containsExactly(TENANT_ID);
    }

    @Test
    void testAcceptInvitationWithAKeyNoTenantHolds() {
        assertAccountError(
            () -> userRegistrationFacade.acceptInvitation(ACTIVATION_KEY, PASSWORD), AccountErrorType.USER_NOT_FOUND);

        verify(userService, never()).activateInvitation(any(), any());
    }

    @Test
    void testAcceptInvitationWithAnInvalidPasswordLooksUpNoKey() {
        assertThatThrownBy(() -> userRegistrationFacade.acceptInvitation(ACTIVATION_KEY, "short"))
            .isInstanceOf(InvalidPasswordException.class);

        verifyNoInteractions(tenantService, userService);
    }

    @Test
    void testActivateRegistrationCreatesNoTenantWhenOneHoldsTheEmail() {
        when(tenantService.tenantIdsByUserEmailExist(EMAIL)).thenReturn(true);

        userRegistrationFacade.activateRegistration(ACTIVATION_KEY);

        verify(tenantService, never()).createTenant();
        verify(userService, never()).save(any(User.class));
    }

    @Test
    void testActivateRegistrationKeepsTheSaveFailureWhenDeletingTheTenantFails() {
        IllegalStateException deleteException = new IllegalStateException("Tenant could not be deleted");
        IllegalStateException saveException = new IllegalStateException("Tenant user could not be saved");

        doThrow(saveException).when(userService)
            .save(user);
        doThrow(deleteException).when(tenantService)
            .deleteTenant(TENANT_ID);

        assertThatThrownBy(() -> userRegistrationFacade.activateRegistration(ACTIVATION_KEY))
            .hasSuppressedException(deleteException)
            .hasStackTraceContaining(saveException.getMessage());
    }

    @Test
    void testActivateRegistrationWaitsOutsideTheServiceWhileATenantIsCreated() throws Exception {
        CountDownLatch tenantCreationStartedLatch = new CountDownLatch(1);
        CountDownLatch tenantCreationReleasedLatch = new CountDownLatch(1);

        when(tenantService.createTenant()).thenAnswer(invocation -> {
            tenantCreationStartedLatch.countDown();

            assertThat(tenantCreationReleasedLatch.await(30, TimeUnit.SECONDS)).isTrue();

            return TENANT_ID;
        });

        Thread firstThread = new Thread(() -> userRegistrationFacade.activateRegistration(ACTIVATION_KEY));
        Thread secondThread = new Thread(() -> userRegistrationFacade.activateRegistration(ACTIVATION_KEY));

        try {
            firstThread.start();

            assertThat(tenantCreationStartedLatch.await(10, TimeUnit.SECONDS)).isTrue();

            secondThread.start();

            await().atMost(Duration.ofSeconds(10))
                .until(() -> secondThread.getState() == Thread.State.TIMED_WAITING);

            verify(userService).activateRegistration(eq(ACTIVATION_KEY), any());
        } finally {
            tenantCreationReleasedLatch.countDown();
        }

        firstThread.join(Duration.ofSeconds(10));
        secondThread.join(Duration.ofSeconds(10));

        verify(userService, times(2)).activateRegistration(eq(ACTIVATION_KEY), any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testActivateRegistrationWithAnUnknownKeyTakesNoLock(boolean multiTenantEnabled) {
        when(tenantService.isMultiTenantEnabled()).thenReturn(multiTenantEnabled);

        assertAccountError(
            () -> userRegistrationFacade.activateRegistration("unknown-key"), AccountErrorType.USER_NOT_FOUND);

        assertThat(lockProvider.lockCount).hasValue(0);

        userRegistrationFacade.activateRegistration(ACTIVATION_KEY);

        assertThat(lockProvider.lockCount).hasValue(1);
    }

    @Test
    void testRegisterUserActivatesTheUserWhenActivationIsNotRequired() {
        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setActivationRequired(false);

        AdminUserDTO userDTO = createUserDTO();

        when(userService.registerUser(userDTO, PASSWORD)).thenReturn(user);

        userRegistrationFacade.registerUser(userDTO, PASSWORD);

        verify(userService).activateRegistration(eq(ACTIVATION_KEY), any());
        verifyNoInteractions(mailService);
    }

    @Test
    void testRegisterUserMailsTheActivationLink() {
        AdminUserDTO userDTO = createUserDTO();

        when(userService.registerUser(userDTO, PASSWORD)).thenReturn(user);

        userRegistrationFacade.registerUser(userDTO, PASSWORD);

        verify(mailService).sendActivationEmail(user);
        verify(userService, never()).activateRegistration(any(), any());
    }

    @Test
    void testRegisterUserWhenTheWebhookRefusesTheEmail() {
        when(signUpWebhook.isEmailDomainValid(EMAIL)).thenReturn(false);

        assertThatThrownBy(() -> userRegistrationFacade.registerUser(createUserDTO(), PASSWORD))
            .isInstanceOf(InvalidEmailException.class);

        verify(userService, never()).registerUser(any(), any());
    }

    @Test
    void testRegisterUserWithALoginOrEmailOfAnotherTenant() {
        AdminUserDTO userDTO = createUserDTO();

        when(tenantService.tenantIdsByUserEmailExist(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> userRegistrationFacade.registerUser(userDTO, PASSWORD))
            .isInstanceOf(EmailAlreadyUsedException.class);

        when(tenantService.tenantIdsByUserLoginExist(LOGIN)).thenReturn(true);

        assertThatThrownBy(() -> userRegistrationFacade.registerUser(userDTO, PASSWORD))
            .isInstanceOf(LoginAlreadyUsedException.class);

        verify(userService, never()).registerUser(any(), any());
    }

    @Test
    void testRegisterUserWhenSignUpIsDisabled() {
        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setEnabled(false);

        assertAccountError(
            () -> userRegistrationFacade.registerUser(createUserDTO(), PASSWORD), AccountErrorType.SIGN_UP_DISABLED);

        when(tenantService.isMultiTenantEnabled()).thenReturn(false);
        when(userService.countActiveUsers()).thenReturn(1L);

        assertAccountError(
            () -> userRegistrationFacade.registerUser(createUserDTO(), PASSWORD), AccountErrorType.SIGN_UP_DISABLED);

        verify(userService, never()).registerUser(any(), any());
    }

    @Test
    void testRegisterTheFirstUserWhenSignUpIsDisabled() {
        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setEnabled(false);

        AdminUserDTO userDTO = createUserDTO();

        when(tenantService.isMultiTenantEnabled()).thenReturn(false);
        when(userService.registerUser(userDTO, PASSWORD)).thenReturn(user);

        userRegistrationFacade.registerUser(userDTO, PASSWORD);

        verify(mailService).sendActivationEmail(user);
    }

    private static void assertAccountError(ThrowingCallable throwingCallable, AccountErrorType accountErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey()).isEqualTo(accountErrorType.getErrorKey()));
    }

    private static AdminUserDTO createUserDTO() {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(EMAIL);
        userDTO.setLogin(LOGIN);

        return userDTO;
    }

    private static class InMemoryLockProvider implements LockProvider {

        private final AtomicInteger lockCount = new AtomicInteger();
        private final Semaphore semaphore = new Semaphore(1);

        @Override
        public Optional<SimpleLock> lock(LockConfiguration lockConfiguration) {
            if (!semaphore.tryAcquire()) {
                return Optional.empty();
            }

            lockCount.incrementAndGet();

            return Optional.of(semaphore::release);
        }
    }
}
