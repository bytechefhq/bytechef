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
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.PasswordChangeDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.UserErrorType;
import com.bytechef.platform.user.repository.AuthorityRepository;
import com.bytechef.platform.user.repository.PersistentTokenRepository;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.web.rest.config.UserIntTestConfiguration;
import com.bytechef.platform.user.web.rest.config.UserIntTestConfigurationSharedMocks;
import com.bytechef.platform.user.web.rest.vm.KeyAndPasswordVM;
import com.bytechef.platform.user.web.rest.vm.ManagedUserVM;
import com.bytechef.platform.user.webhook.SignUpWebhook;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for the {@link AccountController} REST controller.
 *
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc
@SpringBootTest(
    classes = UserIntTestConfiguration.class,
    properties = {
        "bytechef.security.two-factor-authentication.lockout-duration=15m",
        "bytechef.security.two-factor-authentication.max-failed-attempts=3", "bytechef.tenant.mode=single"
    })
@UserIntTestConfigurationSharedMocks
@SuppressFBWarnings("HARD_CODE_PASSWORD")
class AccountControllerIntTest {

    static final String TEST_USER_LOGIN = "test";

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private AuthorityRepository authorityRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private MailService mailService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PersistentTokenRepository persistentTokenRepository;

    @MockitoSpyBean
    private SignUpWebhook signUpWebhook;

    @Autowired
    private MockMvc restAccountMockMvc;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @AfterEach
    void afterEach() {
        setActivationRequired(true);
    }

    @Test
    @WithUnauthenticatedMockUser
    void testNonAuthenticatedUser() throws Exception {
        restAccountMockMvc
            .perform(get("/api/authenticate").accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().string(""));
    }

    @Test
    @Transactional
    @WithMockUser("authenticated-user")
    void testAuthenticatedUser() throws Exception {
        saveSessionUser("authenticated-user");

        restAccountMockMvc
            .perform(
                get("/api/authenticate")
                    .with(request -> request)
                    .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().string("authenticated-user"));
    }

    @Test
    @WithMockUser(TEST_USER_LOGIN)
    void testGetExistingAccount() throws Exception {
        Set<String> authorities = new HashSet<>();

        authorities.add(AuthorityConstants.ADMIN);

        AdminUserDTO user = new AdminUserDTO();

        user.setLogin(TEST_USER_LOGIN);
        user.setFirstName("john");
        user.setLastName("doe");
        user.setEmail("john.doe@jhipster.com");
        user.setImageUrl("http://placehold.it/50x50");
        user.setLangKey("en");
        user.setAuthorities(authorities);

        User createdUser = userService.create(user);

        restAccountMockMvc
            .perform(get("/api/account").accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(jsonPath("$.uuid").value(createdUser.getUuidAsString()))
            .andExpect(jsonPath("$.login").value(TEST_USER_LOGIN))
            .andExpect(jsonPath("$.firstName").value("john"))
            .andExpect(jsonPath("$.lastName").value("doe"))
            .andExpect(jsonPath("$.email").value("john.doe@jhipster.com"))
            .andExpect(jsonPath("$.imageUrl").value("http://placehold.it/50x50"))
            .andExpect(jsonPath("$.langKey").value("en"))
            .andExpect(jsonPath("$.authorities").value(AuthorityConstants.ADMIN));
    }

    @Test
    void testGetUnknownAccount() throws Exception {
        restAccountMockMvc.perform(get("/api/account").accept(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void testRegisterWithEmailLongerThanTheEmailColumnIsRejected() throws Exception {
        String email = "user@" + "a".repeat(63) + "." + "b".repeat(63) + "." + "c".repeat(63) + ".com";

        ManagedUserVM managedUserVM = new ManagedUserVM();

        managedUserVM.setLogin("too-long-email");
        managedUserVM.setPassword("Password1");
        managedUserVM.setEmail(email);
        managedUserVM.setLangKey(UserConstants.DEFAULT_LANGUAGE);

        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(managedUserVM))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        assertThat(userRepository.findByLogin("too-long-email")).isEmpty();
    }

    @Test
    @Transactional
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
    @Transactional
    void testRegisterInvalidLogin() throws Exception {
        ManagedUserVM invalidUser = new ManagedUserVM();

        invalidUser.setLogin("funky-log(n"); // <-- invalid
        invalidUser.setPassword("Password1");
        invalidUser.setFirstName("Funky");
        invalidUser.setLastName("One");
        invalidUser.setEmail("funky@example.com");
        invalidUser.setActivated(true);
        invalidUser.setImageUrl("http://placehold.it/50x50");
        invalidUser.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        invalidUser.setAuthorities(Collections.singleton(AuthorityConstants.USER));

        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(invalidUser))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        Optional<User> user = userService.fetchUserByEmail("funky@example.com");

        assertThat(user).isEmpty();
    }

    @Test
    @Transactional
    void testRegisterRejectedEmailDomain() throws Exception {
        ManagedUserVM rejectedUser = new ManagedUserVM();

        rejectedUser.setLogin("test-register-rejected");
        rejectedUser.setPassword("Password1");
        rejectedUser.setFirstName("Rejected");
        rejectedUser.setLastName("Test");
        rejectedUser.setEmail("test-register-rejected@rejected.com");
        rejectedUser.setImageUrl("http://placehold.it/50x50");
        rejectedUser.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        rejectedUser.setAuthorities(Collections.singleton(AuthorityConstants.USER));

        doReturn(false).when(signUpWebhook)
            .isEmailDomainValid("test-register-rejected@rejected.com");

        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(rejectedUser))
                    .with(csrf()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.entityClass").value("User"))
            .andExpect(jsonPath("$.errorKey").value(UserErrorType.INVALID_EMAIL.getErrorKey()));

        assertThat(userRepository.findByLogin("test-register-rejected")).isEmpty();
    }

    static Stream<ManagedUserVM> invalidUsers() {
        return Stream.of(
            createInvalidUser("bob", "password", "Bob", "Green", "invalid", true), // <-- invalid
            createInvalidUser("bob", "123", "Bob", "Green", "bob@example.com", true), // password with only 3 digits
            createInvalidUser("bob", null, "Bob", "Green", "bob@example.com", true) // invalid null password
        );
    }

    @ParameterizedTest
    @MethodSource("invalidUsers")
    @Transactional
    void testRegisterInvalidUsers(ManagedUserVM invalidUser) throws Exception {
        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(invalidUser))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        Optional<User> user = userRepository.findByLogin("bob");

        assertThat(user).isEmpty();
    }

    private static ManagedUserVM createInvalidUser(
        String login, String password, String firstName, String lastName, String email, boolean activated) {

        ManagedUserVM invalidUser = new ManagedUserVM();

        invalidUser.setLogin(login);
        invalidUser.setPassword(password);
        invalidUser.setFirstName(firstName);
        invalidUser.setLastName(lastName);
        invalidUser.setEmail(email);
        invalidUser.setActivated(activated);
        invalidUser.setImageUrl("http://placehold.it/50x50");
        invalidUser.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        invalidUser.setAuthorities(Collections.singleton(AuthorityConstants.USER));

        return invalidUser;
    }

    @Test
    @Transactional
    void testRegisterDuplicateLogin() throws Exception {
        // First registration
        ManagedUserVM firstUser = new ManagedUserVM();

        firstUser.setLogin("alice");
        firstUser.setPassword("Password1");
        firstUser.setFirstName("Alice");
        firstUser.setLastName("Something");
        firstUser.setEmail("alice@example.com");
        firstUser.setImageUrl("http://placehold.it/50x50");
        firstUser.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        firstUser.setAuthorities(Collections.singleton(AuthorityConstants.USER));

        // Duplicate login, different email
        ManagedUserVM secondUser = new ManagedUserVM();

        secondUser.setLogin(firstUser.getLogin());
        secondUser.setPassword(firstUser.getPassword());
        secondUser.setFirstName(firstUser.getFirstName());
        secondUser.setLastName(firstUser.getLastName());
        secondUser.setEmail("alice2@example.com");
        secondUser.setImageUrl(firstUser.getImageUrl());
        secondUser.setLangKey(firstUser.getLangKey());
        secondUser.setCreatedBy(firstUser.getCreatedBy());
        secondUser.setCreatedDate(firstUser.getCreatedDate());
        secondUser.setLastModifiedBy(firstUser.getLastModifiedBy());
        secondUser.setLastModifiedDate(firstUser.getLastModifiedDate());
        secondUser.setAuthorities(new HashSet<>(firstUser.getAuthorities()));

        // First user
        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(firstUser))
                    .with(csrf()))
            .andExpect(status().isCreated());

        // Second (non activated) user
        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(secondUser))
                    .with(csrf()))
            .andExpect(status().isCreated());

        Optional<User> testUser = userService.fetchUserByEmail("alice2@example.com");

        assertThat(testUser).isPresent();

        testUser.orElseThrow()
            .setActivated(true);

        userRepository.save(testUser.orElseThrow());

        // Second (already activated) user
        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(secondUser))
                    .with(csrf()))
            .andExpect(status().is4xxClientError());
    }

    @Test
    @Transactional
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

        Optional<User> testUser1 = userRepository.findByLogin("test-register-duplicate-email");

        assertThat(testUser1).isPresent();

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

        Optional<User> testUser2 = userRepository.findByLogin("test-register-duplicate-email");

        assertThat(testUser2).isEmpty();

        Optional<User> testUser3 = userRepository.findByLogin("test-register-duplicate-email-2");

        assertThat(testUser3).isPresent();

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

        Optional<User> testUser4 = userRepository.findByLogin("test-register-duplicate-email-3");

        assertThat(testUser4).isPresent();
        assertThat(testUser4.orElseThrow()
            .getEmail()).isEqualTo("test-register-duplicate-email@example.com");

        testUser4.orElseThrow()
            .setActivated(true);

        userService.update(
            new AdminUserDTO(testUser4.orElseThrow(), List.of(new Authority().id(1L)
                .name(AuthorityConstants.USER))));

        // Register 4th (already activated) user
        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(secondUser))
                    .with(csrf()))
            .andExpect(status().is4xxClientError());
    }

    @Test
    @Transactional
    void testRegisterDuplicateAdmin() throws Exception {
        User existingUser = new User();

        existingUser.setLogin("test-register-valid");
        existingUser.setPassword("Password1");
        existingUser.setFirstName("Alice");
        existingUser.setLastName("Test");
        existingUser.setEmail("test-register-valid@example.com");
        existingUser.setActivated(true);
        existingUser.setImageUrl("http://placehold.it/50x50");
        existingUser.setLangKey(UserConstants.DEFAULT_LANGUAGE);

        assertThat(userRepository.findByLogin("test-register-valid")).isEmpty();

        userRepository.save(existingUser);

        ManagedUserVM validUser = new ManagedUserVM();

        validUser.setLogin("badguy");
        validUser.setPassword("Password1");
        validUser.setFirstName("Bad");
        validUser.setLastName("Guy");
        validUser.setEmail("badguy@example.com");
        validUser.setActivated(true);
        validUser.setImageUrl("http://placehold.it/50x50");
        validUser.setLangKey(UserConstants.DEFAULT_LANGUAGE);

        restAccountMockMvc
            .perform(
                post("/api/register").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(validUser))
                    .with(csrf()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorKey").value(AccountErrorType.ORGANIZATION_ALREADY_EXISTS.getErrorKey()));
    }

    @Test
    @Transactional
    void testActivateAccount() throws Exception {
        final String activationKey = "some activation key";

        User user = new User();

        user.setLogin("activate-account");
        user.setEmail("activate-account@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey(activationKey);

        userRepository.save(user);

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", activationKey))
            .andExpect(status().isOk());

        user = userRepository.findByLogin(user.getLogin())
            .orElse(null);

        assertThat(user.isActivated()).isTrue();
    }

    @Test
    @Transactional
    void testAcceptInvitation() throws Exception {
        User user = new User();

        user.setLogin("accept-invitation");
        user.setEmail("accept-invitation@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey("invitation key");
        user.setInvited(true);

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
            .andExpect(status().isOk());

        User updatedUser = userRepository.findByLogin(user.getLogin())
            .orElseThrow();

        assertThat(updatedUser.isActivated()).isTrue();
        assertThat(updatedUser.getActivationKey()).isNull();
        assertThat(updatedUser.isInvited()).isFalse();
        assertThat(passwordEncoder.matches(keyAndPassword.getNewPassword(), updatedUser.getPassword())).isTrue();
    }

    @Test
    @Transactional
    void testAcceptInvitationRefusesAPendingSignUp() throws Exception {
        User user = new User();

        user.setLogin("accept-invitation-sign-up");
        user.setEmail("accept-invitation-sign-up@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey("sign-up key");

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
        assertThat(unchangedUser.getActivationKey()).isEqualTo("sign-up key");
    }

    @Test
    @Transactional
    void testActivateAccountRefusesAnInvitationKey() throws Exception {
        User user = new User();

        user.setLogin("activate-invitation");
        user.setEmail("activate-invitation@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey("invitation key 3");
        user.setInvited(true);

        userRepository.save(user);

        restAccountMockMvc.perform(get("/api/activate?key={activationKey}", user.getActivationKey()))
            .andExpect(status().isInternalServerError());

        User unchangedUser = userRepository.findByLogin(user.getLogin())
            .orElseThrow();

        assertThat(unchangedUser.isActivated()).isFalse();
        assertThat(unchangedUser.getActivationKey()).isEqualTo("invitation key 3");
        assertThat(unchangedUser.isInvited()).isTrue();
    }

    @Test
    @Transactional
    void testAcceptInvitationWithInvalidPassword() throws Exception {
        User user = new User();

        user.setLogin("accept-invitation-invalid-password");
        user.setEmail("accept-invitation-invalid-password@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(false);
        user.setActivationKey("invitation key 2");
        user.setInvited(true);

        userRepository.save(user);

        KeyAndPasswordVM keyAndPassword = new KeyAndPasswordVM();

        keyAndPassword.setKey(user.getActivationKey());
        keyAndPassword.setNewPassword("123");

        restAccountMockMvc
            .perform(
                post("/api/account/accept-invitation")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(keyAndPassword))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        User updatedUser = userRepository.findByLogin(user.getLogin())
            .orElseThrow();

        assertThat(updatedUser.isActivated()).isFalse();
    }

    @Test
    void testAcceptInvitationWithWrongKey() throws Exception {
        KeyAndPasswordVM keyAndPassword = new KeyAndPasswordVM();

        keyAndPassword.setKey("wrong invitation key");
        keyAndPassword.setNewPassword("NewPassword1");

        restAccountMockMvc
            .perform(
                post("/api/account/accept-invitation")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(keyAndPassword))
                    .with(csrf()))
            .andExpect(status().isInternalServerError());
    }

    @Test
    @Transactional
    void testActivateAccountWithWrongKey() throws Exception {
        restAccountMockMvc.perform(get("/api/activate?key=wrongActivationKey"))
            .andExpect(status().isInternalServerError());
    }

    @Test
    @Transactional
    void testSessionStaysSignedInAfterAChangeOfTheOwnEmail() throws Exception {
        setActivationRequired(false);

        saveSessionUser("own-email");

        MockHttpSession session = createSession("own-email");
        MockHttpSession otherSession = createSession("own-email");

        performSaveAccount(session, "own-email-changed@example.com")
            .andExpect(status().isOk());

        restAccountMockMvc.perform(get("/api/account").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.login").value("own-email-changed@example.com"))
            .andExpect(jsonPath("$.authorities").value(AuthorityConstants.USER));
        restAccountMockMvc.perform(get("/api/account").session(otherSession))
            .andExpect(status().isUnauthorized());

        performSaveAccount(session, "own-email-changed-again@example.com")
            .andExpect(status().isOk());

        restAccountMockMvc.perform(get("/api/account").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("own-email-changed-again@example.com"));
    }

    @Test
    @Transactional
    void testNewEmailIsUsedOnlyAfterItsConfirmation() throws Exception {
        saveSessionUser("pending-email@example.com", "pending-email");

        MockHttpSession session = createSession("pending-email@example.com");

        String key = requestEmailChange(session, "pending-email@example.com", "pending-email-new@example.com");

        verify(mailService).sendEmailChangeConfirmationEmail(
            argThat(
                user -> key.equals(user.getPendingEmailKey()) &&
                    "pending-email-new@example.com".equals(user.getPendingEmail())));
        verify(mailService).sendEmailChangeNoticeEmail(
            argThat(user -> "pending-email@example.com".equals(user.getEmail())));

        restAccountMockMvc.perform(get("/api/account").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("pending-email@example.com"))
            .andExpect(jsonPath("$.firstName").value("firstname"))
            .andExpect(jsonPath("$.login").value("pending-email@example.com"))
            .andExpect(jsonPath("$.pendingEmail").value("pending-email-new@example.com"))
            .andExpect(jsonPath("$.pendingEmailKey").doesNotExist());

        performConfirmEmailChange(session, "wrong-key")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorKey").value(AccountErrorType.EMAIL_CHANGE_NOT_FOUND.getErrorKey()));
        performConfirmEmailChange(session, key)
            .andExpect(status().isNoContent());

        restAccountMockMvc.perform(get("/api/account").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("pending-email-new@example.com"))
            .andExpect(jsonPath("$.login").value("pending-email-new@example.com"))
            .andExpect(jsonPath("$.pendingEmail").value(nullValue()));

        performConfirmEmailChange(session, key)
            .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void testEmailChangeKeyOfAnotherAccountIsRefused() throws Exception {
        saveSessionUser("key-owner@example.com", "key-owner");
        saveSessionUser("key-visitor@example.com", "key-visitor");

        String key = requestEmailChange(
            createSession("key-owner@example.com"), "key-owner@example.com", "key-owner-new@example.com");

        performConfirmEmailChange(createSession("key-visitor@example.com"), key)
            .andExpect(status().isBadRequest());
        restAccountMockMvc
            .perform(
                post("/api/account/email-change/confirm").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(Map.of("key", key)))
                    .with(csrf()))
            .andExpect(status().isUnauthorized());

        assertThat(userRepository.findStoredByLogin("key-owner@example.com")).isPresent();
    }

    @Test
    @Transactional
    void testConfirmationOfAnEmailTakenInTheMeantimeIsRefused() throws Exception {
        saveSessionUser("late@example.com", "late");

        MockHttpSession session = createSession("late@example.com");

        String key = requestEmailChange(session, "late@example.com", "taken@example.com");

        saveSessionUser("taken@example.com", "taken");

        performConfirmEmailChange(session, key)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.entityClass").value("User"))
            .andExpect(jsonPath("$.errorKey").value(UserErrorType.EMAIL_ALREADY_USED.getErrorKey()));

        assertThat(userRepository.findStoredByLogin("late@example.com")).isPresent();
    }

    @Test
    @Transactional
    void testResendRenewsTheLinkAndCancelRemovesThePendingEmail() throws Exception {
        long userId = saveSessionUser("resend@example.com", "resend");

        MockHttpSession session = createSession("resend@example.com");

        performResendEmailChange(session)
            .andExpect(status().isBadRequest());

        String firstKey = requestEmailChange(session, "resend@example.com", "resend-new@example.com");

        expirePendingEmail(userId);

        doThrow(new MailSendException("refused")).doNothing()
            .when(mailService)
            .sendEmailChangeConfirmationEmail(any(User.class));

        performResendEmailChange(session)
            .andExpect(status().isInternalServerError());
        performConfirmEmailChange(session, firstKey)
            .andExpect(status().isBadRequest());
        performResendEmailChange(session)
            .andExpect(status().isNoContent());

        verify(mailService, times(3)).sendEmailChangeConfirmationEmail(
            argThat(user -> firstKey.equals(user.getPendingEmailKey())));

        performConfirmEmailChange(session, firstKey)
            .andExpect(status().isNoContent());

        String secondKey = requestEmailChange(session, "resend-new@example.com", "resend-again@example.com");

        restAccountMockMvc.perform(
            delete("/api/account/email-change").session(session)
                .with(csrf()))
            .andExpect(status().isNoContent());

        performConfirmEmailChange(session, secondKey)
            .andExpect(status().isBadRequest());
    }

    @Test
    void testRefusedEmailDoesNotChangeTheName() throws Exception {
        long userId = saveSessionUser("long-email@example.com", "long-email");

        try {
            performSaveAccount(
                createSession("long-email@example.com"), "an-address-that-is-too-long-to-be-a-login@example.com")
                    .andExpect(status().isBadRequest());

            assertThat(userRepository.findById(userId)).hasValueSatisfying(
                user -> assertThat(user.getFirstName()).isNull());
        } finally {
            userRepository.deleteById(userId);
        }
    }

    @Test
    void testEmailChangeIsCanceledWhenItsMailCannotBeSent() throws Exception {
        long userId = saveSessionUser("no-mail");

        MockHttpSession session = createSession("no-mail");

        doThrow(new MailSendException("refused")).when(mailService)
            .sendEmailChangeConfirmationEmail(any(User.class));

        try {
            performSaveAccount(session, "no-mail-new@example.com")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.errorKey").value(AccountErrorType.EMAIL_CHANGE_MAIL_NOT_SENT.getErrorKey()));

            restAccountMockMvc.perform(get("/api/account").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("no-mail@example.com"))
                .andExpect(jsonPath("$.firstName").value("firstname"))
                .andExpect(jsonPath("$.login").value("no-mail"))
                .andExpect(jsonPath("$.pendingEmail").value(nullValue()));

            verify(mailService, never()).sendEmailChangeNoticeEmail(any());
        } finally {
            userRepository.deleteById(userId);
        }
    }

    @Test
    void testConfirmationDuringACancellationIsRefused() throws Exception {
        long userId = saveSessionUser("canceled@example.com", "canceled");

        MockHttpSession session = createSession("canceled@example.com");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            String key = requestEmailChange(session, "canceled@example.com", "canceled-new@example.com");

            Future<Integer> statusFuture = transactionTemplate.execute(transactionStatus -> {
                userService.cancelEmailChange(userId);

                Future<Integer> future = executorService.submit(
                    () -> performConfirmEmailChange(session, key).andReturn()
                        .getResponse()
                        .getStatus());

                await().atMost(Duration.ofSeconds(20))
                    .untilAsserted(() -> assertThat(countBlockedBackends()).isPositive());

                return future;
            });

            assertThat(statusFuture.get(60, TimeUnit.SECONDS)).isEqualTo(400);

            assertThat(userRepository.findById(userId)).hasValueSatisfying(
                user -> assertThat(user.getEmail()).isEqualTo("canceled@example.com"));
        } finally {
            userRepository.deleteById(userId);
        }
    }

    @Test
    @Transactional
    void testSavingTheSameEmailKeepsThePendingEmail() throws Exception {
        saveSessionUser("keep@example.com", "keep");

        MockHttpSession session = createSession("keep@example.com");

        String key = requestEmailChange(session, "keep@example.com", "keep-new@example.com");

        performSaveAccount(session, "keep@example.com")
            .andExpect(status().isOk());

        verify(mailService).sendEmailChangeConfirmationEmail(any(User.class));

        performConfirmEmailChange(session, key)
            .andExpect(status().isNoContent());
    }

    @Test
    @Transactional
    void testSessionEndsAfterADeactivationWrittenToTheDatabase() throws Exception {
        long userId = saveSessionUser("deactivated-session");

        MockHttpSession session = createSession("deactivated-session");

        restAccountMockMvc.perform(get("/api/account").session(session))
            .andExpect(status().isOk());

        jdbcTemplate.update("UPDATE \"user\" SET activated = false WHERE id = ?", userId);

        restAccountMockMvc.perform(get("/api/account").session(session))
            .andExpect(status().isUnauthorized());

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void testSaveAccountDuringADeactivationIsAConflictAndDoesNotUndoIt() throws Exception {
        setActivationRequired(false);

        long userId = saveSessionUser("lost-race");

        MockHttpSession session = createSession("lost-race");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<Integer> statusFuture = transactionTemplate.execute(transactionStatus -> {
                jdbcTemplate.update(
                    "UPDATE \"user\" SET activated = false, version = version + 1 WHERE id = ?", userId);

                Future<Integer> future = executorService.submit(
                    () -> performSaveAccount(session, "lost-race-changed@example.com").andReturn()
                        .getResponse()
                        .getStatus());

                await().atMost(Duration.ofSeconds(20))
                    .untilAsserted(() -> assertThat(countBlockedBackends()).isPositive());

                return future;
            });

            assertThat(statusFuture.get(60, TimeUnit.SECONDS)).isEqualTo(409);

            User user = userRepository.findById(userId)
                .orElseThrow();

            assertThat(user.isActivated()).isFalse();
            assertThat(user.getEmail()).isEqualTo("lost-race@example.com");
        } finally {
            userRepository.deleteById(userId);
        }
    }

    private int countBlockedBackends() {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pg_stat_activity WHERE cardinality(pg_blocking_pids(pid)) > 0", Integer.class);

        return Objects.requireNonNull(count);
    }

    private static MockHttpSession createSession(String login) {
        MockHttpSession session = new MockHttpSession();
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority(AuthorityConstants.USER));

        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            new SecurityContextImpl(
                UsernamePasswordAuthenticationToken.authenticated(
                    new org.springframework.security.core.userdetails.User(login, "", authorities), null,
                    authorities)));

        return session;
    }

    private void setActivationRequired(boolean activationRequired) {
        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setActivationRequired(activationRequired);
    }

    private String requestEmailChange(MockHttpSession session, String currentLogin, String email) throws Exception {
        performSaveAccount(session, email)
            .andExpect(status().isOk());

        User user = userRepository.findStoredByLogin(currentLogin)
            .orElseThrow();

        assertThat(user.getPendingEmail()).isEqualTo(email);

        return user.getPendingEmailKey();
    }

    private ResultActions performConfirmEmailChange(MockHttpSession session, String key) throws Exception {
        return restAccountMockMvc.perform(
            post("/api/account/email-change/confirm").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("key", key)))
                .session(session)
                .with(csrf()));
    }

    private void expirePendingEmail(long userId) {
        User user = userRepository.findById(userId)
            .orElseThrow();

        user.setPendingEmailDate(
            Instant.now()
                .minus(Duration.ofHours(25)));

        userRepository.save(user);
    }

    private ResultActions performResendEmailChange(MockHttpSession session) throws Exception {
        return restAccountMockMvc.perform(
            post("/api/account/email-change/resend").session(session)
                .with(csrf()));
    }

    private ResultActions performSaveAccount(MockHttpSession session, String email) throws Exception {
        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setEmail(email);
        userDTO.setFirstName("firstname");
        userDTO.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        userDTO.setLastName("lastname");
        userDTO.setLogin("not-used");

        return restAccountMockMvc.perform(
            post("/api/account").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(userDTO))
                .session(session)
                .with(csrf()));
    }

    private long saveSessionUser(String login) {
        return saveSessionUser(login, login);
    }

    private long saveSessionUser(String login, String emailName) {
        User user = new User();

        user.setActivated(true);
        user.setAuthorities(
            Set.of(
                authorityRepository.findByName(AuthorityConstants.USER)
                    .orElseThrow()));
        user.setEmail(emailName + "@example.com");
        user.setLogin(login);
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));

        User savedUser = userRepository.save(user);

        return Objects.requireNonNull(savedUser.getId());
    }

    @Test
    @Transactional
    @WithMockUser("save-account")
    void testSaveAccount() throws Exception {
        setActivationRequired(false);

        User user = new User();

        user.setLogin("save-account");
        user.setEmail("save-account@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(true);

        userRepository.save(user);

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
                    .with(csrf()))
            .andExpect(status().isOk());

        User updatedUser = userRepository.findByLogin(userDTO.getEmail())
            .orElse(null);

        assertThat(updatedUser.getFirstName()).isEqualTo(userDTO.getFirstName());
        assertThat(updatedUser.getLastName()).isEqualTo(userDTO.getLastName());
        assertThat(updatedUser.getEmail()).isEqualTo(userDTO.getEmail());
        assertThat(updatedUser.getLangKey()).isEqualTo(userDTO.getLangKey());
        assertThat(updatedUser.getPassword()).isEqualTo(user.getPassword());
        assertThat(updatedUser.getImageUrl()).isEqualTo(userDTO.getImageUrl());
        assertThat(updatedUser.isActivated()).isTrue();
        assertThat(updatedUser.getAuthorityIds()).isEmpty();
    }

    @Test
    @Transactional
    @WithMockUser("save-invalid-email")
    void testSaveInvalidEmail() throws Exception {
        User user = new User();

        user.setLogin("save-invalid-email");
        user.setEmail("save-invalid-email@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(true);

        userRepository.save(user);

        AdminUserDTO userDTO = new AdminUserDTO();

        userDTO.setLogin("not-used");
        userDTO.setFirstName("firstname");
        userDTO.setLastName("lastname");
        userDTO.setEmail("invalid email");
        userDTO.setActivated(false);
        userDTO.setImageUrl("http://placehold.it/50x50");
        userDTO.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        userDTO.setAuthorities(Collections.singleton(AuthorityConstants.ADMIN));

        restAccountMockMvc
            .perform(
                post("/api/account").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(userDTO))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        assertThat(userService.fetchUserByEmail("invalid email")).isNotPresent();
    }

    @Test
    @Transactional
    @WithMockUser("save-existing-email")
    void testSaveExistingEmail() throws Exception {
        User user = new User();

        user.setLogin("save-existing-email");
        user.setEmail("save-existing-email@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(true);

        userRepository.save(user);

        User anotherUser = new User();

        anotherUser.setLogin("save-existing-email2");
        anotherUser.setEmail("save-existing-email2@example.com");
        anotherUser.setPassword(RandomStringUtils.randomAlphanumeric(60));
        anotherUser.setActivated(true);

        userRepository.save(anotherUser);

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
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        User updatedUser = userRepository.findByLogin("save-existing-email")
            .orElse(null);

        assertThat(updatedUser.getEmail()).isEqualTo("save-existing-email@example.com");
    }

    @Test
    @Transactional
    @WithMockUser("save-existing-email-and-login")
    void testSaveExistingEmailAndLogin() throws Exception {
        User user = new User();

        user.setLogin("save-existing-email-and-login");
        user.setEmail("save-existing-email-and-login@example.com");
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(true);

        userRepository.save(user);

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
                    .with(csrf()))
            .andExpect(status().isOk());

        User updatedUser = userRepository.findByLogin("save-existing-email-and-login@example.com")
            .orElse(null);

        assertThat(updatedUser.getEmail()).isEqualTo("save-existing-email-and-login@example.com");
    }

    @Test
    @Transactional
    @WithMockUser("change-password-wrong-existing-password")
    void testChangePasswordWrongExistingPassword() throws Exception {
        User user = new User();

        String currentPassword = RandomStringUtils.randomAlphanumeric(60);

        user.setPassword(passwordEncoder.encode(currentPassword));
        user.setLogin("change-password-wrong-existing-password");
        user.setActivated(true);
        user.setEmail("change-password-wrong-existing-password@example.com");

        userRepository.save(user);

        restAccountMockMvc
            .perform(
                post("/api/account/change-password")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsBytes(new PasswordChangeDTO("1" + currentPassword, "NewPassword1")))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        User updatedUser = userRepository.findByLogin("change-password-wrong-existing-password")
            .orElse(null);

        assertThat(passwordEncoder.matches("NewPassword1", updatedUser.getPassword())).isFalse();
        assertThat(passwordEncoder.matches(currentPassword, updatedUser.getPassword())).isTrue();
    }

    @Test
    @Transactional
    @WithMockUser("change-password")
    void testChangePassword() throws Exception {
        User user = new User();

        String currentPassword = RandomStringUtils.randomAlphanumeric(60);

        user.setPassword(passwordEncoder.encode(currentPassword));
        user.setLogin("change-password");
        user.setActivated(true);
        user.setEmail("change-password@example.com");

        userRepository.save(user);

        restAccountMockMvc
            .perform(
                post("/api/account/change-password")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(new PasswordChangeDTO(currentPassword, "NewPassword1")))
                    .with(csrf()))
            .andExpect(status().isOk());

        User updatedUser = userRepository.findByLogin("change-password")
            .orElse(null);

        assertThat(passwordEncoder.matches("NewPassword1", updatedUser.getPassword())).isTrue();
    }

    @Test
    @Transactional
    @WithMockUser("change-password-too-small")
    void testChangePasswordTooSmall() throws Exception {
        User user = new User();

        String currentPassword = RandomStringUtils.randomAlphanumeric(60);

        user.setPassword(passwordEncoder.encode(currentPassword));
        user.setLogin("change-password-too-small");
        user.setActivated(true);
        user.setEmail("change-password-too-small@example.com");

        userRepository.save(user);

        String newPassword = RandomStringUtils.random(ManagedUserVM.PASSWORD_MIN_LENGTH - 1);

        restAccountMockMvc
            .perform(
                post("/api/account/change-password")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(new PasswordChangeDTO(currentPassword, newPassword)))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        User updatedUser = userRepository.findByLogin("change-password-too-small")
            .orElse(null);

        assertThat(updatedUser.getPassword()).isEqualTo(user.getPassword());
    }

    @Test
    @Transactional
    @WithMockUser("change-password-too-long")
    void testChangePasswordTooLong() throws Exception {
        User user = new User();

        String currentPassword = RandomStringUtils.randomAlphanumeric(60);

        user.setPassword(passwordEncoder.encode(currentPassword));
        user.setLogin("change-password-too-long");
        user.setActivated(true);
        user.setEmail("change-password-too-long@example.com");

        userRepository.save(user);

        String newPassword = RandomStringUtils.random(ManagedUserVM.PASSWORD_MAX_LENGTH + 1);

        restAccountMockMvc
            .perform(
                post("/api/account/change-password")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(new PasswordChangeDTO(currentPassword, newPassword)))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        User updatedUser = userRepository.findByLogin("change-password-too-long")
            .orElse(null);

        assertThat(updatedUser.getPassword()).isEqualTo(user.getPassword());
    }

    @Test
    @Transactional
    @WithMockUser("change-password-empty")
    void testChangePasswordEmpty() throws Exception {
        User user = new User();

        String currentPassword = RandomStringUtils.randomAlphanumeric(60);

        user.setPassword(passwordEncoder.encode(currentPassword));
        user.setLogin("change-password-empty");
        user.setActivated(true);
        user.setEmail("change-password-empty@example.com");

        userRepository.save(user);

        restAccountMockMvc
            .perform(
                post("/api/account/change-password")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(new PasswordChangeDTO(currentPassword, "")))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        User updatedUser = userRepository.findByLogin("change-password-empty")
            .orElse(null);

        assertThat(updatedUser.getPassword()).isEqualTo(user.getPassword());
    }

    @Test
    @Transactional
    @WithMockUser("current-sessions")
    @SuppressWarnings("PMD.AvoidUsingHardCodedIP")
    void testGetCurrentSessions() throws Exception {
        User user = new User();

        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setLogin("current-sessions");
        user.setActivated(true);
        user.setEmail("current-sessions@example.com");

        userRepository.save(user);

        PersistentToken token = new PersistentToken();

        token.setNew(true);
        token.setSeries("current-sessions");
        token.setUser(user);
        token.setTokenValue("current-session-data");
        token.setTokenDate(LocalDate.now());
        token.setIpAddress("127.0.0.1");
        token.setUserAgent("Test agent");

        persistentTokenRepository.save(token);

        PersistentToken expiredToken = new PersistentToken();

        expiredToken.setNew(true);
        expiredToken.setSeries("expired-session");
        expiredToken.setUser(user);
        expiredToken.setTokenValue("expired-session-data");
        expiredToken.setTokenDate(
            LocalDate.now()
                .minusDays(PersistentToken.VALIDITY_DAYS + 1));
        expiredToken.setIpAddress("127.0.0.1");
        expiredToken.setUserAgent("Test agent");

        persistentTokenRepository.save(expiredToken);

        restAccountMockMvc
            .perform(get("/api/account/sessions"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].series").value(hasItem(token.getSeries())))
            .andExpect(jsonPath("$.[*].series").value(not(hasItem(expiredToken.getSeries()))))
            .andExpect(jsonPath("$.[*].ipAddress").value(hasItem(token.getIpAddress())))
            .andExpect(jsonPath("$.[*].userAgent").value(hasItem(token.getUserAgent())))
            .andExpect(jsonPath("$.[*].tokenDate").value(hasItem(containsString(token.getTokenDate()
                .toString()))));
    }

    @Test
    @Transactional
    @WithMockUser("invalidate-session")
    @SuppressWarnings("PMD.AvoidUsingHardCodedIP")
    void testInvalidateSession() throws Exception {
        User user = new User();

        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setLogin("invalidate-session");
        user.setActivated(true);
        user.setEmail("invalidate-session@example.com");

        userRepository.save(user);

        PersistentToken token = new PersistentToken();

        token.setNew(true);
        token.setSeries("invalidate-session");
        token.setUser(user);
        token.setTokenValue("invalidate-data");
        token.setTokenDate(LocalDate.now());
        token.setIpAddress("127.0.0.1");
        token.setUserAgent("Test agent");

        persistentTokenRepository.save(token);

        assertThat(persistentTokenRepository.findAllByUserId(user.getId())).hasSize(1);

        restAccountMockMvc.perform(delete("/api/account/sessions/invalidate-session").with(csrf()))
            .andExpect(status().isOk());

        assertThat(persistentTokenRepository.findAllByUserId(user.getId())).isEmpty();
    }

    @Test
    @Transactional
    @WithMockUser("mfa-locked-user")
    void testEnableMfaWhileTotpIsLockedIsTooManyRequests() throws Exception {
        User user = new User();

        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(true);
        user.setLogin("mfa-locked-user");
        user.setEmail("mfa-locked-user@example.com");
        user.setLangKey("en");
        user.setTotpSecret("ABCDEFGHIJKLMNOP");

        User savedUser = userRepository.save(user);

        Instant totpLockoutUntil = Instant.now()
            .plusSeconds(600);

        jdbcTemplate.update(
            "UPDATE \"user\" SET totp_lockout_until = ? WHERE id = ?", Timestamp.from(totpLockoutUntil),
            savedUser.getId());

        restAccountMockMvc
            .perform(
                post("/api/account/mfa/enable")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"code\":\"123456\"}")
                    .with(csrf()))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    @WithMockUser("mfa-disable-user")
    void testDisableMfaLocksAfterRepeatedWrongCodes() throws Exception {
        String password = "correct-password";
        User user = new User();

        user.setPassword(passwordEncoder.encode(password));
        user.setActivated(true);
        user.setLogin("mfa-disable-user");
        user.setEmail("mfa-disable-user@example.com");
        user.setLangKey("en");
        user.setTotpEnabled(true);
        user.setTotpSecret("ABCDEFGHIJKLMNOP");

        User savedUser = userRepository.save(user);

        long userId = Objects.requireNonNull(savedUser.getId());

        try {
            for (int attempt = 0; attempt < 3; attempt++) {
                disableMfa("wrong", password).andExpect(status().isBadRequest());
            }

            DefaultCodeGenerator defaultCodeGenerator = new DefaultCodeGenerator();
            SystemTimeProvider systemTimeProvider = new SystemTimeProvider();

            String validCode = defaultCodeGenerator.generate("ABCDEFGHIJKLMNOP", systemTimeProvider.getTime() / 30);

            disableMfa(validCode, password).andExpect(status().isTooManyRequests());

            User lockedUser = userRepository.findById(userId)
                .orElseThrow();

            assertThat(lockedUser.isTotpEnabled()).isTrue();
        } finally {
            userService.delete("mfa-disable-user");
        }
    }

    private ResultActions disableMfa(String code, String password) throws Exception {
        return restAccountMockMvc.perform(
            post("/api/account/mfa/disable")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\",\"password\":\"" + password + "\"}")
                .with(csrf()));
    }

    @Test
    @Transactional
    void testRequestPasswordReset() throws Exception {
        User user = new User();

        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(true);
        user.setLogin("password-reset");
        user.setEmail("password-reset@example.com");
        user.setLangKey("en");

        userRepository.save(user);

        restAccountMockMvc
            .perform(
                post("/api/account/reset-password/init").content("password-reset@example.com")
                    .with(csrf()))
            .andExpect(status().isOk());
    }

    @Test
    @Transactional
    void testRequestPasswordResetUpperCaseEmail() throws Exception {
        User user = new User();

        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(true);
        user.setLogin("password-reset-upper-case");
        user.setEmail("password-reset-upper-case@example.com");
        user.setLangKey("en");

        userRepository.save(user);

        restAccountMockMvc
            .perform(post("/api/account/reset-password/init").content("password-reset-upper-case@EXAMPLE.COM")
                .with(csrf()))
            .andExpect(status().isOk());
    }

    @Test
    void testRequestPasswordResetWrongEmail() throws Exception {
        restAccountMockMvc
            .perform(post("/api/account/reset-password/init").content("password-reset-wrong-email@example.com")
                .with(csrf()))
            .andExpect(status().isOk());
    }

    @Test
    @Transactional
    void testFinishPasswordReset() throws Exception {
        User user = new User();

        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setLogin("finish-password-reset");
        user.setEmail("finish-password-reset@example.com");
        user.setResetDate(Instant.now()
            .plusSeconds(60));
        user.setResetKey("reset key");

        userRepository.save(user);

        KeyAndPasswordVM keyAndPassword = new KeyAndPasswordVM();

        keyAndPassword.setKey(user.getResetKey());
        keyAndPassword.setNewPassword("NewPassword1");

        restAccountMockMvc
            .perform(
                post("/api/account/reset-password/finish")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(keyAndPassword))
                    .with(csrf()))
            .andExpect(status().isOk());

        User updatedUser = userRepository.findByLogin(user.getLogin())
            .orElse(null);

        assertThat(passwordEncoder.matches(keyAndPassword.getNewPassword(), updatedUser.getPassword())).isTrue();
    }

    @Test
    @Transactional
    void testFinishPasswordResetTooSmall() throws Exception {
        User user = new User();

        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setLogin("finish-password-reset-too-small");
        user.setEmail("finish-password-reset-too-small@example.com");
        user.setResetDate(Instant.now()
            .plusSeconds(60));
        user.setResetKey("reset key too small");

        userRepository.save(user);

        KeyAndPasswordVM keyAndPassword = new KeyAndPasswordVM();
        keyAndPassword.setKey(user.getResetKey());
        keyAndPassword.setNewPassword("foo");

        restAccountMockMvc
            .perform(
                post("/api/account/reset-password/finish")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(keyAndPassword))
                    .with(csrf()))
            .andExpect(status().isBadRequest());

        User updatedUser = userRepository.findByLogin(user.getLogin())
            .orElse(null);

        assertThat(passwordEncoder.matches(keyAndPassword.getNewPassword(), updatedUser.getPassword())).isFalse();
    }

    @Test
    @Transactional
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
    @WithMockUser("unknown-account")
    void testAccountOperationsOfAMissingUserAreRefused() throws Exception {
        List<MockHttpServletRequestBuilder> requestBuilders = List.of(
            get("/api/account"), get("/api/account/linked-accounts"), get("/api/account/mfa/status"),
            get("/api/account/sessions"), post("/api/account/mfa/setup"),
            delete("/api/account/linked-accounts/{provider}", "GOOGLE"));

        for (MockHttpServletRequestBuilder requestBuilder : requestBuilders) {
            restAccountMockMvc.perform(requestBuilder.with(csrf()))
                .andExpect(status().isUnauthorized());
        }
    }

    @Test
    @Transactional
    void testRegisterActivatesTheAccountWhenActivationIsNotRequired() throws Exception {
        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setActivationRequired(false);

        try {
            restAccountMockMvc
                .perform(
                    post("/api/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(createRegistration("register-activated")))
                        .with(csrf()))
                .andExpect(status().isCreated());
        } finally {
            signUp.setActivationRequired(true);
        }

        User user = userRepository.findByLogin("register-activated")
            .orElseThrow();

        assertThat(user.isActivated()).isTrue();

        verify(mailService, never()).sendActivationEmail(any());
    }

    @Test
    @Transactional
    void testRegisterWhenSignUpIsDisabled() throws Exception {
        saveUser("sign-up-disabled");

        ApplicationProperties.SignUp signUp = applicationProperties.getSignUp();

        signUp.setEnabled(false);

        try {
            restAccountMockMvc
                .perform(
                    post("/api/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(createRegistration("sign-up-refused")))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.entityClass").value("AdminUserDTO"))
                .andExpect(jsonPath("$.errorKey").value(AccountErrorType.SIGN_UP_DISABLED.getErrorKey()));
        } finally {
            signUp.setEnabled(true);
        }

        assertThat(userRepository.findByLogin("sign-up-refused")).isEmpty();
    }

    @Test
    @Transactional
    void testSendActivationEmail() throws Exception {
        saveUser("send-activation-email");

        restAccountMockMvc
            .perform(
                post("/api/send-activation-email").content("send-activation-email@example.com")
                    .with(csrf()))
            .andExpect(status().isNoContent());

        verify(mailService).sendActivationEmail(any(User.class));
    }

    @Test
    void testSendActivationEmailWithUnknownEmail() throws Exception {
        restAccountMockMvc
            .perform(
                post("/api/send-activation-email").content("send-activation-email-unknown@example.com")
                    .with(csrf()))
            .andExpect(status().isNoContent());

        verify(mailService, never()).sendActivationEmail(any());
    }

    @Test
    @Transactional
    @WithMockUser("linked-accounts")
    void testLinkedAccounts() throws Exception {
        User user = saveUser("linked-accounts");

        user.setAuthProvider("GOOGLE");
        user.setProviderId("google-id");

        userRepository.save(user);

        restAccountMockMvc.perform(get("/api/account/linked-accounts"))
            .andExpect(status().isOk())
            .andExpect(content().json(
                "{\"authProvider\": \"GOOGLE\", \"hasPassword\": true, \"managed\": false, " +
                    "\"providerId\": \"google-id\"}",
                JsonCompareMode.STRICT));

        restAccountMockMvc.perform(delete("/api/account/linked-accounts/{provider}", "GITHUB").with(csrf()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("Provider does not match the user's current auth provider"))
            .andExpect(jsonPath("$.entityClass").value("AdminUserDTO"))
            .andExpect(jsonPath("$.errorKey").value(AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED.getErrorKey()));

        restAccountMockMvc.perform(delete("/api/account/linked-accounts/{provider}", "GOOGLE").with(csrf()))
            .andExpect(status().isNoContent());

        User updatedUser = userRepository.findByLogin("linked-accounts")
            .orElseThrow();

        assertThat(updatedUser.getProviderId()).isNull();
    }

    @Test
    @Transactional
    @WithMockUser("linked-accounts")
    void testPermitProviderLinkNeedsTheCsrfToken() throws Exception {
        saveUser("linked-accounts");

        MockHttpSession session = new MockHttpSession();

        restAccountMockMvc.perform(post("/api/account/linked-accounts/{provider}", "GOOGLE").session(session))
            .andExpect(status().isForbidden());

        assertThat(Collections.list(session.getAttributeNames())).noneMatch(name -> name.endsWith(".permission"));

        restAccountMockMvc.perform(
            post("/api/account/linked-accounts/{provider}", "GOOGLE").session(session)
                .with(csrf()))
            .andExpect(status().isNoContent());

        assertThat(Collections.list(session.getAttributeNames())).anyMatch(name -> name.endsWith(".permission"));
    }

    @Test
    @Transactional
    @WithMockUser("mfa")
    void testMfa() throws Exception {
        saveUser("mfa");

        ResultActions setupResultActions = restAccountMockMvc.perform(post("/api/account/mfa/setup").with(csrf()));

        setupResultActions
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$.qrCodeDataUrl").value(startsWith("data:image/png;base64,")))
            .andExpect(jsonPath("$.secret").value(getTotpSecret("mfa")));

        performMfaRequest("enable", Map.of("code", "invalid"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.entityClass").value("AdminUserDTO"))
            .andExpect(jsonPath("$.errorKey").value(AccountErrorType.INVALID_TOTP_CODE.getErrorKey()));

        verifyMfaStatus(false);

        performMfaRequest("enable", Map.of("code", generateTotpCode("mfa")))
            .andExpect(status().isNoContent());

        verifyMfaStatus(true);

        performMfaRequest("disable", Map.of("code", generateTotpCode("mfa"), "password", "WrongPassword1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.entityClass").value("AdminUserDTO"))
            .andExpect(jsonPath("$.errorKey").value(AccountErrorType.INVALID_PASSWORD.getErrorKey()));

        performMfaRequest("disable", Map.of("code", "invalid", "password", "Password1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorKey").value(AccountErrorType.INVALID_TOTP_CODE.getErrorKey()));

        verifyMfaStatus(true);

        performMfaRequest("disable", Map.of("code", generateTotpCode("mfa"), "password", "Password1"))
            .andExpect(status().isNoContent());

        verifyMfaStatus(false);
    }

    private static ManagedUserVM createRegistration(String login) {
        ManagedUserVM managedUserVM = new ManagedUserVM();

        managedUserVM.setLogin(login);
        managedUserVM.setPassword("Password1");
        managedUserVM.setEmail(login + "@example.com");
        managedUserVM.setLangKey(UserConstants.DEFAULT_LANGUAGE);

        return managedUserVM;
    }

    private String generateTotpCode(String login) throws Exception {
        DefaultCodeGenerator codeGenerator = new DefaultCodeGenerator();
        SystemTimeProvider timeProvider = new SystemTimeProvider();

        return codeGenerator.generate(getTotpSecret(login), Math.floorDiv(timeProvider.getTime(), 30));
    }

    private String getTotpSecret(String login) {
        User user = userRepository.findByLogin(login)
            .orElseThrow();

        return user.getTotpSecret();
    }

    private ResultActions performMfaRequest(String operation, Map<String, String> body) throws Exception {
        return restAccountMockMvc.perform(
            post("/api/account/mfa/" + operation)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(body))
                .with(csrf()));
    }

    private User saveUser(String login) {
        User user = new User();

        user.setActivated(true);
        user.setEmail(login + "@example.com");
        user.setLogin(login);
        user.setPassword(passwordEncoder.encode("Password1"));

        return userRepository.save(user);
    }

    private void verifyMfaStatus(boolean totpEnabled) throws Exception {
        restAccountMockMvc.perform(get("/api/account/mfa/status"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totpEnabled").value(totpEnabled));
    }
}
