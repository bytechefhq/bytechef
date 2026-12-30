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
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.event.UserDeletingEvent;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.exception.IdentityProviderConflictException;
import com.bytechef.platform.user.exception.LoginAlreadyUsedException;
import com.bytechef.platform.user.exception.TotpLockedException;
import com.bytechef.platform.user.exception.UserDeactivatedException;
import com.bytechef.platform.user.repository.AuthorityRepository;
import com.bytechef.platform.user.repository.PersistentTokenRepository;
import com.bytechef.platform.user.repository.UserRepository;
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
import org.apache.commons.lang3.RandomStringUtils;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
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

        assertThat(userService.completePasswordReset(NEW_PASSWORD, resetKey)).isPresent();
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
            persistentTokenRepository, transactionManager, userRepository);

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
            persistentTokenRepository, transactionManager, userRepository))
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
        user.setIdentityProviderId(identityProviderId);
        user.setLogin("johndoe");

        long userId = Objects.requireNonNull(userRepository.save(user)
            .getId());

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(user.getLogin(), null, List.of()));

        SecurityContextHolder.setContext(securityContext);

        try {
            userService.update("Jane", "Smith", "new@example.com", "en", null);
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertThat(userRepository.findById(userId)).hasValueSatisfying(storedUser -> {
            assertThat(storedUser.getFirstName()).isEqualTo("Jane");
            assertThat(storedUser.getLogin()).isEqualTo(expectedLogin);
        });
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

    /**
     * {@code UserRepository.findAllByAuthorityName} is hand-written SQL over three tables, and it runs on every load of
     * the workspace members page to project tenant admins as inherited workspace admins. Both of its consumers mock the
     * repository, so before this test the statement had never executed against a database at all — a wrong join, a
     * mistyped column or a missing {@code activated} predicate would have surfaced only in production.
     */
    @Test
    @Transactional
    void testGetUsersByAuthorityNameReturnsOnlyActivatedAdmins() {
        long adminAuthorityId = authorityId(AuthorityConstants.ADMIN);
        long userAuthorityId = authorityId(AuthorityConstants.USER);

        User activatedAdmin = saveUser("activatedadmin", true, adminAuthorityId);
        User deactivatedAdmin = saveUser("deactivatedadmin", false, adminAuthorityId);
        User activatedMember = saveUser("activatedmember", true, userAuthorityId);

        List<User> admins = userService.getUsersByAuthorityName(AuthorityConstants.ADMIN);

        // The deactivated admin is the case the SQL's `u.activated = true` exists for: showing them as an inherited
        // workspace admin would advertise access nobody has. The ROLE_USER row proves the authority join filters at
        // all.
        assertThat(admins).extracting(User::getId)
            .contains(activatedAdmin.getId())
            .doesNotContain(deactivatedAdmin.getId(), activatedMember.getId());
    }

    private long authorityId(String authorityName) {
        Authority authority = authorityRepository.findByName(authorityName)
            .orElseThrow();

        return authority.getId();
    }

    private User saveUser(String login, boolean activated, long authorityId) {
        User newUser = new User();

        newUser.setActivated(activated);
        newUser.setAuthorityIds(List.of(authorityId));
        newUser.setEmail(login + "@localhost");
        newUser.setFirstName(DEFAULT_FIRSTNAME);
        newUser.setLangKey(DEFAULT_LANGKEY);
        newUser.setLastName(DEFAULT_LASTNAME);
        newUser.setLogin(login);
        newUser.setPassword(RandomStringUtils.randomAlphanumeric(60));

        return userRepository.save(newUser);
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
