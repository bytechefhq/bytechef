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

package com.bytechef.platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.commons.util.LocalDateTimeUtils;
import com.bytechef.commons.util.RandomUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.config.UserIntTestConfiguration;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.ProviderLinkStatus;
import com.bytechef.platform.user.dto.SocialUserStatus;
import com.bytechef.platform.user.event.UserDeletingEvent;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.exception.IdentityProviderConflictException;
import com.bytechef.platform.user.exception.InvalidEmailException;
import com.bytechef.platform.user.exception.LoginAlreadyUsedException;
import com.bytechef.platform.user.exception.TotpLockedException;
import com.bytechef.platform.user.exception.UserDeactivatedException;
import com.bytechef.platform.user.repository.AuthorityRepository;
import com.bytechef.platform.user.repository.PersistentTokenRepository;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.exceptions.CodeGenerationException;
import dev.samstevens.totp.time.SystemTimeProvider;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.apache.commons.lang3.RandomStringUtils;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Integration tests for {@link UserService}.
 */
@RecordApplicationEvents
@SpringBootTest(
    classes = {
        CacheConfiguration.class, UserIntTestConfiguration.class
    },
    properties = {
        "bytechef.security.two-factor-authentication.lockout-duration=15m",
        "bytechef.security.two-factor-authentication.max-failed-attempts=3"
    })
@Transactional
class UserServiceIntTest {

    private static final String ACTIVATION_KEY = "invitation-key";
    private static final String AUTH_PROVIDER = "GOOGLE";
    private static final String CURRENT_PASSWORD = "current-password";
    private static final String DEFAULT_LOGIN = "johndoe";
    private static final String DEFAULT_EMAIL = "johndoe@localhost";
    private static final String DEFAULT_FIRSTNAME = "john";
    private static final String DEFAULT_LASTNAME = "doe";
    private static final String DEFAULT_IMAGEURL = "http://placehold.it/50x50";
    private static final String DEFAULT_LANGKEY = "dummy";
    private static final String INVALID_TOTP_CODE = "invalid";
    private static final String NEW_PASSWORD = "new-password";
    private static final String PROVIDER_ID = "provider-id";
    private static final String REGISTRATION_EMAIL = "johndoe@example.com";
    private static final String SISTER_EMAIL = "sister@example.com";
    private static final String SISTER_EMAIL_WITH_DOTLESS_I = "s\u0131ster@example.com";
    private static final String SISTER_EMAIL_WITH_LONG_S = "\u017Fister@example.com";
    private static final String KELVIN_EMAIL = "\u212Aelvin@example.com";
    private static final String TOTP_SECRET = "ABCDEFGHIJKLMNOP";

    @Autowired
    private AuthorityRepository authorityRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PersistentTokenRepository persistentTokenRepository;

    @Autowired
    private PersistentTokenService persistentTokenService;

    @Autowired
    private TenantService tenantService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @MockitoBean
    private DateTimeProvider dateTimeProvider;

    private User user;

    @BeforeEach
    public void init() {
        persistentTokenRepository.deleteAll();

        for (String cacheName : cacheManager.getCacheNames()) {
            Objects.requireNonNull(cacheManager.getCache(cacheName))
                .clear();
        }

        user = new User();

        user.setLogin(DEFAULT_LOGIN);
        user.setPassword(RandomStringUtils.randomAlphanumeric(60));
        user.setActivated(true);
        user.setEmail(DEFAULT_EMAIL);
        user.setFirstName(DEFAULT_FIRSTNAME);
        user.setLastName(DEFAULT_LASTNAME);
        user.setImageUrl(DEFAULT_IMAGEURL);
        user.setLangKey(DEFAULT_LANGKEY);

        when(dateTimeProvider.getNow()).thenReturn(Optional.of(LocalDateTime.now()));
    }

    @Test
    @Transactional
    void testClearActivationKeyClaimsAKeyOnlyOnce() {
        user.setActivated(false);
        user.setActivationKey("invitation-key");
        user.setInvited(true);

        User savedUser = userRepository.save(user);

        long userId = savedUser.getId();

        assertThat(userRepository.clearActivationKey(userId, "invitation-key")).isEqualTo(1);
        assertThat(userRepository.clearActivationKey(userId, "invitation-key")).isZero();
        assertThat(userRepository.findByActivationKey("invitation-key")).isEmpty();
    }

    @Test
    @Transactional
    void testRemoveOldPersistentTokens() {
        userRepository.save(user);

        List<PersistentToken> persistentTokens = persistentTokenRepository.findAllByUserId(user.getId());

        int existingCount = persistentTokens.size();

        LocalDate today = LocalDate.now();

        generateUserToken(user, "1111-1111", today);
        generateUserToken(user, "2222-2222", today.minusDays(32));

        persistentTokens = persistentTokenRepository.findAllByUserId(user.getId());

        assertThat(persistentTokens).hasSize(existingCount + 2);

        userService.removeOldPersistentTokens();

        persistentTokens = persistentTokenRepository.findAllByUserId(user.getId());

        assertThat(persistentTokens).hasSize(existingCount + 1);
    }

    @Test
    @Transactional
    void assertThatUserMustExistToResetPassword() {
        userRepository.save(user);

        Optional<User> maybeUser = userService.requestPasswordReset("invalid.login@localhost");

        assertThat(maybeUser).isNotPresent();

        maybeUser = userService.requestPasswordReset(user.getEmail());

        assertThat(maybeUser).isPresent();
        assertThat(
            maybeUser.orElse(null)
                .getEmail()).isEqualTo(user.getEmail());
        assertThat(
            maybeUser.orElse(null)
                .getResetDate()).isNotNull();
        assertThat(
            maybeUser.orElse(null)
                .getResetKey()).isNotNull();
    }

    @Test
    @Transactional
    void assertThatOnlyActivatedUserCanRequestPasswordReset() {
        user.setActivated(false);

        userRepository.save(user);

        Optional<User> maybeUser = userService.requestPasswordReset(user.getLogin());

        assertThat(maybeUser).isNotPresent();

        userRepository.deleteById(user.getId());
    }

    @Test
    @Transactional
    void assertThatResetKeyMustNotBeOlderThan24Hours() {
        Instant daysAgo = Instant.now()
            .minus(25, ChronoUnit.HOURS);

        String resetKey = RandomUtils.generateResetKey();

        user.setActivated(true);
        user.setResetDate(daysAgo);
        user.setResetKey(resetKey);

        userRepository.save(user);

        Optional<User> maybeUser = userService.completePasswordReset("johndoe2", user.getResetKey());

        assertThat(maybeUser).isNotPresent();

        userRepository.deleteById(user.getId());
    }

    @Test
    @Transactional
    void assertThatResetKeyMustBeValid() {
        Instant daysAgo = Instant.now()
            .minus(25, ChronoUnit.HOURS);

        user.setActivated(true);
        user.setResetDate(daysAgo);
        user.setResetKey("1234");

        userRepository.save(user);

        Optional<User> maybeUser = userService.completePasswordReset("johndoe2", user.getResetKey());

        assertThat(maybeUser).isNotPresent();

        userRepository.deleteById(user.getId());
    }

    @Test
    @Transactional
    void assertThatUserCanResetPassword() {
        String oldPassword = user.getPassword();
        Instant daysAgo = Instant.now()
            .minus(2, ChronoUnit.HOURS);
        String resetKey = RandomUtils.generateResetKey();

        user.setActivated(true);
        user.setResetDate(daysAgo);
        user.setResetKey(resetKey);

        userRepository.save(user);

        Optional<User> maybeUser = userService.completePasswordReset("johndoe2", user.getResetKey());

        assertThat(
            maybeUser).isPresent();
        assertThat(
            maybeUser.orElse(null)
                .getResetDate()).isNull();
        assertThat(
            maybeUser.orElse(null)
                .getResetKey()).isNull();
        assertThat(
            maybeUser.orElse(null)
                .getPassword()).isNotEqualTo(oldPassword);

        userRepository.deleteById(user.getId());
    }

    @Test
    @Transactional
    void assertThatNotActivatedUsersWithNotNullActivationKeyCreatedBefore3DaysAreDeleted() {
        Instant now = Instant.now();

        when(dateTimeProvider.getNow()).thenReturn(Optional.of(now.minus(4, ChronoUnit.DAYS)));

        user.setActivated(false);
        user.setActivationKey(RandomStringUtils.random(20));

        User dbUser = userRepository.save(user);

        dbUser.setCreatedDate(now.minus(4, ChronoUnit.DAYS));

        userRepository.save(user);

        Instant threeDaysAgo = now.minus(3, ChronoUnit.DAYS);

        List<User> users = userRepository.findAllByActivatedIsFalseAndActivationKeyIsNotNullAndCreatedDateBefore(
            LocalDateTimeUtils.toLocalDateTime(threeDaysAgo));

        assertThat(users).isNotEmpty();

        userService.removeNotActivatedUsers();

        users = userRepository.findAllByActivatedIsFalseAndActivationKeyIsNotNullAndCreatedDateBefore(
            LocalDateTimeUtils.toLocalDateTime(threeDaysAgo));

        assertThat(users).isEmpty();
    }

    @Test
    @Transactional
    void assertThatNotActivatedUsersWithNullActivationKeyCreatedBefore3DaysAreNotDeleted() {
        Instant now = Instant.now();

        when(dateTimeProvider.getNow()).thenReturn(Optional.of(now.minus(4, ChronoUnit.DAYS)));

        user.setActivated(false);

        User dbUser = userRepository.save(user);

        dbUser.setCreatedDate(now.minus(4, ChronoUnit.DAYS));

        userRepository.save(user);

        Instant threeDaysAgo = now.minus(3, ChronoUnit.DAYS);

        List<User> users = userRepository.findAllByActivatedIsFalseAndActivationKeyIsNotNullAndCreatedDateBefore(
            LocalDateTimeUtils.toLocalDateTime(threeDaysAgo));

        assertThat(users).isEmpty();

        userService.removeNotActivatedUsers();

        Optional<User> maybeDbUser = userRepository.findById(dbUser.getId());

        assertThat(maybeDbUser).contains(dbUser);
    }

    @Test
    @Transactional
    void testActivateInvitationSetsThePasswordAndActivatesTheAccount() {
        long inviteeId = saveInvitee(Instant.now()
            .minus(1, ChronoUnit.HOURS), true);

        assertThat(userService.activateInvitation(ACTIVATION_KEY, NEW_PASSWORD)).isPresent();

        User invitee = userRepository.findById(inviteeId)
            .orElseThrow();

        assertThat(invitee.isActivated()).isTrue();
        assertThat(invitee.getActivationKey()).isNull();
        assertThat(invitee.isInvited()).isFalse();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, invitee.getPassword())).isTrue();
    }

    @Test
    @Transactional
    void testActivateInvitationRefusesAKeyAnotherRequestClaimedFirst() {
        long inviteeId = saveInvitee(Instant.now()
            .minus(1, ChronoUnit.HOURS), true);

        String originalPassword = user.getPassword();

        doReturn(0).when(userRepository)
            .clearActivationKey(anyLong(), anyString());

        assertThat(userService.activateInvitation(ACTIVATION_KEY, NEW_PASSWORD)).isEmpty();

        User invitee = userRepository.findById(inviteeId)
            .orElseThrow();

        assertThat(invitee.isActivated()).isFalse();
        assertThat(invitee.getPassword()).isEqualTo(originalPassword);
    }

    @Test
    @Transactional
    void testActivateInvitationRefusesAPendingSignUp() {
        long userId = saveInvitee(Instant.now()
            .minus(1, ChronoUnit.HOURS), false);

        String originalPassword = user.getPassword();

        assertThat(userService.activateInvitation(ACTIVATION_KEY, NEW_PASSWORD)).isEmpty();

        User pendingUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(pendingUser.isActivated()).isFalse();
        assertThat(pendingUser.getActivationKey()).isEqualTo(ACTIVATION_KEY);
        assertThat(pendingUser.getPassword()).isEqualTo(originalPassword);
    }

    @Test
    @Transactional
    void testActivateRegistrationRefusesAnInvitationKey() {
        long inviteeId = saveInvitee(Instant.now()
            .minus(1, ChronoUnit.HOURS), true);

        assertThat(userService.activateRegistration(ACTIVATION_KEY)).isEmpty();

        User invitee = userRepository.findById(inviteeId)
            .orElseThrow();

        assertThat(invitee.isActivated()).isFalse();
        assertThat(invitee.getActivationKey()).isEqualTo(ACTIVATION_KEY);
    }

    @Test
    @Transactional
    void testActivateRegistrationActivatesAPendingSignUp() {
        long userId = saveInvitee(Instant.now()
            .minus(1, ChronoUnit.HOURS), false);

        assertThat(userService.activateRegistration(ACTIVATION_KEY)).isPresent();

        User activatedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(activatedUser.isActivated()).isTrue();
        assertThat(activatedUser.getActivationKey()).isNull();
    }

    @Test
    @Transactional
    void testExpiredInvitationIsRefusedAndTheAccountStaysInactive() {
        long inviteeId = saveInvitee(Instant.now()
            .minus(4, ChronoUnit.DAYS), true);

        String originalPassword = user.getPassword();

        assertThat(userService.activateInvitation(ACTIVATION_KEY, NEW_PASSWORD)).isEmpty();

        User invitee = userRepository.findById(inviteeId)
            .orElseThrow();

        assertThat(invitee.isActivated()).isFalse();
        assertThat(invitee.getActivationKey()).isEqualTo(ACTIVATION_KEY);
        assertThat(invitee.getPassword()).isEqualTo(originalPassword);
    }

    @Test
    @Transactional
    void testUsedInvitationCannotBeUsedASecondTime() {
        long inviteeId = saveInvitee(Instant.now()
            .minus(1, ChronoUnit.HOURS), true);

        assertThat(userService.activateInvitation(ACTIVATION_KEY, NEW_PASSWORD)).isPresent();
        assertThat(userService.activateInvitation(ACTIVATION_KEY, "attacker-password")).isEmpty();

        User invitee = userRepository.findById(inviteeId)
            .orElseThrow();

        assertThat(passwordEncoder.matches(NEW_PASSWORD, invitee.getPassword())).isTrue();
    }

    @Test
    @Transactional
    void testUsedResetKeyCannotBeUsedASecondTime() {
        String resetKey = RandomUtils.generateResetKey();

        user.setResetDate(Instant.now()
            .minus(1, ChronoUnit.HOURS));
        user.setResetKey(resetKey);

        User savedUser = userRepository.save(user);

        long userId = Objects.requireNonNull(savedUser.getId());

        generateUserToken(savedUser, "1111-1111", LocalDate.now());

        assertThat(userService.completePasswordReset(NEW_PASSWORD, resetKey)).isPresent();
        assertThat(persistentTokenRepository.findAllByUserId(userId)).isEmpty();
        assertThat(userService.completePasswordReset("attacker-password", resetKey)).isEmpty();

        User resetUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(passwordEncoder.matches(NEW_PASSWORD, resetUser.getPassword())).isTrue();
    }

    @Test
    @Transactional
    void testRegisterUserKeepsADeactivatedUserWithTheSameLogin() {
        long userId = saveDeactivatedUser();

        AdminUserDTO adminUserDTO = createRegistration(DEFAULT_LOGIN, "other@example.com");

        assertThatThrownBy(() -> userService.registerUser(adminUserDTO, NEW_PASSWORD))
            .isInstanceOf(LoginAlreadyUsedException.class);

        assertThat(userRepository.findById(userId)).isPresent();
        assertThat(findAllUsers()).extracting(User::getEmail)
            .doesNotContain("other@example.com");
    }

    @Test
    @Transactional
    void testRegisterUserKeepsADeactivatedUserWithTheSameEmail() {
        long userId = saveDeactivatedUser();

        AdminUserDTO adminUserDTO = createRegistration("other-login", REGISTRATION_EMAIL);

        assertThatThrownBy(() -> userService.registerUser(adminUserDTO, NEW_PASSWORD))
            .isInstanceOf(EmailAlreadyUsedException.class);

        assertThat(userRepository.findById(userId)).isPresent();
        assertThat(findAllUsers()).extracting(User::getLogin)
            .doesNotContain("other-login");
    }

    @Test
    @Transactional
    void testRegisterUserKeepsAPendingInvitation() {
        user.setEmail(REGISTRATION_EMAIL);

        long inviteeId = saveInvitee(Instant.now()
            .minus(1, ChronoUnit.HOURS), true);

        AdminUserDTO adminUserDTO = createRegistration("other-login", REGISTRATION_EMAIL);

        assertThatThrownBy(() -> userService.registerUser(adminUserDTO, NEW_PASSWORD))
            .isInstanceOf(EmailAlreadyUsedException.class);

        User invitee = userRepository.findById(inviteeId)
            .orElseThrow();

        assertThat(invitee.isInvited()).isTrue();
        assertThat(invitee.getActivationKey()).isEqualTo(ACTIVATION_KEY);
    }

    @Test
    @Transactional
    void testRegisterUserReplacesAPendingRegistration() {
        user.setEmail(REGISTRATION_EMAIL);

        long pendingUserId = saveInvitee(Instant.now()
            .minus(1, ChronoUnit.HOURS), false);

        User registeredUser = userService.registerUser(
            createRegistration(DEFAULT_LOGIN, REGISTRATION_EMAIL), NEW_PASSWORD);

        assertThat(userRepository.findById(pendingUserId)).isEmpty();
        assertThat(registeredUser.getId()).isNotEqualTo(pendingUserId);

        User storedUser = userRepository.findById(Objects.requireNonNull(registeredUser.getId()))
            .orElseThrow();

        assertThat(storedUser.getLogin()).isEqualTo(DEFAULT_LOGIN);
        assertThat(storedUser.getActivationKey()).isNotNull()
            .isNotEqualTo(ACTIVATION_KEY);
    }

    @Test
    @Transactional
    void testSaveEvictsTheCachedLoginAndEmailOfTheStoredAndTheSavedUser() {
        User savedUser = userRepository.save(user);

        Cache usersByLoginCache = Objects.requireNonNull(cacheManager.getCache(UserRepository.USERS_BY_LOGIN_CACHE));
        Cache usersByEmailCache = Objects.requireNonNull(cacheManager.getCache(UserRepository.USERS_BY_EMAIL_CACHE));

        String oldLoginKey = TenantCacheKeyUtils.getKey(DEFAULT_LOGIN);
        String oldEmailKey = TenantCacheKeyUtils.getKey(DEFAULT_EMAIL);
        String newLoginKey = TenantCacheKeyUtils.getKey("janedoe");
        String newEmailKey = TenantCacheKeyUtils.getKey("janedoe@localhost");

        usersByLoginCache.put(oldLoginKey, Optional.of(savedUser));
        usersByEmailCache.put(oldEmailKey, Optional.of(savedUser));
        usersByLoginCache.put(newLoginKey, Optional.empty());
        usersByEmailCache.put(newEmailKey, Optional.empty());

        savedUser.setActivated(false);
        savedUser.setEmail("janedoe@localhost");
        savedUser.setLogin("janedoe");

        userService.save(savedUser);

        assertThat(usersByLoginCache.get(oldLoginKey)).isNull();
        assertThat(usersByEmailCache.get(oldEmailKey)).isNull();
        assertThat(usersByLoginCache.get(newLoginKey)).isNull();
        assertThat(usersByEmailCache.get(newEmailKey)).isNull();

        User storedUser = userRepository.findById(Objects.requireNonNull(savedUser.getId()))
            .orElseThrow();

        assertThat(storedUser.getLogin()).isEqualTo("janedoe");
        assertThat(storedUser.isActivated()).isFalse();
    }

    @Test
    @Transactional
    void testCreateAndUpdatePersistTheExternalId() {
        AdminUserDTO adminUserDTO = createRegistration(DEFAULT_LOGIN, REGISTRATION_EMAIL);

        adminUserDTO.setExternalId("00u-external");

        User createdUser = userService.create(adminUserDTO);

        long userId = Objects.requireNonNull(createdUser.getId());

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.getExternalId()).isEqualTo("00u-external");

        AdminUserDTO storedAdminUserDTO = new AdminUserDTO(storedUser, List.of());

        storedAdminUserDTO.setFirstName("Janet");

        userService.update(storedAdminUserDTO);

        storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.getFirstName()).isEqualTo("Janet");
        assertThat(storedUser.getExternalId()).isEqualTo("00u-external");

        adminUserDTO.setId(userId);
        adminUserDTO.setExternalId("00u-replaced");

        userService.update(adminUserDTO);

        storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.getExternalId()).isEqualTo("00u-replaced");
    }

    @Test
    @Transactional
    void testGetUsersByExternalIdMatchesTheExternalIdExactly() {
        user.setExternalId("00u-external");

        User firstUser = userRepository.save(user);

        User secondUser = new User();

        secondUser.setActivated(false);
        secondUser.setEmail(REGISTRATION_EMAIL);
        secondUser.setExternalId("00u-external");
        secondUser.setLogin("janedoe");
        secondUser.setPassword(RandomStringUtils.randomAlphanumeric(60));

        secondUser = userRepository.save(secondUser);

        User thirdUser = new User();

        thirdUser.setActivated(true);
        thirdUser.setEmail("other@example.com");
        thirdUser.setExternalId("00U-EXTERNAL");
        thirdUser.setLogin("other");
        thirdUser.setPassword(RandomStringUtils.randomAlphanumeric(60));

        userRepository.save(thirdUser);

        assertThat(userService.getUsersByExternalId("00u-external"))
            .extracting(User::getId)
            .containsExactly(firstUser.getId(), secondUser.getId());
        assertThat(userService.getUsersByExternalId(DEFAULT_EMAIL)).isEmpty();
        assertThat(userService.getUsersByExternalId("00u")).isEmpty();
    }

    @Test
    void testPostgresUpperMapsTheLookAlikeCharactersToAsciiLetters() {
        assertThat(jdbcTemplate.queryForObject("SELECT UPPER(CAST(? AS VARCHAR))", String.class, "\u0131"))
            .isEqualTo("I");
        assertThat(jdbcTemplate.queryForObject("SELECT UPPER(CAST(? AS VARCHAR))", String.class, "\u017F"))
            .isEqualTo("S");
    }

    @ParameterizedTest
    @MethodSource("lookAlikeEmails")
    void testFetchUserByEmailIgnoresALookAlikeEmail(String storedEmail, String requestedEmail) {
        saveUser("stored", storedEmail);

        assertThat(userService.fetchUserByEmail(requestedEmail)).isEmpty();
    }

    @Test
    void testFetchUserByEmailIgnoresOrdinaryCaseDifferences() {
        User storedUser = saveUser("sister", SISTER_EMAIL);
        User storedMixedCaseUser = saveUser("ada", "Ada@Example.com");

        assertThat(userService.fetchUserByEmail("Sister@Example.COM")).map(User::getId)
            .contains(storedUser.getId());
        assertThat(userService.fetchUserByEmail(SISTER_EMAIL)).map(User::getId)
            .contains(storedUser.getId());
        assertThat(userService.fetchUserByEmail("ada@example.com")).map(User::getId)
            .contains(storedMixedCaseUser.getId());
        assertThat(userService.fetchUserByEmail("Ada@Example.com")).map(User::getId)
            .contains(storedMixedCaseUser.getId());
    }

    @Test
    void testFetchUserByEmailFindsTheRightUserWhenLookAlikeRowsExist() {
        User sister = saveUser("sister", SISTER_EMAIL);
        User dotlessSister = saveUser("dotless", SISTER_EMAIL_WITH_DOTLESS_I);
        User longSister = saveUser("long", SISTER_EMAIL_WITH_LONG_S);

        assertThat(userService.fetchUserByEmail(SISTER_EMAIL)).map(User::getId)
            .contains(sister.getId());
        assertThat(userService.fetchUserByEmail(SISTER_EMAIL_WITH_DOTLESS_I)).map(User::getId)
            .contains(dotlessSister.getId());
        assertThat(userService.fetchUserByEmail(SISTER_EMAIL_WITH_LONG_S)).map(User::getId)
            .contains(longSister.getId());
    }

    @Test
    void testFetchUserByEmailRefusesTwoRowsThatDifferOnlyInCase() {
        saveUser("lower", SISTER_EMAIL);
        saveUser("mixed", "Sister@Example.com");

        assertThat(userService.fetchUserByEmail(SISTER_EMAIL)).isEmpty();
    }

    @Test
    void testFetchUserByEmailIgnoresAKelvinSign() {
        saveUser("kelvin", "kelvin@example.com");

        assertThat(userService.fetchUserByEmail(KELVIN_EMAIL)).isEmpty();
    }

    @Test
    void testFetchUserByEmailNeverMatchesANullEmail() {
        saveUser("no-email", null);

        assertThat(userService.fetchUserByEmail(null)).isEmpty();
    }

    @Test
    void testFetchUserByEmailSeesAChangeSavedAfterAMixedCaseLookup() {
        User storedUser = saveUser("sister", SISTER_EMAIL);

        assertThat(userService.fetchUserByEmail("Sister@Example.com")).map(User::getFirstName)
            .contains(DEFAULT_FIRSTNAME);

        User changedUser = userRepository.findById(Objects.requireNonNull(storedUser.getId()))
            .orElseThrow();

        changedUser.setFirstName("changed");

        userService.save(changedUser);

        assertThat(userService.fetchUserByEmail("Sister@Example.com")).map(User::getFirstName)
            .contains("changed");
    }

    @ParameterizedTest
    @MethodSource("lookAlikeEmails")
    void testSocialSignInWithALookAlikeEmailIsRefused(String storedEmail, String requestedEmail) {
        long userId = Objects.requireNonNull(saveUser("stored", storedEmail).getId());

        for (boolean autoProvision : List.of(true, false)) {
            assertThatThrownBy(() -> signIn(requestedEmail, autoProvision))
                .isInstanceOf(IllegalStateException.class);
        }

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.getProviderId()).isNull();
        assertThat(findAllUsers()).extracting(User::getEmail)
            .doesNotContain(requestedEmail);
    }

    @Test
    void testSocialSignInRefusesAKelvinSign() {
        assertThatThrownBy(() -> signIn(KELVIN_EMAIL, true)).isInstanceOf(IllegalStateException.class);

        long userId = Objects.requireNonNull(saveUser("kelvin", "kelvin@example.com").getId());

        assertThatThrownBy(() -> signIn(KELVIN_EMAIL, true)).isInstanceOf(IllegalStateException.class);

        assertThat(userRepository.findById(userId)).map(User::getProviderId)
            .isEmpty();
    }

    @Test
    void testSocialSignInLinksTheExactUserWhenLookAlikeRowsExist() {
        saveUser("dotless", SISTER_EMAIL_WITH_DOTLESS_I);

        User sister = saveUser("sister", SISTER_EMAIL);

        User signedInUser = signIn("Sister@Example.com", false);

        assertThat(signedInUser.getId()).isEqualTo(sister.getId());
        assertThat(signedInUser.getProviderId()).isEqualTo(PROVIDER_ID);
    }

    @Test
    void testSocialSignInRefusesTwoRowsThatDifferOnlyInCase() {
        saveUser("lower", SISTER_EMAIL);
        saveUser("mixed", "Sister@Example.com");

        assertThatThrownBy(() -> signIn(SISTER_EMAIL, true)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testSocialSignInOfALinkedUserDoesNotNeedAnEmail() {
        User sister = saveUser("sister", SISTER_EMAIL);

        signIn(SISTER_EMAIL, false);

        assertThat(signIn(null, false).getId()).isEqualTo(sister.getId());
        assertThat(signIn("renamed@example.com", false).getId()).isEqualTo(sister.getId());
    }

    @Test
    void testSocialSignInWithoutAnEmailIsRefusedForAnUnknownIdentity() {
        saveUser("no-email", null);

        assertThatThrownBy(() -> signIn(null, true)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testSocialSignInProvisionsAnUnknownEmailInLowerCase() {
        User signedInUser = signIn("New.User@Example.com", true);

        assertThat(signedInUser.getEmail()).isEqualTo("new.user@example.com");
        assertThat(signedInUser.getLogin()).isEqualTo("new.user@example.com");
    }

    @Test
    void testSocialSignInActivatesAnInvitedUser() {
        user.setEmail(SISTER_EMAIL);

        long inviteeId = saveInvitee(Instant.now(), true);

        User signedInUser = signIn("Sister@example.com", false);

        assertThat(signedInUser.getId()).isEqualTo(inviteeId);
        assertThat(signedInUser.isActivated()).isTrue();
        assertThat(signedInUser.isInvited()).isFalse();
        assertThat(signIn("Sister@example.com", false).getId()).isEqualTo(inviteeId);
    }

    @Test
    void testSocialSignInReplacesThePasswordOfAPendingRegistration() {
        String registrantPassword = "registrant-password";

        User registeredUser = userService.registerUser(
            createRegistration("registrant", SISTER_EMAIL), registrantPassword);

        assertThat(passwordEncoder.matches(registrantPassword, registeredUser.getPassword())).isTrue();

        registeredUser.setResetDate(Instant.now());
        registeredUser.setResetKey("reset-key");

        userRepository.save(registeredUser);

        generateUserToken(registeredUser, "1111-1111", LocalDate.now());

        User signedInUser = signIn(SISTER_EMAIL, false);

        User storedUser = userRepository.findById(Objects.requireNonNull(signedInUser.getId()))
            .orElseThrow();

        assertThat(storedUser.getId()).isEqualTo(registeredUser.getId());
        assertThat(storedUser.isActivated()).isTrue();
        assertThat(storedUser.getActivationKey()).isNull();
        assertThat(storedUser.getPassword()).isNotNull();
        assertThat(passwordEncoder.matches(registrantPassword, storedUser.getPassword())).isFalse();
        assertThat(storedUser.getResetDate()).isNull();
        assertThat(userService.completePasswordReset(NEW_PASSWORD, "reset-key")).isEmpty();
        assertThat(persistentTokenRepository.findAllByUserId(storedUser.getId())).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testSocialSignInRefusesADeactivatedUser(boolean autoProvision) {
        user.setPassword(passwordEncoder.encode(NEW_PASSWORD));

        long userId = saveDeactivatedUser();

        assertThatThrownBy(() -> signIn(REGISTRATION_EMAIL, autoProvision)).isInstanceOf(IllegalStateException.class);

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.isActivated()).isFalse();
        assertThat(storedUser.getProviderId()).isNull();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, storedUser.getPassword())).isTrue();
    }

    @Test
    void testSocialSignInRefusesADeactivatedLinkedUser() {
        User sister = saveUser("sister", SISTER_EMAIL);

        signIn(SISTER_EMAIL, false);

        changeActivated(Objects.requireNonNull(sister.getId()), false);

        assertThatThrownBy(() -> signIn(SISTER_EMAIL, true)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> signIn(null, true)).isInstanceOf(IllegalStateException.class);

        assertThat(userRepository.findById(sister.getId())).map(User::isActivated)
            .contains(false);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testSocialSignInRefusesAnInvitedUserThatWasActivatedAndDeactivatedLater(boolean invited) {
        user.setEmail(SISTER_EMAIL);

        long userId = saveInvitee(Instant.now(), invited);

        changeActivated(userId, true);
        changeActivated(userId, false);

        assertThatThrownBy(() -> signIn(SISTER_EMAIL, false)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testSocialSignInRefusesAnInvitedUserThatWasDeactivatedThroughAnUpdate() {
        user.setEmail(SISTER_EMAIL);

        long userId = saveInvitee(Instant.now(), true);

        changeActivated(userId, true);

        User activatedUser = userRepository.findById(userId)
            .orElseThrow();

        AdminUserDTO adminUserDTO = new AdminUserDTO(activatedUser, List.of());

        adminUserDTO.setActivated(false);

        userService.update(adminUserDTO);

        assertThatThrownBy(() -> signIn(SISTER_EMAIL, false)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testUpdateOfAnInvitedUserKeepsTheInvitation() {
        user.setEmail(SISTER_EMAIL);

        long userId = saveInvitee(Instant.now(), true);

        User invitedUser = userRepository.findById(userId)
            .orElseThrow();

        userService.update(new AdminUserDTO(invitedUser, List.of()));

        assertThat(signIn(SISTER_EMAIL, false).getId()).isEqualTo(userId);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void testSocialSignInClearsTheCachesAfterTheCommit() {
        Cache usersByLoginCache = Objects.requireNonNull(cacheManager.getCache(UserRepository.USERS_BY_LOGIN_CACHE));
        Object cacheKey = TenantCacheKeyUtils.getKey("sister");
        List<String> emails = List.of(SISTER_EMAIL, SISTER_EMAIL);
        User sister = saveUser("sister", SISTER_EMAIL);
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        try {
            for (String email : emails) {
                transactionTemplate.executeWithoutResult(status -> {
                    signIn(email, false);

                    usersByLoginCache.put(cacheKey, Optional.of(sister));
                });

                assertThat(usersByLoginCache.get(cacheKey)).isNull();
            }
        } finally {
            userRepository.deleteById(Objects.requireNonNull(sister.getId()));
        }
    }

    @Test
    void testSocialUserStatusTellsALinkedUserFromAnUnlinkedOne() {
        userRepository.save(user);

        assertThat(userService.getSocialUserStatus("GOOGLE", PROVIDER_ID, DEFAULT_EMAIL))
            .isEqualTo(SocialUserStatus.UNLINKED);

        signIn(DEFAULT_EMAIL, false);

        assertThat(userService.getSocialUserStatus("GOOGLE", PROVIDER_ID, DEFAULT_EMAIL))
            .isEqualTo(SocialUserStatus.EXISTING);
        assertThat(userService.getSocialUserStatus("GITHUB", PROVIDER_ID, DEFAULT_EMAIL))
            .isEqualTo(SocialUserStatus.UNLINKED);
    }

    @ParameterizedTest
    @CsvSource({
        "false,true", "true,false"
    })
    void testRegistrationPendingIgnoresAnInvitation(boolean invited, boolean pending) {
        saveInvitee(Instant.now(), invited);

        assertThat(userService.isRegistrationPending(user.getActivationKey())).isEqualTo(pending);
        assertThat(userService.isRegistrationPending("unknown-key")).isFalse();
    }

    @Test
    void testSocialSignInKeepsTheAccessOfAnActivatedUser() {
        user.setEmail(REGISTRATION_EMAIL);
        user.setPassword(passwordEncoder.encode(NEW_PASSWORD));
        user.setResetDate(Instant.now());
        user.setResetKey("reset-key");

        User savedUser = userRepository.save(user);

        long userId = Objects.requireNonNull(savedUser.getId());

        generateUserToken(user, "1111-1111", LocalDate.now());

        signIn(REGISTRATION_EMAIL, false);

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(passwordEncoder.matches(NEW_PASSWORD, storedUser.getPassword())).isTrue();
        assertThat(storedUser.getResetKey()).isEqualTo("reset-key");
        assertThat(persistentTokenRepository.findAllByUserId(userId)).hasSize(1);
    }

    @ParameterizedTest
    @MethodSource("lookAlikeEmails")
    void testRequestPasswordResetIgnoresALookAlikeEmail(String storedEmail, String requestedEmail) {
        saveUser("stored", storedEmail);

        assertThat(userService.requestPasswordReset(requestedEmail)).isEmpty();
        assertThat(findAllUsers()).extracting(User::getResetKey)
            .containsOnlyNulls();
    }

    @Test
    void testRequestPasswordResetIgnoresOrdinaryCaseDifferences() {
        User sister = saveUser("sister", SISTER_EMAIL);

        saveUser("dotless", SISTER_EMAIL_WITH_DOTLESS_I);

        assertThat(userService.requestPasswordReset("Sister@Example.com")).map(User::getId)
            .contains(sister.getId());
    }

    @ParameterizedTest
    @MethodSource("lookAlikeEmails")
    void testRegisterUserKeepsAPendingRegistrationWithALookAlikeEmail(String storedEmail, String requestedEmail) {
        user.setEmail(storedEmail);

        long pendingUserId = saveInvitee(Instant.now(), false);

        AdminUserDTO adminUserDTO = createRegistration("other-login", requestedEmail);

        assertThatThrownBy(() -> userService.registerUser(adminUserDTO, NEW_PASSWORD))
            .isInstanceOf(EmailAlreadyUsedException.class);

        assertThat(userRepository.findById(pendingUserId)).isPresent();
        assertThat(findAllUsers()).extracting(User::getLogin)
            .doesNotContain("other-login");
    }

    @ParameterizedTest
    @MethodSource("lookAlikeEmails")
    void testRegisterUserKeepsAPendingRegistrationWithTheSameLoginAndALookAlikeEmail(
        String storedEmail, String requestedEmail) {

        user.setEmail(storedEmail);

        long pendingUserId = saveInvitee(Instant.now(), false);

        AdminUserDTO adminUserDTO = createRegistration(DEFAULT_LOGIN, requestedEmail);

        assertThatThrownBy(() -> userService.registerUser(adminUserDTO, NEW_PASSWORD))
            .isInstanceOf(EmailAlreadyUsedException.class);

        assertThat(userRepository.findById(pendingUserId)).isPresent();
        assertThat(findAllUsers()).extracting(User::getEmail)
            .doesNotContain(requestedEmail);
    }

    @ParameterizedTest
    @MethodSource("lookAlikeEmails")
    void testRegisterUserKeepsALookAlikeRegistrationThatWasSavedAfterTheFirstCheck(
        String storedEmail, String requestedEmail) {

        user.setEmail(storedEmail);

        long pendingUserId = saveInvitee(Instant.now(), false);

        User pendingUser = userRepository.findById(pendingUserId)
            .orElseThrow();

        doReturn(List.of(), List.of(pendingUser))
            .when(userRepository)
            .findAllByEmailIgnoreCaseOrderById(anyString());

        AdminUserDTO adminUserDTO = createRegistration("other-login", requestedEmail);

        assertThatThrownBy(() -> userService.registerUser(adminUserDTO, NEW_PASSWORD))
            .isInstanceOf(EmailAlreadyUsedException.class);

        assertThat(userRepository.findById(pendingUserId)).isPresent();
    }

    @ParameterizedTest
    @MethodSource("lookAlikeEmails")
    void testCreateAndUpdateRefuseALookAlikeEmail(String storedEmail, String requestedEmail) {
        saveUser("stored", storedEmail);

        AdminUserDTO createdAdminUserDTO = createRegistration("other-login", requestedEmail);

        assertThatThrownBy(() -> userService.create(createdAdminUserDTO))
            .isInstanceOf(EmailAlreadyUsedException.class);

        User otherUser = saveUser("other-login", "other@example.com");

        AdminUserDTO updatedAdminUserDTO = new AdminUserDTO(otherUser, List.of());

        updatedAdminUserDTO.setEmail(requestedEmail);

        assertThatThrownBy(() -> userService.update(updatedAdminUserDTO))
            .isInstanceOf(EmailAlreadyUsedException.class);

        assertThat(findAllUsers()).extracting(User::getEmail)
            .doesNotContain(requestedEmail);
    }

    @Test
    void testUpdateKeepsWorkingForAUserWhoseEmailAlreadyHasALookAlike() {
        User sister = saveUser("sister", SISTER_EMAIL);

        saveUser("dotless", SISTER_EMAIL_WITH_DOTLESS_I);

        AdminUserDTO adminUserDTO = new AdminUserDTO(sister, List.of());

        adminUserDTO.setEmail("Sister@Example.com");
        adminUserDTO.setFirstName("changed");

        assertThat(userService.update(adminUserDTO)).map(User::getFirstName)
            .contains("changed");
    }

    @Test
    void testLinkProviderSaysWhyItLinksNothing() {
        User managedUser = saveUser("managed", "managed@example.com");

        managedUser.setIdentityProviderId(1L);

        userRepository.save(managedUser);

        User ssoUser = saveUser("sso", "sso@example.com");

        ssoUser.setAuthProvider("SSO-1");
        ssoUser.setProviderId("sso-subject");

        userRepository.save(ssoUser);

        User deactivatedUser = saveUser("deactivated", "deactivated@example.com");

        deactivatedUser.setActivated(false);

        userRepository.save(deactivatedUser);

        saveUser("linked", "linked@example.com");

        assertThat(userService.linkProvider("managed", "GOOGLE", PROVIDER_ID))
            .isEqualTo(ProviderLinkStatus.MANAGED_BY_IDENTITY_PROVIDER);
        assertThat(userService.linkProvider("sso", "GOOGLE", PROVIDER_ID))
            .isEqualTo(ProviderLinkStatus.MANAGED_BY_IDENTITY_PROVIDER);
        assertThat(userService.linkProvider("deactivated", "GOOGLE", PROVIDER_ID))
            .isEqualTo(ProviderLinkStatus.USER_NOT_FOUND);
        assertThat(userService.linkProvider("unknown", "GOOGLE", PROVIDER_ID))
            .isEqualTo(ProviderLinkStatus.USER_NOT_FOUND);
        assertThat(userRepository.findByAuthProviderAndProviderId("GOOGLE", PROVIDER_ID)).isEmpty();

        assertThat(userService.linkProvider("linked", "GOOGLE", PROVIDER_ID)).isEqualTo(ProviderLinkStatus.LINKED);
        assertThat(userService.linkProvider("linked", "GOOGLE", PROVIDER_ID)).isEqualTo(ProviderLinkStatus.LINKED);
        assertThat(userService.linkProvider("linked", "GITHUB", PROVIDER_ID))
            .isEqualTo(ProviderLinkStatus.ACCOUNT_ALREADY_LINKED);
        assertThatThrownBy(() -> userService.linkProvider("linked", "GITHUB", null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    private User saveUser(String login, String email) {
        User newUser = new User();

        newUser.setActivated(true);
        newUser.setEmail(email);
        newUser.setFirstName(DEFAULT_FIRSTNAME);
        newUser.setLogin(login);
        newUser.setPassword(RandomStringUtils.randomAlphanumeric(60));

        return userRepository.save(newUser);
    }

    private User signIn(String email, boolean autoProvision) {
        return userService.findOrCreateSocialUser(
            email, DEFAULT_FIRSTNAME, DEFAULT_LASTNAME, DEFAULT_IMAGEURL, "GOOGLE", PROVIDER_ID, autoProvision,
            "ROLE_USER", null);
    }

    private static Stream<Arguments> lookAlikeEmails() {
        return Stream.of(
            Arguments.of(SISTER_EMAIL, SISTER_EMAIL_WITH_DOTLESS_I),
            Arguments.of(SISTER_EMAIL, SISTER_EMAIL_WITH_LONG_S),
            Arguments.of("kelvin@example.com", KELVIN_EMAIL),
            Arguments.of(SISTER_EMAIL_WITH_DOTLESS_I, SISTER_EMAIL),
            Arguments.of(SISTER_EMAIL_WITH_LONG_S, SISTER_EMAIL));
    }

    private List<User> findAllUsers() {
        return userRepository.findAll();
    }

    private static AdminUserDTO createRegistration(String login, String email) {
        AdminUserDTO adminUserDTO = new AdminUserDTO();

        adminUserDTO.setEmail(email);
        adminUserDTO.setFirstName(DEFAULT_FIRSTNAME);
        adminUserDTO.setLangKey(DEFAULT_LANGKEY);
        adminUserDTO.setLastName(DEFAULT_LASTNAME);
        adminUserDTO.setLogin(login);

        return adminUserDTO;
    }

    private void changeActivated(long userId, boolean activated) {
        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        storedUser.setActivated(activated);

        userService.save(storedUser);
    }

    private long saveDeactivatedUser() {
        user.setActivated(false);
        user.setActivationKey(null);
        user.setEmail(REGISTRATION_EMAIL);

        User savedUser = userRepository.save(user);

        return Objects.requireNonNull(savedUser.getId());
    }

    @Test
    void testVerifyTotpCodeLocksAfterMaxFailedAttempts() throws CodeGenerationException {
        long userId = saveTotpUser(0, null);

        for (int attempt = 0; attempt < 3; attempt++) {
            assertThat(userService.verifyTotpCode(DEFAULT_LOGIN, INVALID_TOTP_CODE)).isFalse();
        }

        User lockedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(lockedUser.getFailedTotpAttempts()).isEqualTo(3);
        assertThat(lockedUser.getTotpLockoutUntil()).isAfter(Instant.now());

        String validTotpCode = generateValidTotpCode();

        assertThatThrownBy(() -> userService.verifyTotpCode(DEFAULT_LOGIN, validTotpCode))
            .isInstanceOf(TotpLockedException.class);
    }

    @Test
    void testVerifyTotpCodeOfADeactivatedUserIsRefused() throws CodeGenerationException {
        long userId = saveTotpUser(0, null);

        userService.deactivate(userId);

        assertThat(userService.verifyTotpCode(DEFAULT_LOGIN, generateValidTotpCode())).isFalse();
    }

    @Test
    void testVerifyTotpCodeBelowMaxFailedAttemptsDoesNotLock() {
        long userId = saveTotpUser(0, null);

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThat(userService.verifyTotpCode(DEFAULT_LOGIN, INVALID_TOTP_CODE)).isFalse();
        }

        User unlockedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(unlockedUser.getFailedTotpAttempts()).isEqualTo(2);
        assertThat(unlockedUser.getTotpLockoutUntil()).isNull();
    }

    @Test
    void testVerifyTotpCodeWithValidCodeResetsFailedAttempts() throws CodeGenerationException {
        long userId = saveTotpUser(2, null);

        assertThat(userService.verifyTotpCode(DEFAULT_LOGIN, generateValidTotpCode())).isTrue();

        User verifiedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(verifiedUser.getFailedTotpAttempts()).isZero();
        assertThat(verifiedUser.getTotpLockoutUntil()).isNull();
    }

    @Test
    void testVerifyTotpCodeAfterLockoutExpiresAcceptsValidCode() throws CodeGenerationException {
        long userId = saveTotpUser(
            3, Instant.now()
                .minus(1, ChronoUnit.MINUTES));

        assertThat(userService.verifyTotpCode(DEFAULT_LOGIN, generateValidTotpCode())).isTrue();

        User verifiedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(verifiedUser.getFailedTotpAttempts()).isZero();
        assertThat(verifiedUser.getTotpLockoutUntil()).isNull();
    }

    @Test
    void testVerifyTotpCodeAfterLockoutExpiresLocksAgainOnInvalidCode() throws CodeGenerationException {
        long userId = saveTotpUser(
            3, Instant.now()
                .minus(1, ChronoUnit.MINUTES));

        assertThat(userService.verifyTotpCode(DEFAULT_LOGIN, INVALID_TOTP_CODE)).isFalse();

        User lockedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(lockedUser.getTotpLockoutUntil()).isAfter(Instant.now());

        String validTotpCode = generateValidTotpCode();

        assertThatThrownBy(() -> userService.verifyTotpCode(DEFAULT_LOGIN, validTotpCode))
            .isInstanceOf(TotpLockedException.class);
    }

    @Test
    void testSavingAUserReadBeforeATotpAttemptIsRefused() {
        long userId = saveTotpUser(2, null);

        User outdatedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(userService.verifyTotpCode(DEFAULT_LOGIN, INVALID_TOTP_CODE)).isFalse();

        assertThatThrownBy(() -> userRepository.save(outdatedUser))
            .isInstanceOf(OptimisticLockingFailureException.class);

        assertThatThrownBy(() -> userService.verifyTotpCode(DEFAULT_LOGIN, INVALID_TOTP_CODE))
            .isInstanceOf(TotpLockedException.class);
    }

    @Test
    void testVerifyTotpCodeNeverLocksWhenTheLockoutIsDisabled() throws CodeGenerationException {
        long userId = saveTotpUser(0, null);

        ApplicationProperties applicationProperties = new ApplicationProperties();
        ApplicationProperties.Security security = new ApplicationProperties.Security();

        applicationProperties.setSecurity(security);

        ApplicationProperties.Security.TwoFactorAuthentication twoFactorAuthentication =
            security.getTwoFactorAuthentication();

        twoFactorAuthentication.setLockoutDuration(Duration.ofMinutes(15));
        twoFactorAuthentication.setMaxFailedAttempts(0);

        UserService unlimitedUserService = new UserServiceImpl(
            applicationEventPublisher, applicationProperties, authorityRepository, cacheManager, passwordEncoder,
            persistentTokenRepository, transactionManager, tenantService, userRepository);

        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(unlimitedUserService.verifyTotpCode(DEFAULT_LOGIN, INVALID_TOTP_CODE)).isFalse();
        }

        User unlockedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(unlockedUser.getTotpLockoutUntil()).isNull();
        assertThat(unlimitedUserService.verifyTotpCode(DEFAULT_LOGIN, generateValidTotpCode())).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "PT0S", "-PT1M"
    })
    void testLockoutWithoutAPositiveDurationIsRefused(Duration lockoutDuration) {
        ApplicationProperties applicationProperties = new ApplicationProperties();
        ApplicationProperties.Security security = new ApplicationProperties.Security();

        applicationProperties.setSecurity(security);

        ApplicationProperties.Security.TwoFactorAuthentication twoFactorAuthentication =
            security.getTwoFactorAuthentication();

        twoFactorAuthentication.setLockoutDuration(lockoutDuration);
        twoFactorAuthentication.setMaxFailedAttempts(5);

        assertThatThrownBy(() -> new UserServiceImpl(
            applicationEventPublisher, applicationProperties, authorityRepository, cacheManager, passwordEncoder,
            persistentTokenRepository, transactionManager, tenantService, userRepository))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("lockout-duration");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void testVerifyTotpCodeCountsParallelInvalidCodes() throws Exception {
        long userId = saveTotpUser(0, null);

        try (ExecutorService executorService = Executors.newFixedThreadPool(8)) {
            List<Callable<Boolean>> attempts = Collections.nCopies(20, () -> {
                try {
                    userService.verifyTotpCode(DEFAULT_LOGIN, INVALID_TOTP_CODE);

                    return true;
                } catch (TotpLockedException totpLockedException) {
                    return false;
                }
            });

            int checkedCodeCount = 0;

            for (Future<Boolean> attempt : executorService.invokeAll(attempts)) {
                if (attempt.get()) {
                    checkedCodeCount++;
                }
            }

            assertThat(checkedCodeCount).isEqualTo(3);

            User lockedUser = userRepository.findById(userId)
                .orElseThrow();

            assertThat(lockedUser.getFailedTotpAttempts()).isEqualTo(3);
            assertThat(lockedUser.getTotpLockoutUntil()).isAfter(Instant.now());
        } finally {
            userRepository.deleteById(userId);
        }
    }

    @Test
    void testVerifyTotpCodeUsesTheStoredSecretInsteadOfTheCachedOne() throws CodeGenerationException {
        long userId = saveTotpUser(0, null);

        jdbcTemplate.update("UPDATE \"user\" SET totp_secret = ? WHERE id = ?", "PONMLKJIHGFEDCBA", userId);

        assertThat(userService.fetchUserByLogin(DEFAULT_LOGIN)).isPresent();

        jdbcTemplate.update("UPDATE \"user\" SET totp_secret = ? WHERE id = ?", TOTP_SECRET, userId);

        assertThat(userService.verifyTotpCode(DEFAULT_LOGIN, generateValidTotpCode())).isTrue();
    }

    @Test
    void testEnableTotpRevokesTheVerificationOfPersistentLogins() {
        User savedUser = userRepository.save(user);

        generateUserToken(savedUser, "1111-1111", LocalDate.now());

        PersistentToken persistentToken = persistentTokenRepository.findById("1111-1111")
            .orElseThrow();

        persistentToken.setTwoFactorVerified(true);

        persistentTokenRepository.save(persistentToken);

        userService.enableTotp(DEFAULT_LOGIN);

        PersistentToken revokedPersistentToken = persistentTokenRepository.findById("1111-1111")
            .orElseThrow();

        assertThat(revokedPersistentToken.isTwoFactorVerified()).isFalse();
    }

    @Test
    void testRefreshOfAStaleTokenKeepsItsVerificationRevoked() {
        User savedUser = userRepository.save(user);

        generateUserToken(savedUser, "1111-1111", LocalDate.now());

        PersistentToken staleToken = persistentTokenRepository.findById("1111-1111")
            .orElseThrow();

        staleToken.setTwoFactorVerified(true);

        persistentTokenRepository.save(staleToken);

        userService.enableTotp(DEFAULT_LOGIN);

        LocalDate refreshedTokenDate = LocalDate.now()
            .plusDays(1);

        staleToken.setIpAddress("localhost");
        staleToken.setTokenDate(refreshedTokenDate);
        staleToken.setTokenValue("refreshed-value");
        staleToken.setUserAgent(null);

        assertThat(persistentTokenService.refresh(staleToken)).isTrue();

        PersistentToken refreshedToken = persistentTokenRepository.findById("1111-1111")
            .orElseThrow();

        assertThat(refreshedToken.isTwoFactorVerified()).isFalse();
        assertThat(refreshedToken.getIpAddress()).isEqualTo("localhost");
        assertThat(refreshedToken.getTokenDate()).isEqualTo(refreshedTokenDate);
        assertThat(refreshedToken.getTokenValue()).isEqualTo("refreshed-value");
        assertThat(refreshedToken.getUserAgent()).isNull();
    }

    @Test
    void testRefreshOfARemovedTokenReportsThatNothingWasUpdated() {
        User savedUser = userRepository.save(user);

        generateUserToken(savedUser, "1111-1111", LocalDate.now());

        PersistentToken persistentToken = persistentTokenRepository.findById("1111-1111")
            .orElseThrow();

        persistentTokenService.delete("1111-1111");

        assertThat(persistentTokenService.refresh(persistentToken)).isFalse();
        assertThat(persistentTokenRepository.findById("1111-1111")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        DEFAULT_EMAIL, "JohnDoe@LocalHost"
    })
    void testSocialSignInOfADeactivatedUserFoundByEmailIsRefused(String email) {
        user.setActivated(false);

        User savedUser = userRepository.save(user);

        assertSocialSignInIsRefused(savedUser, email);
    }

    @Test
    void testSocialSignInOfADeactivatedUserFoundByProviderIdIsRefused() {
        user.setActivated(false);
        user.setAuthProvider(AUTH_PROVIDER);
        user.setProviderId(PROVIDER_ID);

        User savedUser = userRepository.save(user);

        assertSocialSignInIsRefused(savedUser, DEFAULT_EMAIL);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testSocialSignInIgnoresACachedUserThatWasDeactivatedInTheDatabase(boolean linked) {
        if (linked) {
            user.setAuthProvider(AUTH_PROVIDER);
            user.setProviderId(PROVIDER_ID);
        }

        User savedUser = userRepository.save(user);

        assertThat(userService.fetchUserByEmail(DEFAULT_EMAIL)).isPresent();
        assertThat(userService.fetchUserByLogin(DEFAULT_LOGIN)).isPresent();

        jdbcTemplate.update("UPDATE \"user\" SET activated = false WHERE id = ?", savedUser.getId());

        assertSocialSignInIsRefused(savedUser, DEFAULT_EMAIL);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void testSocialSignInWaitsForAConcurrentDeactivation(boolean linked) throws Exception {
        if (linked) {
            user.setAuthProvider(AUTH_PROVIDER);
            user.setProviderId(PROVIDER_ID);
        }

        long userId = Objects.requireNonNull(
            userRepository.save(user)
                .getId());

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<User> signIn = transactionTemplate.execute(transactionStatus -> {
                jdbcTemplate.update("UPDATE \"user\" SET activated = false WHERE id = ?", userId);

                Future<User> future = executorService.submit(() -> signInWithSocialUser(DEFAULT_EMAIL));

                Awaitility.await()
                    .until(this::isAnotherConnectionWaitingForALock);

                return future;
            });

            assertThatThrownBy(signIn::get)
                .hasCauseInstanceOf(UserDeactivatedException.class);

            User storedUser = userRepository.findById(userId)
                .orElseThrow();

            assertThat(storedUser.isActivated()).isFalse();
        } finally {
            userRepository.deleteById(userId);
        }
    }

    @ParameterizedTest
    @CsvSource({
        "false,false", "false,true", "true,false", "true,true"
    })
    void testSocialSignInActivatesAnAccountThatStillHasAnActivationKey(boolean invited, boolean linked) {
        if (linked) {
            user.setAuthProvider(AUTH_PROVIDER);
            user.setProviderId(PROVIDER_ID);
        }

        long userId = saveInvitee(Instant.now(), invited);

        User signedInUser = signInWithSocialUser(DEFAULT_EMAIL);

        assertThat(signedInUser.getId()).isEqualTo(userId);

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.isActivated()).isTrue();
        assertThat(storedUser.getActivationKey()).isNull();
        assertThat(storedUser.getAuthProvider()).isEqualTo(AUTH_PROVIDER);
        assertThat(storedUser.getProviderId()).isEqualTo(PROVIDER_ID);
    }

    @Test
    void testSocialSignInOfAnInvitedUserDeactivatedAfterActivationIsRefused() {
        user.setActivated(false);
        user.setInvited(true);

        User savedUser = userRepository.save(user);

        assertSocialSignInIsRefused(savedUser, DEFAULT_EMAIL);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testDeactivationClearsTheActivationKeyAndThePersistentTokens(boolean savedAsUser) {
        user.setActivationKey(ACTIVATION_KEY);

        long userId = Objects.requireNonNull(
            userRepository.save(user)
                .getId());

        User activeUser = userRepository.findById(userId)
            .orElseThrow();

        generateUserToken(activeUser, "1111-1111", LocalDate.now());

        activeUser.setActivated(false);

        if (savedAsUser) {
            userService.save(activeUser);
        } else {
            userService.update(new AdminUserDTO(activeUser, List.of()));
        }

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.isActivated()).isFalse();
        assertThat(storedUser.getActivationKey()).isNull();
        assertThat(persistentTokenRepository.findAllByUserId(userId)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
        "null, new@example.com", "5, johndoe"
    })
    void testUpdateOfTheAccountKeepsTheLoginOfABoundUser(Long identityProviderId, String expectedLogin) {
        user.setEmail("john@example.com");
        user.setIdentityProviderId(identityProviderId);
        user.setLogin("johndoe");

        long userId = Objects.requireNonNull(userRepository.save(user)
            .getId());

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(user.getLogin(), null, List.of()));

        SecurityContextHolder.setContext(securityContext);

        String email = identityProviderId == null ? "new@example.com" : "John@Example.com";

        try {
            userService.update("Jane", "Smith", email, "en", null);
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertThat(userRepository.findById(userId)).hasValueSatisfying(storedUser -> {
            assertThat(storedUser.getFirstName()).isEqualTo("Jane");
            assertThat(storedUser.getLogin()).isEqualTo(expectedLogin);
        });
    }

    @Test
    void testConfirmEmailChangeSwitchesTheEmailAndTheLogin() {
        user.setResetDate(Instant.now());
        user.setResetKey("reset-key");

        long userId = Objects.requireNonNull(userRepository.save(user)
            .getId());

        User pendingUser = requestEmailChange(userId, "New@Example.com");

        assertThat(pendingUser.getEmail()).isEqualTo(DEFAULT_EMAIL);
        assertThat(pendingUser.getFirstName()).isEqualTo("Jane");
        assertThat(pendingUser.getLogin()).isEqualTo(DEFAULT_LOGIN);
        assertThat(pendingUser.getPendingEmail()).isEqualTo("new@example.com");

        User confirmedUser = userService.confirmEmailChange(userId, pendingUser.getPendingEmailKey());

        assertThat(confirmedUser.getEmail()).isEqualTo("new@example.com");
        assertThat(confirmedUser.getLogin()).isEqualTo("new@example.com");
        assertThat(confirmedUser.getPendingEmail()).isNull();
        assertThat(confirmedUser.getPendingEmailKey()).isNull();
        assertThat(confirmedUser.getResetKey()).isNull();
        assertThat(userService.fetchUserByEmail(DEFAULT_EMAIL)).isEmpty();
        assertThat(userService.fetchUserByLogin("new@example.com")).isPresent();
    }

    @Test
    void testConfirmEmailChangeAcceptsAKeyForOneDay() {
        long userId = savePendingEmail(Duration.ofHours(25));

        assertEmailChangeNotFound(userId, "pending-key");

        jdbcTemplate.update(
            "UPDATE \"user\" SET pending_email_date = pending_email_date + INTERVAL '2 hours' WHERE id = ?", userId);

        assertThat(userService.confirmEmailChange(userId, "pending-key")
            .getEmail()).isEqualTo("pending@example.com");
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testAnotherEmailChangeCancelsThePendingEmail(boolean administrator) {
        long userId = savePendingEmail(Duration.ZERO);

        if (administrator) {
            User storedUser = userRepository.findById(userId)
                .orElseThrow();

            AdminUserDTO userDTO = new AdminUserDTO(storedUser, List.of());

            userDTO.setEmail("new@example.com");

            userService.update(userDTO);
        } else {
            updateOwnAccount("new@example.com");
        }

        assertThat(userRepository.findById(userId)).hasValueSatisfying(storedUser -> {
            assertThat(storedUser.getEmail()).isEqualTo("new@example.com");
            assertThat(storedUser.getPendingEmail()).isNull();
        });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = DEFAULT_EMAIL)
    void testUpdateOfTheAccountAcceptsAnUnchangedEmail(String email) {
        user.setEmail(email);

        long userId = savePendingEmail(Duration.ZERO);

        updateOwnAccount(email);

        assertThat(userRepository.findById(userId)).hasValueSatisfying(storedUser -> {
            assertThat(storedUser.getFirstName()).isEqualTo("Jane");
            assertThat(storedUser.getEmail()).isEqualTo(email);
            assertThat(storedUser.getLogin()).isEqualTo(email == null ? DEFAULT_LOGIN : email);
            assertThat(storedUser.getPendingEmail()).isEqualTo("pending@example.com");
        });
    }

    @Test
    void testConfirmEmailChangeRefusesAMissingKeyWithoutAPendingEmail() {
        long userId = Objects.requireNonNull(userRepository.save(user)
            .getId());

        assertEmailChangeNotFound(userId, null);
    }

    @Test
    void testConfirmEmailChangeRefusesAnEmailOrLoginTakenInTheMeantime() {
        long userId = Objects.requireNonNull(userRepository.save(user)
            .getId());

        User pendingUser = requestEmailChange(userId, SISTER_EMAIL);

        User otherUser = new User();

        otherUser.setActivated(true);
        otherUser.setEmail("another@example.com");
        otherUser.setLogin(SISTER_EMAIL);
        otherUser.setPassword(RandomStringUtils.randomAlphanumeric(60));

        otherUser = userRepository.save(otherUser);

        assertThatThrownBy(() -> userService.confirmEmailChange(userId, pendingUser.getPendingEmailKey()))
            .isInstanceOf(EmailAlreadyUsedException.class);

        otherUser.setEmail(SISTER_EMAIL);
        otherUser.setLogin("another");

        userRepository.save(otherUser);

        assertThatThrownBy(() -> userService.confirmEmailChange(userId, pendingUser.getPendingEmailKey()))
            .isInstanceOf(EmailAlreadyUsedException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not-an-email", "a-very-long-email-address-that-is-not-a-login@example.com"
    })
    void testRequestEmailChangeRefusesAnEmailThatCannotBeUsed(String email) {
        long userId = Objects.requireNonNull(userRepository.save(user)
            .getId());

        assertThatThrownBy(() -> requestEmailChange(userId, email))
            .isInstanceOf(InvalidEmailException.class);
    }

    @Test
    void testPasswordResetAndIdentityProviderCancelThePendingEmail() {
        long userId = Objects.requireNonNull(userRepository.save(user)
            .getId());

        User pendingUser = requestEmailChange(userId, "new@example.com");

        pendingUser.setResetDate(Instant.now());
        pendingUser.setResetKey("reset-key");

        userRepository.save(pendingUser);

        assertThat(userService.completePasswordReset(NEW_PASSWORD, "reset-key")).hasValueSatisfying(
            resetUser -> assertThat(resetUser.getPendingEmail()).isNull());

        requestEmailChange(userId, "new@example.com");

        assertThat(userService.bindIdentityProvider(userId, 5L, DEFAULT_LOGIN, true)
            .getPendingEmail()).isNull();
    }

    @Test
    void testCancelEmailChangeOfAReplacedKeyKeepsTheNewerOne() {
        long userId = savePendingEmail(Duration.ZERO);

        userService.cancelEmailChange(userId, "replaced-key");

        assertThat(userService.getUser(userId)
            .getPendingEmailKey()).isEqualTo("pending-key");

        userService.cancelEmailChange(userId, "pending-key");

        assertThat(userService.getUser(userId)
            .getPendingEmail()).isNull();
    }

    @Test
    void testRenewEmailChangeOfAReplacedKeyIsRefused() {
        long userId = savePendingEmail(Duration.ofHours(25));

        assertThatThrownBy(() -> userService.renewEmailChange(userId, "replaced-key"))
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AccountErrorType.EMAIL_CHANGE_NOT_FOUND.getErrorKey()));

        assertEmailChangeNotFound(userId, "pending-key");

        userService.renewEmailChange(userId, "pending-key");

        assertThat(userService.confirmEmailChange(userId, "pending-key")
            .getEmail()).isEqualTo("pending@example.com");
    }

    @Test
    void testEmailChangeIsNotHiddenByTheCaches() {
        long userId = Objects.requireNonNull(userRepository.save(user)
            .getId());

        assertThat(getCachedPendingEmail()).isNull();

        requestEmailChange(userId, "new@example.com");

        assertThat(getCachedPendingEmail()).isEqualTo("new@example.com");

        userService.cancelEmailChange(userId);

        assertThat(getCachedPendingEmail()).isNull();

        User pendingUser = requestEmailChange(userId, "new@example.com");

        assertThat(getCachedPendingEmail()).isEqualTo("new@example.com");
        assertThat(userRepository.findAllByEmailIgnoreCase(DEFAULT_EMAIL)).hasSize(1);

        userService.confirmEmailChange(userId, pendingUser.getPendingEmailKey());

        assertThat(userRepository.findByLogin(DEFAULT_LOGIN)).isEmpty();
        assertThat(userRepository.findAllByEmailIgnoreCase(DEFAULT_EMAIL)).isEmpty();
    }

    private String getCachedPendingEmail() {
        return userRepository.findByLogin(DEFAULT_LOGIN)
            .orElseThrow()
            .getPendingEmail();
    }

    private User requestEmailChange(long userId, String email) {
        return userService.requestEmailChange(userId, "Jane", "Smith", email, "en", null);
    }

    private long savePendingEmail(Duration age) {
        user.setPendingEmail("pending@example.com");
        user.setPendingEmailDate(
            Instant.now()
                .minus(age));
        user.setPendingEmailKey("pending-key");

        return Objects.requireNonNull(userRepository.save(user)
            .getId());
    }

    private void updateOwnAccount(String email) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(user.getLogin(), null, List.of()));

        SecurityContextHolder.setContext(securityContext);

        try {
            userService.update("Jane", "Smith", email, "en", null);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void assertEmailChangeNotFound(long userId, String key) {
        assertThatThrownBy(() -> userService.confirmEmailChange(userId, key))
            .isInstanceOfSatisfying(
                AccountResourceException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AccountErrorType.EMAIL_CHANGE_NOT_FOUND.getErrorKey()));
    }

    @Test
    void testUpdateOfTheAccountRefusesAnotherEmailOfABoundUser() {
        user.setIdentityProviderId(5L);

        long userId = Objects.requireNonNull(userRepository.save(user)
            .getId());

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(user.getLogin(), null, List.of()));

        SecurityContextHolder.setContext(securityContext);

        try {
            assertThatThrownBy(() -> userService.update("Jane", "Smith", "new@example.com", "en", null))
                .isInstanceOf(AccountResourceException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertThat(userRepository.findById(userId)).hasValueSatisfying(
            storedUser -> assertThat(storedUser.getEmail()).isEqualTo(DEFAULT_EMAIL));
    }

    @Test
    void testUpdateOfAPendingInvitationKeepsItsActivationKey() {
        long userId = saveInvitee(Instant.now(), true);

        User invitedUser = userRepository.findById(userId)
            .orElseThrow();

        userService.update(new AdminUserDTO(invitedUser, List.of()));
        userService.save(
            userRepository.findById(userId)
                .orElseThrow());

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.getActivationKey()).isEqualTo(ACTIVATION_KEY);
    }

    @Test
    void testSaveUpdatesAnExistingUser() {
        User savedUser = userRepository.save(user);

        long userId = Objects.requireNonNull(savedUser.getId());

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.getVersion()).isZero();

        storedUser.setFirstName("Janet");

        userService.save(storedUser);

        storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.getFirstName()).isEqualTo("Janet");
        assertThat(storedUser.getVersion()).isEqualTo(1);
    }

    @Test
    void testSecondSaveOfTheSameVersionIsRefused() {
        long userId = Objects.requireNonNull(
            userRepository.save(user)
                .getId());

        User firstUser = userRepository.findById(userId)
            .orElseThrow();
        User secondUser = userRepository.findById(userId)
            .orElseThrow();

        firstUser.setFirstName("First");
        secondUser.setFirstName("Second");

        userService.save(firstUser);

        assertThatThrownBy(() -> userService.save(secondUser))
            .isInstanceOf(OptimisticLockingFailureException.class);

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.getFirstName()).isEqualTo("First");
    }

    @ParameterizedTest
    @EnumSource(UserChange.class)
    void testChangeWithAStaleCacheKeepsAUserDeactivatedOnAnotherNodeDeactivated(UserChange userChange) {
        User savedUser = saveCachedUser();

        jdbcTemplate.update(
            "UPDATE \"user\" SET activated = false, version = version + 1 WHERE id = ?", savedUser.getId());

        changeUser(userChange);

        User storedUser = userRepository.findById(Objects.requireNonNull(savedUser.getId()))
            .orElseThrow();

        assertThat(storedUser.isActivated()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(UserChange.class)
    void testChangeWithAStaleCacheIsSavedAfterASignInOnAnotherNode(UserChange userChange) {
        User savedUser = saveCachedUser();

        jdbcTemplate.update(
            "UPDATE \"user\" SET external_id = 'changed', version = version + 1 WHERE id = ?", savedUser.getId());

        changeUser(userChange);

        User storedUser = userRepository.findById(Objects.requireNonNull(savedUser.getId()))
            .orElseThrow();

        assertThat(storedUser.getExternalId()).isEqualTo("changed");
        assertThat(storedUser.getVersion()).isEqualTo(2);
    }

    @Test
    void testProfileUpdateEvictsTheCachedUserOfTheOldLogin() {
        saveCachedUser();

        changeUser(UserChange.UPDATE_PROFILE);

        assertThat(userService.fetchUserByLogin(DEFAULT_LOGIN)).isEmpty();
        assertThat(userService.fetchUserByEmail(DEFAULT_EMAIL)).isEmpty();
        assertThat(userService.fetchUserByLogin(REGISTRATION_EMAIL)).isPresent();
    }

    @ParameterizedTest
    @CsvSource({
        "false,false", "true,false", "false,true", "true,true"
    })
    void testBindIdentityProvider(boolean activated, boolean active) {
        user.setActivated(activated);
        user.setInvited(!activated);

        if (!activated) {
            user.setActivationKey(ACTIVATION_KEY);
        }

        User savedUser = saveCachedUser();

        long userId = Objects.requireNonNull(savedUser.getId());

        generateUserToken(savedUser, "1111-1111", LocalDate.now());

        User boundUser = userService.bindIdentityProvider(userId, 5L, "John.Doe@Example.com", active);

        assertThat(boundUser.isActivated()).isEqualTo(active);

        User storedUser = userService.fetchUserByLogin(DEFAULT_LOGIN)
            .orElseThrow();

        assertThat(storedUser.getActivationKey()).isNull();
        assertThat(storedUser.getAuthorityIds()).isEqualTo(savedUser.getAuthorityIds());
        assertThat(storedUser.getEmail()).isEqualTo(DEFAULT_EMAIL);
        assertThat(storedUser.getIdentityProviderId()).isEqualTo(5L);
        assertThat(storedUser.getPassword()).isEqualTo(savedUser.getPassword());
        assertThat(storedUser.getScimUserName()).isEqualTo("John.Doe@Example.com");
        assertThat(storedUser.getScimUserNameKey()).isEqualTo("john.doe@example.com");
        assertThat(storedUser.isActivated()).isEqualTo(active);
        assertThat(persistentTokenRepository.findAllByUserId(userId)).hasSize(active ? 1 : 0);
    }

    @ParameterizedTest
    @ValueSource(longs = {
        5L, 6L
    })
    void testBindIdentityProviderOfABoundUserIsRefused(long identityProviderId) {
        user.setIdentityProviderId(5L);
        user.setScimUserName("first");

        User savedUser = userRepository.save(user);

        long userId = Objects.requireNonNull(savedUser.getId());

        assertThatThrownBy(() -> userService.bindIdentityProvider(userId, identityProviderId, "second", false))
            .isInstanceOf(IdentityProviderConflictException.class);

        assertThat(userRepository.findById(userId)).hasValueSatisfying(storedUser -> {
            assertThat(storedUser.getIdentityProviderId()).isEqualTo(5L);
            assertThat(storedUser.getScimUserName()).isEqualTo("first");
            assertThat(storedUser.isActivated()).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testBindIdentityProviderOfAnUnconfirmedRegistrationIsRefused(boolean active) {
        user.setActivated(false);
        user.setActivationKey(ACTIVATION_KEY);

        User savedUser = userRepository.save(user);

        long userId = Objects.requireNonNull(savedUser.getId());

        assertThatThrownBy(() -> userService.bindIdentityProvider(userId, 5L, "john", active))
            .isInstanceOf(IdentityProviderConflictException.class);

        assertThat(userRepository.findById(userId)).hasValueSatisfying(storedUser -> {
            assertThat(storedUser.getActivationKey()).isEqualTo(ACTIVATION_KEY);
            assertThat(storedUser.getIdentityProviderId()).isNull();
            assertThat(storedUser.isActivated()).isFalse();
        });
    }

    @Test
    void testUnbindIdentityProviderEvictsItsCachedUsers() {
        user.setIdentityProviderId(5L);
        user.setScimUserName("john");

        saveCachedUser();

        User otherUser = new User();

        otherUser.setActivated(true);
        otherUser.setEmail("other@localhost");
        otherUser.setIdentityProviderId(6L);
        otherUser.setLogin("other");
        otherUser.setPassword(user.getPassword());

        userRepository.save(otherUser);

        userService.unbindIdentityProvider(5L);

        assertThat(userService.fetchUserByLogin(DEFAULT_LOGIN)).hasValueSatisfying(unboundUser -> {
            assertThat(unboundUser.getIdentityProviderId()).isNull();
            assertThat(unboundUser.getScimUserName()).isNull();
            assertThat(unboundUser.getScimUserNameKey()).isNull();
        });
        assertThat(userService.fetchUserByLogin("other"))
            .map(User::getIdentityProviderId)
            .contains(6L);

        changeUser(UserChange.UPDATE_PROFILE);

        assertThat(userService.fetchUserByLogin(REGISTRATION_EMAIL)).hasValueSatisfying(
            updatedUser -> assertThat(updatedUser.getIdentityProviderId()).isNull());
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testSocialSignInOfAUserBoundToAnotherIdentityProviderIsRefused(boolean linked) {
        if (linked) {
            user.setAuthProvider(AUTH_PROVIDER);
            user.setProviderId(PROVIDER_ID);
        }

        user.setIdentityProviderId(5L);

        User savedUser = userRepository.save(user);

        assertThatThrownBy(() -> signInWithSocialUser(DEFAULT_EMAIL, 6L))
            .isInstanceOf(IdentityProviderConflictException.class);

        assertThat(userRepository.findById(Objects.requireNonNull(savedUser.getId()))).hasValueSatisfying(
            storedUser -> {
                assertThat(storedUser.getAuthProvider()).isEqualTo(savedUser.getAuthProvider());
                assertThat(storedUser.getFirstName()).isEqualTo(DEFAULT_FIRSTNAME);
                assertThat(storedUser.getIdentityProviderId()).isEqualTo(5L);
                assertThat(storedUser.getProviderId()).isEqualTo(savedUser.getProviderId());
            });
    }

    @ParameterizedTest
    @CsvSource({
        "5,5", "5,", ",5"
    })
    void testSocialSignInKeepsTheIdentityProviderOfTheUser(
        Long userIdentityProviderId, Long signInIdentityProviderId) {

        user.setIdentityProviderId(userIdentityProviderId);

        userRepository.save(user);

        User signedInUser = signInWithSocialUser(DEFAULT_EMAIL, signInIdentityProviderId);

        assertThat(signedInUser.getProviderId()).isEqualTo(PROVIDER_ID);
        assertThat(signedInUser.getIdentityProviderId()).isEqualTo(userIdentityProviderId);
    }

    @Test
    void testDeactivate() {
        user.setActivationKey(ACTIVATION_KEY);

        User savedUser = saveCachedUser();

        long userId = Objects.requireNonNull(savedUser.getId());

        generateUserToken(savedUser, "1111-1111", LocalDate.now());

        assertThat(userService.isUserActivated(DEFAULT_LOGIN)).isTrue();

        assertThat(userService.deactivate(userId)).hasValueSatisfying(
            deactivatedUser -> assertThat(deactivatedUser.isActivated()).isFalse());

        User storedUser = userRepository.findById(userId)
            .orElseThrow();

        assertThat(storedUser.isActivated()).isFalse();
        assertThat(storedUser.getActivationKey()).isNull();
        assertThat(persistentTokenRepository.findAllByUserId(userId)).isEmpty();
        assertThat(userService.fetchUserByLogin(DEFAULT_LOGIN)).hasValueSatisfying(
            cachedUser -> assertThat(cachedUser.isActivated()).isFalse());
        assertThat(userService.isUserActivated(DEFAULT_LOGIN)).isFalse();
    }

    @Test
    void testDeactivateOfAMissingUserReturnsNothing() {
        assertThat(userService.deactivate(-1)).isEmpty();
    }

    @Test
    void testDeactivateKeepsThePersistentTokensOfOtherUsers() {
        User savedUser = userRepository.save(user);
        User otherUser = new User();

        otherUser.setActivated(true);
        otherUser.setEmail("other@localhost");
        otherUser.setLogin("other");
        otherUser.setPassword(user.getPassword());

        otherUser = userRepository.save(otherUser);

        generateUserToken(otherUser, "2222-2222", LocalDate.now());

        userService.deactivate(Objects.requireNonNull(savedUser.getId()));

        assertThat(persistentTokenRepository.findById("2222-2222")).isPresent();
    }

    @Test
    void testDeleteRemovesThePersistentTokens() {
        User savedUser = userRepository.save(user);

        generateUserToken(savedUser, "1111-1111", LocalDate.now());

        userService.delete(DEFAULT_LOGIN);

        assertThat(persistentTokenRepository.findById("1111-1111")).isEmpty();
        assertThat(userRepository.findById(Objects.requireNonNull(savedUser.getId()))).isEmpty();
    }

    @Test
    void testIsUserActivatedIgnoresTheCache() {
        User savedUser = saveCachedUser();

        jdbcTemplate.update("UPDATE \"user\" SET activated = false WHERE id = ?", savedUser.getId());

        assertThat(userService.isUserActivated(DEFAULT_LOGIN)).isFalse();
        assertThat(userService.isUserActivated("missing")).isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void testDeactivateEvictsAUserCachedBeforeTheCommit() throws Exception {
        long userId = Objects.requireNonNull(
            userRepository.save(user)
                .getId());

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<Optional<User>> userRead = transactionTemplate.execute(transactionStatus -> {
                userService.deactivate(userId);

                Future<Optional<User>> future = executorService.submit(
                    () -> userService.fetchUserByLogin(DEFAULT_LOGIN));

                Awaitility.await()
                    .until(future::isDone);

                return future;
            });

            assertThat(userRead.get()).hasValueSatisfying(
                staleUser -> assertThat(staleUser.isActivated()).isTrue());
            assertThat(userService.fetchUserByLogin(DEFAULT_LOGIN)).hasValueSatisfying(
                currentUser -> assertThat(currentUser.isActivated()).isFalse());
        } finally {
            userRepository.deleteById(userId);
        }
    }

    private void changeUser(UserChange userChange) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(DEFAULT_LOGIN, null, List.of()));

        SecurityContextHolder.setContext(securityContext);

        try {
            switch (userChange) {
                case CHANGE_PASSWORD -> userService.changePassword(CURRENT_PASSWORD, NEW_PASSWORD);
                case DISABLE_TOTP -> userService.disableTotp(DEFAULT_LOGIN);
                case ENABLE_TOTP -> userService.enableTotp(DEFAULT_LOGIN);
                case GENERATE_TOTP_SECRET -> userService.generateTotpSecret(DEFAULT_LOGIN);
                case REQUEST_PASSWORD_RESET -> userService.requestPasswordReset(DEFAULT_EMAIL);
                case UNLINK_PROVIDER -> userService.unlinkProvider(DEFAULT_LOGIN);
                case UPDATE_PROFILE -> userService.update("Janet", "Doe", REGISTRATION_EMAIL, "en", null);
                default -> throw new IllegalStateException("Unexpected change: " + userChange);
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private User saveCachedUser() {
        user.setPassword(passwordEncoder.encode(CURRENT_PASSWORD));

        User savedUser = userRepository.save(user);

        assertThat(userService.fetchUserByEmail(DEFAULT_EMAIL)).isPresent();
        assertThat(userService.fetchUserByLogin(DEFAULT_LOGIN)).isPresent();

        return savedUser;
    }

    private void assertSocialSignInIsRefused(User savedUser, String email) {
        assertThatThrownBy(() -> signInWithSocialUser(email))
            .isInstanceOf(UserDeactivatedException.class);

        User storedUser = userRepository.findById(Objects.requireNonNull(savedUser.getId()))
            .orElseThrow();

        assertThat(storedUser.isActivated()).isFalse();
        assertThat(storedUser.getAuthProvider()).isEqualTo(savedUser.getAuthProvider());
        assertThat(storedUser.getFirstName()).isEqualTo(DEFAULT_FIRSTNAME);
        assertThat(storedUser.getImageUrl()).isEqualTo(DEFAULT_IMAGEURL);
        assertThat(storedUser.getLastName()).isEqualTo(DEFAULT_LASTNAME);
        assertThat(storedUser.getProviderId()).isEqualTo(savedUser.getProviderId());
    }

    private boolean isAnotherConnectionWaitingForALock() {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'",
            Integer.class);

        return count != null && count > 0;
    }

    private User signInWithSocialUser(String email) {
        return signInWithSocialUser(email, null);
    }

    private User signInWithSocialUser(String email, Long identityProviderId) {
        return userService.findOrCreateSocialUser(
            email, "Changed", "Name", "https://example.com/changed.png", AUTH_PROVIDER, PROVIDER_ID, true,
            AuthorityConstants.USER, identityProviderId);
    }

    private static String generateValidTotpCode() throws CodeGenerationException {
        SystemTimeProvider systemTimeProvider = new SystemTimeProvider();
        DefaultCodeGenerator defaultCodeGenerator = new DefaultCodeGenerator();

        return defaultCodeGenerator.generate(TOTP_SECRET, systemTimeProvider.getTime() / 30);
    }

    private long saveTotpUser(int failedTotpAttempts, Instant totpLockoutUntil) {
        user.setTotpEnabled(true);
        user.setTotpSecret(TOTP_SECRET);

        User savedUser = userRepository.save(user);

        long userId = Objects.requireNonNull(savedUser.getId());

        jdbcTemplate.update(
            "UPDATE \"user\" SET failed_totp_attempts = ?, totp_lockout_until = ? WHERE id = ?", failedTotpAttempts,
            totpLockoutUntil == null ? null : Timestamp.from(totpLockoutUntil), userId);

        return userId;
    }

    private long saveInvitee(Instant createdDate, boolean invited) {
        when(dateTimeProvider.getNow()).thenReturn(
            Optional.of(LocalDateTime.ofInstant(createdDate, ZoneId.systemDefault())));

        user.setActivated(false);
        user.setActivationKey(ACTIVATION_KEY);
        user.setInvited(invited);

        User savedUser = userRepository.save(user);

        return Objects.requireNonNull(savedUser.getId());
    }

    @Test
    void testDeleteRemovesTheUserWithItsPersistentTokensAndPublishesTheEvent() {
        User dbUser = userRepository.save(user);

        generateUserToken(dbUser, "1111-1111", LocalDate.now());

        userService.delete(DEFAULT_LOGIN);

        assertThat(userRepository.findById(dbUser.getId())).isEmpty();
        assertThat(persistentTokenRepository.findAllByUserId(dbUser.getId())).isEmpty();
        assertThat(applicationEvents.stream(UserDeletingEvent.class))
            .containsExactly(new UserDeletingEvent(dbUser.getId()));
    }

    @Test
    void testDeleteOfAnUnknownLoginPublishesNoEvent() {
        userService.delete("unknown-login");

        assertThat(applicationEvents.stream(UserDeletingEvent.class)).isEmpty();
    }

    @Test
    void testRemoveNotActivatedUsersPublishesTheEvent() {
        Instant now = Instant.now();

        when(dateTimeProvider.getNow()).thenReturn(Optional.of(now.minus(4, ChronoUnit.DAYS)));

        user.setActivated(false);
        user.setActivationKey(ACTIVATION_KEY);

        User dbUser = userRepository.save(user);

        userService.removeNotActivatedUsers();

        assertThat(userRepository.findById(dbUser.getId())).isEmpty();
        assertThat(applicationEvents.stream(UserDeletingEvent.class))
            .containsExactly(new UserDeletingEvent(dbUser.getId()));
    }

    @SuppressWarnings("PMD.AvoidUsingHardCodedIP")
    private void generateUserToken(User user, String tokenSeries, LocalDate localDate) {
        PersistentToken token = new PersistentToken();

        token.setNew(true);
        token.setSeries(tokenSeries);
        token.setUser(user);
        token.setTokenValue(tokenSeries + "-data");
        token.setTokenDate(localDate);
        token.setIpAddress("127.0.0.1");
        token.setUserAgent("Test agent");

        persistentTokenRepository.save(token);
    }

    private enum UserChange {

        CHANGE_PASSWORD, DISABLE_TOTP, ENABLE_TOTP, GENERATE_TOTP_SECRET, REQUEST_PASSWORD_RESET, UNLINK_PROVIDER,
        UPDATE_PROFILE
    }
}
