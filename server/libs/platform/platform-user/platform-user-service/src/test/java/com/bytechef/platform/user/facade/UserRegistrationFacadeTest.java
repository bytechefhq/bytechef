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
import static org.mockito.Mockito.when;

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.service.TenantService;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class UserRegistrationFacadeTest {

    private static final String ACTIVATION_KEY = "activation-key";
    private static final String EMAIL = "newuser@example.com";
    private static final String TENANT_ID = "000001";

    private TenantService tenantService;
    private User user;
    private UserRegistrationFacade userRegistrationFacade;
    private UserService userService;

    @BeforeEach
    void setUp() {
        tenantService = mock(TenantService.class);
        userService = mock(UserService.class);

        user = new User();

        user.setEmail(EMAIL);

        when(tenantService.createTenant()).thenReturn(TENANT_ID);
        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(userService.activateRegistration(eq(ACTIVATION_KEY), any())).thenAnswer(invocation -> {
            Consumer<User> activatedUserConsumer = invocation.getArgument(1);

            activatedUserConsumer.accept(user);

            return Optional.of(user);
        });

        userRegistrationFacade = new UserRegistrationFacadeImpl(tenantService, userService);
    }

    @Test
    void testActivateRegistrationCreatesNoTenantWhenOneHoldsTheEmail() {
        when(tenantService.tenantIdsByUserEmailExist(EMAIL)).thenReturn(true);

        assertThat(userRegistrationFacade.activateRegistration(ACTIVATION_KEY)).contains(user);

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
                .until(() -> secondThread.getState() == Thread.State.WAITING);

            verify(userService).activateRegistration(eq(ACTIVATION_KEY), any());
        } finally {
            tenantCreationReleasedLatch.countDown();
        }

        firstThread.join(Duration.ofSeconds(10));
        secondThread.join(Duration.ofSeconds(10));

        verify(userService, times(2)).activateRegistration(eq(ACTIVATION_KEY), any());
    }
}
