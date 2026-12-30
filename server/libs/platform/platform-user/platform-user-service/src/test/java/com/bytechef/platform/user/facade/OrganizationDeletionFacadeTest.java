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
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.exception.InvalidPasswordException;
import com.bytechef.platform.user.exception.OrganizationDeletionConfirmationException;
import com.bytechef.platform.user.exception.OrganizationDeletionNotAvailableException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.service.TenantDeletionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@SuppressFBWarnings("HARD_CODE_PASSWORD")
class OrganizationDeletionFacadeTest {

    private static final String EMAIL = "admin@example.com";
    private static final String PASSWORD = "Password1";
    private static final String TENANT_ID = "000001";

    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private OrganizationDeletionFacade organizationDeletionFacade;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TenantDeletionService tenantDeletionService;

    private final User user = new User();

    @Mock
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.Tenant tenant = applicationProperties.getTenant();

        tenant.setMode(ApplicationProperties.Tenant.Mode.MULTI);

        ApplicationProperties.Tenant.Deletion deletion = tenant.getDeletion();

        deletion.setEnabled(true);
        deletion.setGracePeriod(Duration.ofDays(10));

        user.setAuthProvider("LOCAL");
        user.setEmail(EMAIL);
        user.setLogin("admin");
        user.setPassword("encoded");

        when(passwordEncoder.matches(PASSWORD, "encoded")).thenReturn(true);
        when(userService.getCurrentUser()).thenReturn(user);
        when(tenantDeletionService.markPendingDeletion(any(), any(), any())).thenReturn(true);

        organizationDeletionFacade = createFacade(tenantDeletionService);

        TenantContext.setCurrentTenantId(TENANT_ID);
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testRequestDeletionMarksTheTenantUntilTheEndOfTheGracePeriod() {
        Instant purgeAfter = requestDeletion(" Admin@Example.com ", PASSWORD);

        Instant expectedPurgeAfter = Instant.now()
            .plus(Duration.ofDays(10));

        assertThat(purgeAfter).isCloseTo(expectedPurgeAfter, within(1, ChronoUnit.MINUTES));

        verify(tenantDeletionService).markPendingDeletion(TENANT_ID, "admin", purgeAfter);
    }

    @Test
    void testRequestDeletionReturnsTheDateOfAnEarlierRequest() {
        Instant purgeAfter = Instant.parse("2027-01-01T00:00:00Z");

        TenantDeletion tenantDeletion = mock(TenantDeletion.class);

        when(tenantDeletion.purgeAfter()).thenReturn(purgeAfter);
        when(tenantDeletionService.markPendingDeletion(eq(TENANT_ID), any(), any())).thenReturn(false);
        when(tenantDeletionService.fetchTenantDeletion(TENANT_ID)).thenReturn(Optional.of(tenantDeletion));

        assertThat(requestDeletion(EMAIL, PASSWORD)).isEqualTo(purgeAfter);
    }

    @Test
    void testRequestDeletionNeedsTheEmailAndThePassword() {
        for (String confirmation : new String[] {
            null, "", "admin", "other@example.com"
        }) {
            assertThatThrownBy(() -> requestDeletion(confirmation, PASSWORD))
                .isInstanceOf(OrganizationDeletionConfirmationException.class);
        }

        for (String password : new String[] {
            null, "", "Password2"
        }) {
            assertThatThrownBy(() -> requestDeletion(EMAIL, password)).isInstanceOf(InvalidPasswordException.class);
        }

        verify(tenantDeletionService, never()).markPendingDeletion(any(), any(), any());
    }

    @Test
    void testRequestDeletionNeedsTheLoginWhenThereIsNoEmail() {
        user.setEmail(null);

        assertThatThrownBy(() -> requestDeletion(null, PASSWORD))
            .isInstanceOf(OrganizationDeletionConfirmationException.class);

        requestDeletion("admin", PASSWORD);

        verify(tenantDeletionService).markPendingDeletion(eq(TENANT_ID), eq("admin"), any());
    }

    @Test
    void testRequestDeletionNeedsNoPasswordFromAnIdentityProviderUser() {
        user.setAuthProvider("GOOGLE");

        requestDeletion(EMAIL, null);

        verify(tenantDeletionService).markPendingDeletion(eq(TENANT_ID), eq("admin"), any());
    }

    @Test
    void testRequestDeletionIsRefusedWhereItIsNotAvailable() {
        TenantContext.setCurrentTenantId(TenantContext.DEFAULT_TENANT_ID);

        assertThatThrownBy(() -> requestDeletion(EMAIL, PASSWORD))
            .isInstanceOf(OrganizationDeletionNotAvailableException.class);

        TenantContext.setCurrentTenantId(TENANT_ID);

        organizationDeletionFacade = createFacade(null);

        assertThatThrownBy(() -> requestDeletion(EMAIL, PASSWORD))
            .isInstanceOf(OrganizationDeletionNotAvailableException.class);

        organizationDeletionFacade = createFacade(tenantDeletionService);

        ApplicationProperties.Tenant tenant = applicationProperties.getTenant();

        tenant.setMode(ApplicationProperties.Tenant.Mode.SINGLE);

        assertThatThrownBy(() -> requestDeletion(EMAIL, PASSWORD))
            .isInstanceOf(OrganizationDeletionNotAvailableException.class);

        tenant.setMode(ApplicationProperties.Tenant.Mode.MULTI);

        ApplicationProperties.Tenant.Deletion deletion = tenant.getDeletion();

        deletion.setEnabled(false);

        assertThatThrownBy(() -> requestDeletion(EMAIL, PASSWORD))
            .isInstanceOf(OrganizationDeletionNotAvailableException.class);

        verify(tenantDeletionService, never()).markPendingDeletion(any(), any(), any());
    }

    @SuppressWarnings("unchecked")
    private OrganizationDeletionFacade createFacade(@Nullable TenantDeletionService tenantDeletionService) {
        ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider = mock(ObjectProvider.class);

        when(tenantDeletionServiceProvider.getIfAvailable()).thenReturn(tenantDeletionService);

        return new OrganizationDeletionFacadeImpl(
            applicationProperties, passwordEncoder, tenantDeletionServiceProvider, userService);
    }

    private Instant requestDeletion(@Nullable String confirmation, @Nullable String password) {
        return organizationDeletionFacade.requestDeletion(confirmation, password);
    }
}
