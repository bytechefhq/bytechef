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

import static com.bytechef.platform.user.web.rest.MultiTenantAccountControllerIntTest.MultiTenantAccountControllerConfiguration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.tenant.multi.sql.MultiTenantDataSource;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.repository.PersistentTokenRepository;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.scheduler.UserCleanupScheduler;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.web.rest.config.UserIntTestConfiguration;
import com.bytechef.platform.user.web.rest.config.UserIntTestConfigurationSharedMocks;
import com.bytechef.platform.user.web.rest.vm.KeyAndPasswordVM;
import com.bytechef.platform.user.web.rest.vm.ManagedUserVM;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.service.TenantService;
import com.zaxxer.hikari.HikariDataSource;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for the {@link AccountController} REST controller.
 *
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc
@SpringBootTest(
    classes = {
        UserIntTestConfiguration.class, MultiTenantAccountControllerConfiguration.class
    }, properties = {
        "bytechef.tenant.mode=multi", "bytechef.edition=EE", "spring.main.allow-bean-definition-overriding=true"
    })
@UserIntTestConfigurationSharedMocks
@SuppressFBWarnings("HARD_CODE_PASSWORD")
class MultiTenantAccountControllerIntTest {

    @Autowired
    private ApplicationProperties applicationProperties;

    @MockitoBean
    private MailService mailService;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PersistentTokenRepository persistentTokenRepository;

    @Autowired
    private MockMvc restAccountMockMvc;

    @MockitoSpyBean
    private TenantService tenantService;

    @Autowired
    private UserRepository userRepository;

    @MockitoSpyBean
    private UserService userService;

    @AfterAll
    static void afterAll() {
        TenantContext.resetCurrentTenantId();
    }

    @BeforeEach
    void beforeEach() {
        setActivationRequired(true);

        List<String> tenantIds = tenantService.getTenantIds();

        for (String tenantId : tenantIds) {
            tenantService.deleteTenant(tenantId);
        }

        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testRegisterDuplicateEmail() throws Exception {
        // First user
        ManagedUserVM firstUser = new ManagedUserVM();

        firstUser.setLogin("test-register-duplicate-email");
        firstUser.setPassword("Password1");
        firstUser.setFirstName("Alice");
        firstUser.setLastName("Test");
        firstUser.setEmail("test-register-duplicate-email@example.com");
        firstUser.setImageUrl("http://placehold.it/50x50");
        firstUser.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        firstUser.setAuthorities(Collections.singleton(AuthorityConstants.USER));

        // Register first user
        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(firstUser))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUser1Optional = userRepository.findByLogin("test-register-duplicate-email");

        assertThat(testUser1Optional).isPresent();

        // Duplicate email, different login
        ManagedUserVM secondUser = new ManagedUserVM();

        secondUser.setLogin("test-register-duplicate-email-2");
        secondUser.setPassword(firstUser.getPassword());
        secondUser.setFirstName(firstUser.getFirstName());
        secondUser.setLastName(firstUser.getLastName());
        secondUser.setEmail(firstUser.getEmail());
        secondUser.setImageUrl(firstUser.getImageUrl());
        secondUser.setLangKey(firstUser.getLangKey());
        secondUser.setAuthorities(new HashSet<>(firstUser.getAuthorities()));

        // Register second (non activated) user
        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(secondUser))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUser2Optional = userRepository.findByLogin("test-register-duplicate-email");

        assertThat(testUser2Optional).isEmpty();

        Optional<User> testUser3Optional = userRepository.findByLogin("test-register-duplicate-email-2");

        assertThat(testUser3Optional).isPresent();

        // Duplicate email - with uppercase email address
        ManagedUserVM userWithUpperCaseEmail = new ManagedUserVM();

        userWithUpperCaseEmail.setId(firstUser.getId());
        userWithUpperCaseEmail.setLogin("test-register-duplicate-email-3");
        userWithUpperCaseEmail.setPassword(firstUser.getPassword());
        userWithUpperCaseEmail.setFirstName(firstUser.getFirstName());
        userWithUpperCaseEmail.setLastName(firstUser.getLastName());
        userWithUpperCaseEmail.setEmail("TEST-register-duplicate-email@example.com");
        userWithUpperCaseEmail.setImageUrl(firstUser.getImageUrl());
        userWithUpperCaseEmail.setLangKey(firstUser.getLangKey());
        userWithUpperCaseEmail.setAuthorities(new HashSet<>(firstUser.getAuthorities()));

        // Register third (not activated) user
        restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(userWithUpperCaseEmail))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUser4Optional = userRepository.findByLogin("test-register-duplicate-email-3");

        assertThat(testUser4Optional).isPresent();

        User testUser4 = testUser4Optional.orElseThrow();

        assertThat(testUser4.getEmail()).isEqualTo("test-register-duplicate-email@example.com");

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", testUser4.getActivationKey()))
            .andExpect(status().isOk());

        // Register 4th (already activated) user
        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(secondUser))
                    .with(csrf()))
            .andExpect(status().is4xxClientError());
    }

    @Test
    void testRegisterValid() throws Exception {
        ManagedUserVM validUser = new ManagedUserVM();

        validUser.setLogin("test-register-valid");
        validUser.setPassword("Password1");
        validUser.setFirstName("Alice");
        validUser.setLastName("Test");
        validUser.setEmail("test-register-valid@example.com");
        validUser.setImageUrl("http://placehold.it/50x50");
        validUser.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        validUser.setAuthorities(Collections.singleton(AuthorityConstants.USER));

        assertThat(userRepository.findByLogin("test-register-valid")).isEmpty();

        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(validUser))
                    .with(csrf()))
            .andExpect(status().isCreated());

        assertThat(userRepository.findByLogin("test-register-valid")).isPresent();
    }

    @Test
    void testFinishPasswordReset() throws Exception {
        User user = new User();

        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setLogin("finish-password-reset");
        user.setEmail("finish-password-reset@example.com");

        restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(user))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUserOptional = userRepository.findByLogin("finish-password-reset");

        assertThat(testUserOptional).isPresent();

        User testUser = testUserOptional.orElseThrow();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", testUser.getActivationKey()))
            .andExpect(status().isOk());

        String resetKey = TenantContext.callWithTenantId("000001", () -> {
            User updatedUser = userRepository.findByLogin(user.getLogin())
                .orElseThrow();

            Instant now = Instant.now();

            updatedUser.setResetDate(now.plusSeconds(60));
            updatedUser.setResetKey("reset key");

            userService.save(updatedUser);

            return updatedUser.getResetKey();
        });

        KeyAndPasswordVM keyAndPassword = new KeyAndPasswordVM();

        keyAndPassword.setKey(resetKey);
        keyAndPassword.setNewPassword("NewPassword1");

        restAccountMockMvc
            .perform(
                post("/api/account/reset-password/finish")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(keyAndPassword))
                    .with(csrf()))
            .andExpect(status().isOk());

        TenantContext.runWithTenantId("000001", () -> {
            User updatedUser = userRepository.findByLogin(user.getLogin())
                .orElse(null);

            assertThat(passwordEncoder.matches(keyAndPassword.getNewPassword(), updatedUser.getPassword())).isTrue();
        });
    }

    @Test
    void testFinishPasswordResetWrongKey() throws Exception {
        KeyAndPasswordVM keyAndPassword = new KeyAndPasswordVM();

        keyAndPassword.setKey("wrong reset key");
        keyAndPassword.setNewPassword("NewPassword1");

        restAccountMockMvc
            .perform(
                post("/api/account/reset-password/finish")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(keyAndPassword))
                    .with(csrf()))
            .andExpect(status().isInternalServerError());
    }

    @Test
    void testActivateAccount() throws Exception {
        final String activationKey = "some activation key";

        final User user = new User();

        user.setLogin("activate-account");
        user.setEmail("activate-account@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey(activationKey);

        userRepository.save(user);

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", activationKey))
            .andExpect(status().isOk());

        TenantContext.runWithTenantId("000001", () -> {
            User updatedUser = userRepository.findByLogin(user.getLogin())
                .orElse(null);

            assertThat(updatedUser.isActivated()).isTrue();
        });
    }

    @Test
    void testActivateAccountKeepsSignUpPendingWhenTenantCreationFails() throws Exception {
        User user = savePendingSignUp("tenant-creation-fails", "create-fails-key");

        doThrow(new IllegalStateException("Tenant schema could not be created"))
            .doCallRealMethod()
            .when(tenantService)
            .createTenant();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
            .andExpect(status().isInternalServerError());

        assertSignUpPending(user);
        assertThat(tenantService.getTenantIds()).isEmpty();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
            .andExpect(status().isOk());

        assertSignUpActivatedWithTenant(user);
    }

    @Test
    void testActivateAccountDropsTenantWhenSavingTenantUserFails() throws Exception {
        User user = savePendingSignUp("tenant-user-save-fails", "save-fails-key");

        doThrow(new IllegalStateException("Tenant user could not be saved"))
            .doCallRealMethod()
            .when(userService)
            .save(any(User.class));

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
            .andExpect(status().isInternalServerError());

        assertSignUpPending(user);
        assertThat(tenantService.getTenantIds()).isEmpty();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
            .andExpect(status().isOk());

        assertSignUpActivatedWithTenant(user);
    }

    @Test
    void testActivateAccountUsesTheTenantThatAlreadyHoldsTheEmail() throws Exception {
        User user = savePendingSignUp("tenant-holds-email", "tenant-holds-key");

        String tenantId = tenantService.createTenant();

        User tenantUser = new User();

        tenantUser.setLogin(user.getLogin());
        tenantUser.setEmail(user.getEmail());
        tenantUser.setPassword(user.getPassword());
        tenantUser.setActivated(true);

        TenantContext.runWithTenantId(tenantId, () -> userRepository.save(tenantUser));

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
            .andExpect(status().isOk());

        assertSignUpActivatedWithTenant(user);
    }

    @Test
    void testConcurrentActivationsCreateOneTenant() throws Exception {
        User user = savePendingSignUp("concurrent-activation", "concurrent-key");

        CountDownLatch tenantCreationStartedLatch = new CountDownLatch(1);
        CountDownLatch secondActivationStartedLatch = new CountDownLatch(1);

        doAnswer(invocation -> {
            tenantCreationStartedLatch.countDown();

            assertThat(secondActivationStartedLatch.await(30, TimeUnit.SECONDS)).isTrue();

            return invocation.callRealMethod();
        }).when(tenantService)
            .createTenant();

        List<Integer> statuses;

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<Integer> firstActivation = executorService.submit(() -> performActivation(user));

            assertThat(tenantCreationStartedLatch.await(30, TimeUnit.SECONDS)).isTrue();

            Future<Integer> secondActivation = executorService.submit(() -> performActivation(user));

            await().atMost(Duration.ofSeconds(20))
                .untilAsserted(
                    () -> verify(tenantService, times(2)).getTenantIdByUserActivationKey(user.getActivationKey()));

            secondActivationStartedLatch.countDown();

            statuses = List.of(firstActivation.get(60, TimeUnit.SECONDS), secondActivation.get(60, TimeUnit.SECONDS));
        }

        assertThat(statuses).containsExactlyInAnyOrder(200, 500);

        verify(tenantService).createTenant();

        assertSignUpActivatedWithTenant(user);
    }

    @Test
    void testActivateRegistrationWaitsForTheRowLockOfAnotherActivation() throws Exception {
        User user = savePendingSignUp("row-lock-activation", "row-lock-key");

        AtomicInteger consumerCallCount = new AtomicInteger();
        CountDownLatch consumerStartedLatch = new CountDownLatch(1);
        CountDownLatch secondActivationBlockedLatch = new CountDownLatch(1);

        Consumer<User> activatedUserConsumer = activatedUser -> {
            consumerCallCount.incrementAndGet();
            consumerStartedLatch.countDown();

            await().atMost(Duration.ofSeconds(30))
                .until(() -> secondActivationBlockedLatch.getCount() == 0);
        };

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<Optional<User>> firstActivation = executorService.submit(
                () -> userService.activateRegistration(user.getActivationKey(), activatedUserConsumer));

            assertThat(consumerStartedLatch.await(30, TimeUnit.SECONDS)).isTrue();

            Future<Optional<User>> secondActivation = executorService.submit(
                () -> userService.activateRegistration(user.getActivationKey(), activatedUserConsumer));

            awaitBlockedBackend();

            secondActivationBlockedLatch.countDown();

            assertThat(firstActivation.get(60, TimeUnit.SECONDS)).isPresent();
            assertThat(secondActivation.get(60, TimeUnit.SECONDS)).isEmpty();
        }

        assertThat(consumerCallCount).hasValue(1);
    }

    @Test
    void testRegisterDuringActivationKeepsTheActivatedSignUp() throws Exception {
        User user = savePendingSignUp("register-during-activation", "register-during-key");

        ManagedUserVM repeatedSignUp = new ManagedUserVM();

        repeatedSignUp.setLogin(user.getLogin());
        repeatedSignUp.setEmail(user.getEmail());
        repeatedSignUp.setPassword("Password2");

        AtomicInteger registerStatus = new AtomicInteger();

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            doAnswer(invocation -> {
                Future<Integer> registration = executorService.submit(() -> performRegistration(repeatedSignUp));

                registerStatus.set(registration.get(20, TimeUnit.SECONDS));

                return invocation.callRealMethod();
            }).when(tenantService)
                .createTenant();

            restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
                .andExpect(status().isOk());
        }

        assertThat(registerStatus).hasValue(400);

        assertSignUpActivatedWithTenant(user);
    }

    @Test
    void testActivateAccountOfTenantUser() throws Exception {
        String tenantId = tenantService.createTenant();

        User user = new User();

        user.setLogin("activate-tenant-user@example.com");
        user.setEmail("activate-tenant-user@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey("tenant-activation-1");

        TenantContext.runWithTenantId(tenantId, () -> userRepository.save(user));

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
            .andExpect(status().isOk());

        TenantContext.runWithTenantId(tenantId, () -> {
            User updatedUser = userRepository.findByLogin(user.getLogin())
                .orElseThrow();

            assertThat(updatedUser.isActivated()).isTrue();
            assertThat(updatedUser.getActivationKey()).isNull();
        });

        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
    }

    @Test
    void testAcceptInvitationOfTenantUser() throws Exception {
        String tenantId = tenantService.createTenant();

        User user = new User();

        user.setLogin("accept-invitation@example.com");
        user.setEmail("accept-invitation@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey("tenant-invitation-1");
        user.setInvited(true);

        TenantContext.runWithTenantId(tenantId, () -> userRepository.save(user));

        KeyAndPasswordVM keyAndPassword = new KeyAndPasswordVM();

        keyAndPassword.setKey(user.getActivationKey());
        keyAndPassword.setNewPassword("NewPassword1");

        restAccountMockMvc
            .perform(
                post("/api/account/accept-invitation")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(keyAndPassword))
                    .with(csrf()))
            .andExpect(status().isOk());

        TenantContext.runWithTenantId(tenantId, () -> {
            User updatedUser = userRepository.findByLogin(user.getLogin())
                .orElseThrow();

            assertThat(updatedUser.isActivated()).isTrue();
            assertThat(updatedUser.getActivationKey()).isNull();
            assertThat(passwordEncoder.matches(keyAndPassword.getNewPassword(), updatedUser.getPassword())).isTrue();
        });

        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
    }

    @Test
    void testActivateAccountRefusesAnInvitationKeyOfTenantUser() throws Exception {
        String tenantId = tenantService.createTenant();

        User user = new User();

        user.setLogin("activate-invitation@example.com");
        user.setEmail("activate-invitation@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey("tenant-invitation-2");
        user.setInvited(true);

        TenantContext.runWithTenantId(tenantId, () -> userRepository.save(user));

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
            .andExpect(status().isInternalServerError());

        TenantContext.runWithTenantId(tenantId, () -> {
            User unchangedUser = userRepository.findByLogin(user.getLogin())
                .orElseThrow();

            assertThat(unchangedUser.isActivated()).isFalse();
            assertThat(unchangedUser.getActivationKey()).isEqualTo("tenant-invitation-2");
        });

        assertThat(tenantService.getTenantIds()).containsExactly(tenantId);
    }

    @Test
    void testAcceptInvitationRefusesAPendingSignUp() throws Exception {
        User user = new User();

        user.setLogin("pending-sign-up@example.com");
        user.setEmail("pending-sign-up@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey("sign-up-activation-1");

        userRepository.save(user);

        KeyAndPasswordVM keyAndPassword = new KeyAndPasswordVM();

        keyAndPassword.setKey(user.getActivationKey());
        keyAndPassword.setNewPassword("NewPassword1");

        restAccountMockMvc
            .perform(
                post("/api/account/accept-invitation")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(keyAndPassword))
                    .with(csrf()))
            .andExpect(status().isInternalServerError());

        User unchangedUser = userRepository.findByLogin(user.getLogin())
            .orElseThrow();

        assertThat(unchangedUser.isActivated()).isFalse();

        userRepository.delete(unchangedUser);
    }

    @Test
    void testActivateAccountWithWrongKey() throws Exception {
        restAccountMockMvc.perform(get("/api/activate?key=wrongActivationKey"))
            .andExpect(status().isInternalServerError());
    }

    @Test
    void testRequestPasswordReset() throws Exception {
        User user = new User();

        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setLogin("password-reset");
        user.setEmail("password-reset@example.com");
        user.setLangKey("en");

        restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(user))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUserOptional = userRepository.findByLogin("password-reset");

        assertThat(testUserOptional).isPresent();

        User testUser = testUserOptional.orElseThrow();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", testUser.getActivationKey()))
            .andExpect(status().isOk());

        TenantContext.runWithTenantId("000001", () -> {
            User updatedUser = userRepository.findByLogin(user.getLogin())
                .orElse(null);

            assertThat(updatedUser.getResetKey()).isNull();
        });

        restAccountMockMvc
            .perform(
                post("/api/account/reset-password/init").content("password-reset@example.com")
                    .with(csrf()))
            .andExpect(status().isOk());

        TenantContext.runWithTenantId("000001", () -> {
            User updatedUser = userRepository.findByLogin(user.getLogin())
                .orElse(null);

            assertThat(updatedUser.getResetKey()).isNotNull();
        });
    }

    @Test
    void testSaveAccount() throws Exception {
        User user = new User();

        user.setLogin("save-account");
        user.setEmail("save-account@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));

        restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(user))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUserOptional = userRepository.findByLogin("save-account");

        assertThat(testUserOptional).isPresent();

        User testUser = testUserOptional.orElseThrow();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", testUser.getActivationKey()))
            .andExpect(status().isOk());

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setLogin("not-used");
        userDTO.setFirstName("firstname");
        userDTO.setLastName("lastname");
        userDTO.setEmail("save-account@example.com");
        userDTO.setActivated(false);
        userDTO.setImageUrl("http://placehold.it/50x50");
        userDTO.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        userDTO.setAuthorities(Collections.singleton(AuthorityConstants.ADMIN));

        restAccountMockMvc
            .perform(
                post("/api/account").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(userDTO))
                    .with(csrf())
                    .with(user("save-account"))
                    .sessionAttr(TenantConstants.CURRENT_TENANT_ID, "000001"))
            .andExpect(status().isOk());

        TenantContext.runWithTenantId("000001", () -> {
            User updatedUser = userRepository.findByLogin(userDTO.getEmail())
                .orElse(null);

            assertThat(updatedUser.getFirstName()).isEqualTo(userDTO.getFirstName());
            assertThat(updatedUser.getLastName()).isEqualTo(userDTO.getLastName());
            assertThat(updatedUser.getEmail()).isEqualTo(userDTO.getEmail());
            assertThat(updatedUser.getLangKey()).isEqualTo(userDTO.getLangKey());
//            assertThat(updatedUser.getPassword()).isEqualTo(user.getPassword());
            assertThat(updatedUser.getImageUrl()).isEqualTo(userDTO.getImageUrl());
            assertThat(updatedUser.isActivated()).isTrue();
            assertThat(updatedUser.getAuthorityIds()).hasSize(1);
        });
    }

    @Test
    void testSaveExistingEmail() throws Exception {
        User user = new User();

        user.setLogin("save-existing-email");
        user.setEmail("save-existing-email@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));

        restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(user))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUserOptional = userRepository.findByLogin("save-existing-email");

        assertThat(testUserOptional).isPresent();

        User testUser = testUserOptional.orElseThrow();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", testUser.getActivationKey()))
            .andExpect(status().isOk());

        User anotherUser = new User();

        anotherUser.setLogin("save-existing-email2");
        anotherUser.setEmail("save-existing-email2@example.com");
        anotherUser.setPassword(RandomStringUtils.randomAlphanumeric(60));

        restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(anotherUser))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUser2Optional = userRepository.findByLogin("save-existing-email2");

        assertThat(testUser2Optional).isPresent();

        User testUser2 = testUser2Optional.orElseThrow();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", testUser2.getActivationKey()))
            .andExpect(status().isOk());

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setLogin("not-used");
        userDTO.setFirstName("firstname");
        userDTO.setLastName("lastname");
        userDTO.setEmail("save-existing-email2@example.com");
        userDTO.setActivated(false);
        userDTO.setImageUrl("http://placehold.it/50x50");
        userDTO.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        userDTO.setAuthorities(Collections.singleton(AuthorityConstants.ADMIN));

        restAccountMockMvc
            .perform(
                post("/api/account").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(userDTO))
                    .with(csrf())
                    .with(user("save-existing-email"))
                    .sessionAttr(TenantConstants.CURRENT_TENANT_ID, "000001"))
            .andExpect(status().isBadRequest());

        TenantContext.runWithTenantId("000001", () -> {
            User updatedUser = userRepository.findByLogin("save-existing-email")
                .orElse(null);

            assertThat(updatedUser.getEmail()).isEqualTo("save-existing-email@example.com");
        });
    }

    @Test
    void testSaveExistingEmailAndLogin() throws Exception {
        User user = new User();

        user.setLogin("save-existing-email-and-login");
        user.setEmail("save-existing-email-and-login@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));

        restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(user))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUserOptional = userRepository.findByLogin("save-existing-email-and-login");

        assertThat(testUserOptional).isPresent();

        User testUser = testUserOptional.orElseThrow();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", testUser.getActivationKey()))
            .andExpect(status().isOk());

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setLogin("not-used");
        userDTO.setFirstName("firstname");
        userDTO.setLastName("lastname");
        userDTO.setEmail("save-existing-email-and-login@example.com");
        userDTO.setActivated(false);
        userDTO.setImageUrl("http://placehold.it/50x50");
        userDTO.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        userDTO.setAuthorities(Collections.singleton(AuthorityConstants.ADMIN));

        restAccountMockMvc
            .perform(
                post("/api/account").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(userDTO))
                    .with(csrf())
                    .with(user("save-existing-email-and-login"))
                    .sessionAttr(TenantConstants.CURRENT_TENANT_ID, "000001"))
            .andExpect(status().isOk());

        User updatedUser = userRepository.findByLogin("save-existing-email-and-login")
            .orElse(null);

        assertThat(updatedUser.getEmail()).isEqualTo("save-existing-email-and-login@example.com");
    }

    @Test
    void testSaveExistingEmailAnotherTenant() throws Exception {
        User user = new User();

        user.setLogin("save-existing-email-1");
        user.setEmail("save-existing-email-1@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));

        restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(user))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUserOptional = userRepository.findByLogin("save-existing-email-1");

        assertThat(testUserOptional).isPresent();

        User testUser = testUserOptional.orElseThrow();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", testUser.getActivationKey()))
            .andExpect(status().isOk());

        User anotherUser = new User();

        anotherUser.setLogin("save-existing-email-2");
        anotherUser.setEmail("save-existing-email-2@example.com");
        anotherUser.setPassword(RandomStringUtils.randomAlphanumeric(60));

        restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(anotherUser))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUser2Optional = userRepository.findByLogin("save-existing-email-2");

        assertThat(testUser2Optional).isPresent();

        User testUser2 = testUser2Optional.orElseThrow();

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", testUser2.getActivationKey()))
            .andExpect(status().isOk());

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setLogin("not-used");
        userDTO.setFirstName("firstname");
        userDTO.setLastName("lastname");
        userDTO.setEmail("save-existing-email-1@example.com");
        userDTO.setActivated(false);
        userDTO.setImageUrl("http://placehold.it/50x50");
        userDTO.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        userDTO.setAuthorities(Collections.singleton(AuthorityConstants.ADMIN));

        restAccountMockMvc
            .perform(
                post("/api/account").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(userDTO))
                    .with(csrf())
                    .with(user("save-existing-email-2"))
                    .sessionAttr(TenantConstants.CURRENT_TENANT_ID, "000002"))
            .andExpect(status().isBadRequest());

        TenantContext.runWithTenantId("000001", () -> {
            User updatedUser = userRepository.findByLogin("save-existing-email-1")
                .orElse(null);

            assertThat(updatedUser.getEmail()).isEqualTo("save-existing-email-1@example.com");
        });
    }

    @Test
    void testActivationThroughASocialSignInReachesOnlyTheUserOfTheCurrentTenant() {
        String email = "two-rows@example.com";
        String password = "Password1";
        String tenantId = tenantService.createTenant();

        User publicUser = createInvitee(email, "public-activation-1");
        User tenantUser = createInvitee(email, "tenant-activation-1");

        publicUser.setPassword(passwordEncoder.encode(password));
        tenantUser.setPassword(passwordEncoder.encode(password));

        userRepository.save(publicUser);

        TenantContext.runWithTenantId(tenantId, () -> userRepository.save(tenantUser));

        userService.findOrCreateSocialUser(email, "Some", "One", null, "SSO", "two-rows", false, null, null);

        assertActivatedWithoutPassword(publicUser.getId(), password);

        TenantContext.runWithTenantId(tenantId, () -> {
            User unchangedUser = userRepository.findById(tenantUser.getId())
                .orElseThrow();

            assertThat(unchangedUser.isActivated()).isFalse();
            assertThat(passwordEncoder.matches(password, unchangedUser.getPassword())).isTrue();

            userService.findOrCreateSocialUser(email, "Some", "One", null, "SSO", "two-rows", false, null, null);

            assertActivatedWithoutPassword(tenantUser.getId(), password);
        });
    }

    @Test
    void testUserCleanupRemovesExpiredInvitationsOfEveryTenant() {
        String tenantId = tenantService.createTenant();

        User expiredInvitee = createInvitee("expired-invitee@example.com", "expired-invitation-1");
        User pendingInvitee = createInvitee("pending-invitee@example.com", "pending-invitation-1");

        TenantContext.runWithTenantId(tenantId, () -> {
            userRepository.save(expiredInvitee);
            userRepository.save(pendingInvitee);

            JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

            jdbcTemplate.update(
                "UPDATE \"user\" SET created_date = ? WHERE login = ?", LocalDateTime.now()
                    .minusDays(4),
                expiredInvitee.getLogin());
        });

        UserCleanupScheduler userCleanupScheduler = new UserCleanupScheduler(tenantService, userService);

        userCleanupScheduler.removeNotActivatedUsers();

        TenantContext.runWithTenantId(tenantId, () -> {
            assertThat(userRepository.findByLogin(expiredInvitee.getLogin())).isEmpty();
            assertThat(userRepository.findByLogin(pendingInvitee.getLogin())).isPresent();
        });
    }

    @Test
    void testUserCleanupRemovesOldPersistentTokensOfEveryTenant() {
        String tenantId = tenantService.createTenant();

        User user = createInvitee("remembered-user@example.com", null);

        user.setActivated(true);

        TenantContext.runWithTenantId(tenantId, () -> {
            userRepository.save(user);

            savePersistentToken(user, "old-series", LocalDate.now()
                .minusDays(32));
            savePersistentToken(user, "fresh-series", LocalDate.now());
        });

        UserCleanupScheduler userCleanupScheduler = new UserCleanupScheduler(tenantService, userService);

        userCleanupScheduler.removeOldPersistentTokens();

        TenantContext.runWithTenantId(tenantId,
            () -> assertThat(persistentTokenRepository.findAllByUserId(user.getId()))
                .extracting(PersistentToken::getSeries)
                .containsExactly("fresh-series"));
    }

    @Test
    void testSessionOfATenantUserFollowsAnEmailChangeAndEndsWithADeactivation() throws Exception {
        setActivationRequired(false);

        String firstTenantId = tenantService.createTenant();
        String secondTenantId = tenantService.createTenant();

        saveTenantUser(firstTenantId, "tenant-session");
        saveTenantUser(secondTenantId, "other-tenant-session");

        MockHttpSession session = createTenantSession(firstTenantId, "tenant-session");
        MockHttpSession otherSession = createTenantSession(secondTenantId, "other-tenant-session");

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail("tenant-session-changed@example.com");
        userDTO.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        userDTO.setLogin("not-used");

        restAccountMockMvc
            .perform(
                post("/api/account").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(userDTO))
                    .session(session)
                    .with(csrf()))
            .andExpect(status().isOk());

        SecurityContext securityContext = (SecurityContext) Objects.requireNonNull(
            session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY));

        Authentication authentication = securityContext.getAuthentication();

        assertThat(authentication.getPrincipal()).isInstanceOfSatisfying(
            TenantUser.class, tenantUser -> {
                assertThat(tenantUser.getTenantId()).isEqualTo(firstTenantId);
                assertThat(tenantUser.getUsername()).isEqualTo("tenant-session-changed@example.com");
            });

        restAccountMockMvc.perform(get("/api/account").session(session))
            .andExpect(status().isOk());

        TenantContext.runWithTenantId(firstTenantId, () -> {
            User user = userRepository.findStoredByLogin("tenant-session-changed@example.com")
                .orElseThrow();

            userService.deactivate(user.getId());
        });

        restAccountMockMvc.perform(get("/api/account").session(session))
            .andExpect(status().isUnauthorized());
        restAccountMockMvc.perform(get("/api/account").session(otherSession))
            .andExpect(status().isOk());

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void testConfirmationOfATenantUserChecksTheOtherTenants() throws Exception {
        String firstTenantId = tenantService.createTenant();
        String secondTenantId = tenantService.createTenant();

        saveTenantUser(firstTenantId, "tenant-pending");

        MockHttpSession session = createTenantSession(firstTenantId, "tenant-pending");

        performSaveAccount(session, "tenant-pending-new@example.com")
            .andExpect(status().isOk());

        User pendingUser = TenantContext.callWithTenantId(
            firstTenantId, () -> userRepository.findAllByEmailIgnoreCaseOrderById("tenant-pending@example.com")
                .getFirst());

        String key = pendingUser.getPendingEmailKey();

        saveTenantUser(secondTenantId, "tenant-pending-new");

        TenantContext.runWithTenantId(
            firstTenantId,
            () -> assertThatThrownBy(() -> userService.confirmEmailChange(pendingUser.getId(), key))
                .isInstanceOf(EmailAlreadyUsedException.class));

        performConfirmEmailChange(session, key)
            .andExpect(status().isBadRequest());

        TenantContext.runWithTenantId(
            secondTenantId, () -> userRepository.deleteAll());

        performConfirmEmailChange(session, key)
            .andExpect(status().isNoContent());

        restAccountMockMvc.perform(get("/api/account").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("tenant-pending-new@example.com"));
    }

    private ResultActions performConfirmEmailChange(MockHttpSession session, String key) throws Exception {
        return restAccountMockMvc.perform(
            post("/api/account/email-change/confirm").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("key", key)))
                .session(session)
                .with(csrf()));
    }

    private ResultActions performSaveAccount(MockHttpSession session, String email) throws Exception {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(email);
        userDTO.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        userDTO.setLogin("not-used");

        return restAccountMockMvc.perform(
            post("/api/account").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(userDTO))
                .session(session)
                .with(csrf()));
    }

    private void setActivationRequired(boolean activationRequired) {
        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setActivationRequired(activationRequired);
    }

    private static MockHttpSession createTenantSession(String tenantId, String login) {
        MockHttpSession session = new MockHttpSession();
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority(AuthorityConstants.USER));

        session.setAttribute(TenantConstants.CURRENT_TENANT_ID, tenantId);
        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            new SecurityContextImpl(
                UsernamePasswordAuthenticationToken.authenticated(
                    new TenantUser(login, "", authorities, tenantId), null, authorities)));

        return session;
    }

    private void saveTenantUser(String tenantId, String login) {
        User user = new User();

        user.setActivated(true);
        user.setEmail(login + "@example.com");
        user.setLogin(login);
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));

        TenantContext.runWithTenantId(tenantId, () -> userRepository.save(user));
    }

    private void savePersistentToken(User user, String series, LocalDate tokenDate) {
        PersistentToken persistentToken = new PersistentToken();

        persistentToken.setNew(true);
        persistentToken.setSeries(series);
        persistentToken.setUser(user);
        persistentToken.setTokenValue(series + "-data");
        persistentToken.setTokenDate(tokenDate);

        InetAddress loopbackAddress = InetAddress.getLoopbackAddress();

        persistentToken.setIpAddress(loopbackAddress.getHostAddress());
        persistentToken.setUserAgent("Test agent");

        persistentTokenRepository.save(persistentToken);
    }

    private static User createInvitee(String email, String activationKey) {
        User user = new User();

        user.setLogin(email);
        user.setEmail(email);
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey(activationKey);
        user.setInvited(activationKey != null);

        return user;
    }

    private void assertActivatedWithoutPassword(long userId, String password) {
        User activatedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(activatedUser.isActivated()).isTrue();
        assertThat(activatedUser.isInvited()).isFalse();
        assertThat(activatedUser.getActivationKey()).isNull();
        assertThat(passwordEncoder.matches(password, activatedUser.getPassword())).isFalse();
    }

    private void assertSignUpActivatedWithTenant(User user) {
        User publicUser = userRepository.findByLogin(user.getLogin())
            .orElseThrow();

        assertThat(publicUser.isActivated()).isTrue();
        assertThat(publicUser.getActivationKey()).isNull();

        List<String> tenantIds = tenantService.getTenantIds();

        assertThat(tenantIds).hasSize(1);

        TenantContext.runWithTenantId(tenantIds.getFirst(), () -> {
            User tenantUser = userRepository.findByLogin(user.getLogin())
                .orElseThrow();

            assertThat(tenantUser.isActivated()).isTrue();
            assertThat(tenantUser.getActivationKey()).isNull();
        });
    }

    private void assertSignUpPending(User user) {
        User publicUser = userRepository.findByLogin(user.getLogin())
            .orElseThrow();

        assertThat(publicUser.isActivated()).isFalse();
        assertThat(publicUser.getActivationKey()).isEqualTo(user.getActivationKey());
    }

    private void awaitBlockedBackend() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        await().atMost(Duration.ofSeconds(20))
            .untilAsserted(() -> assertThat(
                jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM pg_stat_activity WHERE cardinality(pg_blocking_pids(pid)) > 0",
                    Integer.class))
                        .as("backends waiting on the sign-up row lock")
                        .isPositive());
    }

    private int performActivation(User user) throws Exception {
        return restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
            .andReturn()
            .getResponse()
            .getStatus();
    }

    private int performRegistration(ManagedUserVM managedUserVM) throws Exception {
        return restAccountMockMvc
            .perform(
                post("/api/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(managedUserVM))
                    .with(csrf()))
            .andReturn()
            .getResponse()
            .getStatus();
    }

    private User savePendingSignUp(String login, String activationKey) {
        User user = new User();

        user.setLogin(login);
        user.setEmail(login + "@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey(activationKey);

        return userRepository.save(user);
    }

    @TestConfiguration
    static class MultiTenantAccountControllerConfiguration {

        @Bean
        DataSource dataSource(PostgreSQLContainer<?> postgreSQLContainer) {
            final HikariDataSource dataSource = new HikariDataSource();

            dataSource.setJdbcUrl(postgreSQLContainer.getJdbcUrl());
            dataSource.setDriverClassName(postgreSQLContainer.getDriverClassName());
            dataSource.setUsername(postgreSQLContainer.getUsername());
            dataSource.setPassword(postgreSQLContainer.getPassword());

            return new MultiTenantDataSource(dataSource);
        }
    }
}
