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

import com.bytechef.commons.util.LocalDateTimeUtils;
import com.bytechef.commons.util.RandomUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.domain.Authority;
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
import com.bytechef.platform.user.exception.InvalidPasswordException;
import com.bytechef.platform.user.exception.LastActiveAdminException;
import com.bytechef.platform.user.exception.LoginAlreadyUsedException;
import com.bytechef.platform.user.exception.TotpLockedException;
import com.bytechef.platform.user.exception.UserDeactivatedException;
import com.bytechef.platform.user.exception.UserNotFoundException;
import com.bytechef.platform.user.repository.AuthorityRepository;
import com.bytechef.platform.user.repository.PersistentTokenRepository;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.util.UserIdentifierUtils;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.validator.routines.EmailValidator;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class UserServiceImpl implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);

    private static final EmailValidator EMAIL_VALIDATOR = EmailValidator.getInstance();
    private static final int EMAIL_CHANGE_VALIDITY_DAYS = 1;
    private static final int NOT_ACTIVATED_USER_RETENTION_DAYS = 3;

    private final ApplicationEventPublisher applicationEventPublisher;
    private final AuthorityRepository authorityRepository;
    private final CacheManager cacheManager;
    private final ApplicationProperties.Security.TwoFactorAuthentication twoFactorAuthentication;
    private final PasswordEncoder passwordEncoder;
    private final PersistentTokenRepository persistentTokenRepository;
    private final TransactionTemplate suspendingTransactionTemplate;
    private final TenantService tenantService;
    private final SecretGenerator totpSecretGenerator = new DefaultSecretGenerator();
    private final DefaultCodeVerifier totpCodeVerifier;
    private final UserRepository userRepository;

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI"
    })
    public UserServiceImpl(
        ApplicationEventPublisher applicationEventPublisher, ApplicationProperties applicationProperties,
        AuthorityRepository authorityRepository, CacheManager cacheManager, PasswordEncoder passwordEncoder,
        PersistentTokenRepository persistentTokenRepository, PlatformTransactionManager transactionManager,
        TenantService tenantService, UserRepository userRepository) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.authorityRepository = authorityRepository;
        this.cacheManager = cacheManager;
        this.twoFactorAuthentication = getTwoFactorAuthentication(applicationProperties);
        this.passwordEncoder = passwordEncoder;
        this.persistentTokenRepository = persistentTokenRepository;
        this.tenantService = tenantService;
        this.userRepository = userRepository;

        suspendingTransactionTemplate = new TransactionTemplate(transactionManager);

        suspendingTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);

        totpCodeVerifier = new DefaultCodeVerifier(new DefaultCodeGenerator(), new SystemTimeProvider());

        totpCodeVerifier.setAllowedTimePeriodDiscrepancy(1);
    }

    @Override
    public Optional<User> activateInvitation(String key, String newPassword) {
        log.debug("Activating invited user for activation key {}", key);

        return userRepository.findByActivationKey(key)
            .filter(User::isInvited)
            .filter(user -> {
                Instant createdDate = user.getCreatedDate();

                return createdDate != null && createdDate.isAfter(
                    Instant.now()
                        .minus(NOT_ACTIVATED_USER_RETENTION_DAYS, ChronoUnit.DAYS));
            })
            .flatMap(user -> {
                long userId = Objects.requireNonNull(user.getId());

                if (userRepository.clearActivationKey(userId, key) == 0) {
                    return Optional.empty();
                }

                User claimedUser = userRepository.findById(userId)
                    .orElseThrow(UserNotFoundException::new);

                claimedUser.setActivated(true);
                claimedUser.setInvited(false);
                claimedUser.setPassword(passwordEncoder.encode(newPassword));

                User savedUser = userRepository.save(claimedUser);

                this.clearUserCaches(savedUser);

                return Optional.of(savedUser);
            });
    }

    @Override
    public Optional<User> activateRegistration(String key) {
        log.debug("Activating user for activation key {}", key);

        return userRepository.findByActivationKey(key)
            .filter(user -> !user.isInvited())
            .map(this::activateRegisteredUser);
    }

    @Override
    public Optional<User> activateRegistration(String key, Consumer<User> activatedUserConsumer) {
        log.debug("Activating user with a locked registration for activation key {}", key);

        return userRepository.findLockedByActivationKey(key)
            .filter(user -> !user.isInvited())
            .map(user -> {
                User activatedUser = activateRegisteredUser(user);

                suspendingTransactionTemplate.executeWithoutResult(
                    status -> activatedUserConsumer.accept(activatedUser));

                return activatedUser;
            });
    }

    @Override
    public User bindIdentityProvider(long id, long identityProviderId, String scimUserName, boolean active) {
        if (!active) {
            checkAnotherActiveAdminRemains(id);
        }

        User user = userRepository.findLockedById(id)
            .orElseThrow(UserNotFoundException::new);

        boolean pendingRegistration =
            !user.isActivated() && !user.isInvited() && user.getActivationKey() != null;

        if (user.getIdentityProviderId() != null || pendingRegistration) {
            throw new IdentityProviderConflictException();
        }

        clearPendingEmail(user);

        user.setIdentityProviderId(identityProviderId);
        user.setScimUserName(scimUserName);

        if (!active) {
            user.setActivationKey(null);

            persistentTokenRepository.deleteAllByUserId(id);
        } else if (!user.isActivated()) {
            user.setActivationKey(null);
        }

        user.setActivated(active);

        User savedUser = userRepository.save(user);

        clearUserCaches(savedUser);

        log.debug("Bound user {} to identity provider {}", id, identityProviderId);

        return savedUser;
    }

    @Override
    public void cancelEmailChange(long id) {
        User user = userRepository.findLockedById(id)
            .orElseThrow(UserNotFoundException::new);

        clearPendingEmail(user);

        clearUserCaches(userRepository.save(user));
    }

    @Override
    public void cancelEmailChange(long id, String key) {
        User user = userRepository.findLockedById(id)
            .orElseThrow(UserNotFoundException::new);

        if (!Objects.equals(user.getPendingEmailKey(), key)) {
            return;
        }

        clearPendingEmail(user);

        clearUserCaches(userRepository.save(user));
    }

    @Override
    public User confirmEmailChange(long id, String key) {
        User unlockedUser = userRepository.findById(id)
            .orElseThrow(UserNotFoundException::new);

        checkEmailChangeKey(unlockedUser, key);

        String email = unlockedUser.getPendingEmail();

        try {
            reserveIdentity(email);
        } catch (IdentityProviderConflictException identityProviderConflictException) {
            throw new EmailAlreadyUsedException();
        }

        User user = userRepository.findLockedById(id)
            .orElseThrow(UserNotFoundException::new);

        checkEmailChangeKey(user, key);
        checkEmailChange(user, email);

        boolean loginUsed = userRepository.findStoredByLogin(email)
            .filter(loginUser -> !Objects.equals(loginUser.getId(), id))
            .isPresent();

        if (loginUsed) {
            throw new EmailAlreadyUsedException();
        }

        clearUserCaches(user);

        clearPendingEmail(user);

        user.setEmail(email);
        user.setLogin(email);
        user.setResetDate(null);
        user.setResetKey(null);

        User savedUser = userRepository.save(user);

        clearUserCaches(savedUser);

        return savedUser;
    }

    @Override
    public Optional<User> completePasswordReset(String newPassword, String key) {
        log.debug("Reset user password for reset key {}", key);

        return userRepository.findByResetKey(key)
            .filter(user -> {
                Instant resetDate = user.getResetDate();

                return resetDate.isAfter(Instant.now()
                    .minus(1, ChronoUnit.DAYS));
            })
            .map(user -> {
                user.setPassword(passwordEncoder.encode(newPassword));
                user.setResetKey(null);
                user.setResetDate(null);

                clearPendingEmail(user);

                user = userRepository.save(user);

                persistentTokenRepository.deleteAllByUserId(Objects.requireNonNull(user.getId()));

                this.clearUserCaches(user);

                return user;
            });
    }

    @Override
    public long countActiveUsers() {
        return userRepository.countAllByActivatedIsTrue();
    }

    @Override
    @Transactional(readOnly = true)
    public long countUsers() {
        return userRepository.count();
    }

    @Override
    @Transactional
    public void changePassword(String currentClearTextPassword, String newPassword) {
        SecurityUtils.fetchCurrentUserLogin()
            .flatMap(userRepository::findStoredByLogin)
            .ifPresent(user -> {
                String currentEncryptedPassword = user.getPassword();

                if (!passwordEncoder.matches(currentClearTextPassword, currentEncryptedPassword)) {
                    throw new InvalidPasswordException();
                }

                String encryptedPassword = passwordEncoder.encode(newPassword);

                user.setPassword(encryptedPassword);

                user = userRepository.save(user);

                this.clearUserCaches(user);

                log.debug("Changed password for User: {}", user);
            });
    }

    @Override
    public User create(AdminUserDTO userDTO) {
        User user = new User();

        String login = userDTO.getLogin();

        user.setLogin(UserIdentifierUtils.normalize(login));
        user.setFirstName(userDTO.getFirstName());
        user.setLastName(userDTO.getLastName());

        String email = userDTO.getEmail();

        if (email != null) {
            if (!EMAIL_VALIDATOR.isValid(userDTO.getEmail())) {
                throw new InvalidEmailException(UserIdentifierUtils.normalize(email));
            }

            if (!getUsersBySimilarEmail(email).isEmpty()) {
                throw new EmailAlreadyUsedException();
            }

            user.setEmail(UserIdentifierUtils.normalize(email));
        }

        user.setExternalId(userDTO.getExternalId());
        user.setImageUrl(userDTO.getImageUrl());

        if (userDTO.getLangKey() == null) {
            user.setLangKey(UserConstants.DEFAULT_LANGUAGE); // default language
        } else {
            user.setLangKey(userDTO.getLangKey());
        }

        String encryptedPassword = passwordEncoder.encode(RandomUtils.generatePassword());

        user.setPassword(encryptedPassword);
        user.setResetKey(RandomUtils.generateResetKey());
        user.setResetDate(Instant.now());
        user.setActivated(true);

        if (userDTO.getAuthorities() != null) {
            Set<Authority> authorities = userDTO.getAuthorities()
                .stream()
                .map(authorityRepository::findByName)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .collect(Collectors.toSet());

            user.setAuthorities(authorities);
        }

        userRepository.save(user);

        this.clearUserCaches(user);

        log.debug("Created User: {}", user);

        return user;
    }

    @Override
    public Optional<User> deactivate(long id) {
        checkAnotherActiveAdminRemains(id);

        return userRepository.findLockedById(id)
            .map(user -> {
                user.setActivated(false);
                user.setActivationKey(null);

                User savedUser = userRepository.save(user);

                persistentTokenRepository.deleteAllByUserId(id);

                clearUserCaches(savedUser);

                log.debug("Deactivated user: {}", savedUser);

                return savedUser;
            });
    }

    @Override
    public void delete(String login) {
        userRepository.findStoredByLogin(login)
            .ifPresent(user -> {
                checkAnotherActiveAdminRemains(Objects.requireNonNull(user.getId()));

                deleteUser(user);

                log.debug("Deleted User: {}", user);
            });
    }

    @Override
    @Transactional
    public void disableTotp(String login) {
        userRepository.findStoredByLogin(login)
            .ifPresent(user -> {
                user.setTotpEnabled(false);
                user.setTotpSecret(null);

                userRepository.save(user);

                clearUserCaches(user);
            });
    }

    @Override
    @Transactional
    public void enableTotp(String login) {
        userRepository.findStoredByLogin(login)
            .ifPresent(user -> {
                user.setTotpEnabled(true);

                userRepository.save(user);

                persistentTokenRepository.resetTwoFactorVerified(Objects.requireNonNull(user.getId()));

                clearUserCaches(user);
            });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<User> fetchCurrentUser() {
        return SecurityUtils.fetchCurrentUserLogin()
            .flatMap(userRepository::findByLogin);
    }

    @Override
    public Optional<User> fetchUser(long id) {
        return userRepository.findById(id);
    }

    @Override
    public Optional<User> fetchUserByAuthProviderAndProviderId(String authProvider, String providerId) {
        return userRepository.findByAuthProviderAndProviderId(authProvider, providerId);
    }

    @Override
    public Optional<User> fetchUserByEmail(String email) {
        if (email == null) {
            return Optional.empty();
        }

        return fetchSameEmailUser(
            userRepository.findAllByEmailIgnoreCase(UserIdentifierUtils.normalize(email)), email);
    }

    @Override
    public Optional<User> fetchUserByLogin(String login) {
        return userRepository.findByLogin(login);
    }

    @Override
    @Transactional
    public User findOrCreateSocialUser(
        String email, String firstName, String lastName, String imageUrl, String authProvider, String providerId,
        boolean autoProvision, String defaultAuthority, @Nullable Long identityProviderId) {

        if (email != null && (autoProvision || identityProviderId != null)) {
            reserveIdentity(email);
        }

        Optional<User> existingUser = userRepository.findLockedByAuthProviderAndProviderId(authProvider, providerId);

        if (existingUser.isPresent()) {
            User user = existingUser.get();

            checkIdentityProvider(user, identityProviderId);

            if (!user.isActivated()) {
                if (!isActivationPending(user)) {
                    throw createDeactivatedUserException(user, authProvider);
                }

                activatePendingUser(user);
            }

            user.setFirstName(firstName);
            user.setLastName(lastName);
            user.setImageUrl(imageUrl);

            user = userRepository.save(user);

            clearUserCaches(user);

            return user;
        }

        if (email == null) {
            throw new IllegalStateException("The identity provider supplied no verified email address");
        }

        List<User> similarEmailUsers = userRepository.findAllLockedByEmailIgnoreCaseOrderById(
            UserIdentifierUtils.normalize(email));

        if (!similarEmailUsers.isEmpty()) {
            User user = fetchSameEmailUser(similarEmailUsers, email)
                .orElseThrow(() -> {
                    log.warn(
                        "Refusing a {} sign-in: its email address only resembles the address of an existing user, or " +
                            "matches several. Ids of these users: {}",
                        authProvider, similarEmailUsers.stream()
                            .map(User::getId)
                            .toList());

                    return new IllegalStateException("The email address does not identify exactly one user");
                });

            checkIdentityProvider(user, identityProviderId);

            if (!user.isActivated()) {
                if (!isActivationPending(user)) {
                    throw createDeactivatedUserException(user, authProvider);
                }

                activatePendingUser(user);
            }

            user.setAuthProvider(authProvider);
            user.setProviderId(providerId);
            user.setFirstName(firstName);
            user.setLastName(lastName);
            user.setImageUrl(imageUrl);

            user = userRepository.save(user);

            clearUserCaches(user);

            return user;
        }

        if (!autoProvision) {
            throw new IllegalStateException("Auto-provisioning is disabled for this identity provider");
        }

        String normalizedEmail = UserIdentifierUtils.normalize(email);

        if (!UserIdentifierUtils.isSame(email, normalizedEmail)) {
            throw new IllegalStateException("The email address cannot be stored without changing it");
        }

        User newUser = new User();

        newUser.setLogin(normalizedEmail);
        newUser.setEmail(normalizedEmail);
        newUser.setFirstName(firstName);
        newUser.setLastName(lastName);
        newUser.setImageUrl(imageUrl);
        newUser.setAuthProvider(authProvider);
        newUser.setProviderId(providerId);
        newUser.setActivated(true);
        newUser.setLangKey(UserConstants.DEFAULT_LANGUAGE);
        newUser.setPassword(passwordEncoder.encode(RandomUtils.generatePassword()));

        Set<Authority> authorities = new HashSet<>();

        authorityRepository.findByName(defaultAuthority)
            .ifPresent(authorities::add);

        newUser.setAuthorities(authorities);

        userRepository.save(newUser);

        clearUserCaches(newUser);

        log.debug("Created social login user: {}", newUser);

        return newUser;
    }

    @Override
    @Transactional(readOnly = true)
    public SocialUserStatus getSocialUserStatus(String authProvider, String providerId, @Nullable String email) {
        Optional<User> linkedUserOptional = userRepository.findByAuthProviderAndProviderId(authProvider, providerId);

        if (linkedUserOptional.isPresent()) {
            return getSocialUserStatus(linkedUserOptional.get());
        }

        if (email == null) {
            return SocialUserStatus.NOT_FOUND;
        }

        List<User> similarEmailUsers = userRepository.findAllByEmailIgnoreCaseOrderById(
            UserIdentifierUtils.normalize(email));

        if (similarEmailUsers.isEmpty()) {
            return SocialUserStatus.NOT_FOUND;
        }

        return fetchSameEmailUser(similarEmailUsers, email)
            .map(user -> user.isActivated() ? SocialUserStatus.UNLINKED : getSocialUserStatus(user))
            .orElse(SocialUserStatus.EXISTING);
    }

    @Override
    @Transactional
    public String generateTotpSecret(String login) {
        Optional<User> optionalUser = userRepository.findStoredByLogin(login);

        if (optionalUser.isEmpty()) {
            return totpSecretGenerator.generate();
        }

        User user = optionalUser.get();

        String existingSecret = user.getTotpSecret();

        if (existingSecret != null && user.isTotpEnabled()) {
            return existingSecret;
        }

        String secret = totpSecretGenerator.generate();

        user.setTotpSecret(secret);

        userRepository.save(user);

        clearUserCaches(user);

        return secret;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<User> getAllManagedUsers(Pageable pageable) {
        return userRepository.findAll(pageable);
    }

    @Override
    public User getCurrentUser() {
        return fetchCurrentUser()
            .orElseThrow(UserNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isRegistrationPending(String activationKey) {
        return userRepository.findByActivationKey(activationKey)
            .filter(user -> !user.isInvited())
            .isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isUserActivated(String login) {
        return userRepository.isActivatedByLogin(login)
            .orElse(false);
    }

    @Override
    public void removeOldPersistentTokens() {
        LocalDate now = LocalDate.now();

        persistentTokenRepository.findAllByTokenDateBefore(now.minusDays(PersistentToken.VALIDITY_DAYS))
            .forEach(token -> {
                log.debug("Deleting token {}", token.getSeries());

                persistentTokenRepository.delete(token);
            });
    }

    @Override
    public void renewEmailChange(long id, String key) {
        User user = userRepository.findLockedById(id)
            .orElseThrow(UserNotFoundException::new);

        if (user.getPendingEmail() == null || !Objects.equals(user.getPendingEmailKey(), key)) {
            throw new AccountResourceException(
                "No pending email change was found for this key", AccountErrorType.EMAIL_CHANGE_NOT_FOUND);
        }

        user.setPendingEmailDate(Instant.now());

        clearUserCaches(userRepository.save(user));
    }

    @Override
    public User requestEmailChange(long id, String email) {
        String pendingEmail = UserIdentifierUtils.normalize(email);

        if (!EMAIL_VALIDATOR.isValid(pendingEmail) || pendingEmail.length() > UserConstants.LOGIN_MAX_LENGTH) {
            throw new InvalidEmailException(email);
        }

        User user = userRepository.findLockedById(id)
            .orElseThrow(UserNotFoundException::new);

        user.setPendingEmail(pendingEmail);
        user.setPendingEmailDate(Instant.now());
        user.setPendingEmailKey(RandomUtils.generateActivationKey());

        User savedUser = userRepository.save(user);

        clearUserCaches(savedUser);

        return savedUser;
    }

    @Override
    public User requestEmailChange(
        long id, String firstName, String lastName, String email, String langKey, String imageUrl) {

        User user = userRepository.findById(id)
            .orElseThrow(UserNotFoundException::new);

        update(firstName, lastName, user.getEmail(), langKey, imageUrl);

        return requestEmailChange(id, email);
    }

    @Override
    public Optional<User> requestPasswordReset(String email) {
        return fetchSameEmailUser(getUsersBySimilarEmail(email), email)
            .filter(User::isActivated)
            .map(user -> {
                user.setResetKey(RandomUtils.generateResetKey());
                user.setResetDate(Instant.now());

                user = userRepository.save(user);

                this.clearUserCaches(user);

                return user;
            });
    }

    @Override
    public ProviderLinkStatus linkProvider(String login, String authProvider, String providerId) {
        Assert.hasText(providerId, "'providerId' must not be empty");

        User user = userRepository.findStoredByLogin(login)
            .filter(User::isActivated)
            .orElse(null);

        if (user == null) {
            return ProviderLinkStatus.USER_NOT_FOUND;
        }

        boolean local =
            user.getAuthProvider() == null || UserConstants.AUTH_PROVIDER_LOCAL.equals(user.getAuthProvider());

        if (user.getIdentityProviderId() != null ||
            !local && !UserConstants.SOCIAL_AUTH_PROVIDERS.contains(user.getAuthProvider())) {

            return ProviderLinkStatus.MANAGED_BY_IDENTITY_PROVIDER;
        }

        Optional<User> linkedUserOptional = userRepository.findByAuthProviderAndProviderId(authProvider, providerId);

        if (linkedUserOptional.isPresent()) {
            User linkedUser = linkedUserOptional.get();

            return Objects.equals(linkedUser.getId(), user.getId())
                ? ProviderLinkStatus.LINKED : ProviderLinkStatus.IDENTITY_ALREADY_LINKED;
        }

        if (!local) {
            return ProviderLinkStatus.ACCOUNT_ALREADY_LINKED;
        }

        user.setAuthProvider(authProvider);
        user.setProviderId(providerId);

        clearUserCaches(userRepository.save(user));

        return ProviderLinkStatus.LINKED;
    }

    @Override
    public User registerUser(AdminUserDTO userDTO, String password) {
        if (!EMAIL_VALIDATOR.isValid(userDTO.getEmail())) {
            throw new InvalidEmailException(userDTO.getEmail());
        }

        String email = userDTO.getEmail();

        for (User existingUser : getUsersBySimilarEmail(email)) {
            if (!UserIdentifierUtils.isSame(existingUser.getEmail(), email)) {
                throw new EmailAlreadyUsedException();
            }
        }

        String login = userDTO.getLogin();

        userRepository.findStoredByLogin(UserIdentifierUtils.normalize(login))
            .ifPresent(existingUser -> {
                boolean removed = removePendingRegistration(existingUser);

                if (!removed) {
                    throw new LoginAlreadyUsedException();
                }
            });

        for (User existingUser : getUsersBySimilarEmail(email)) {
            if (!UserIdentifierUtils.isSame(existingUser.getEmail(), email) ||
                !removePendingRegistration(existingUser)) {

                throw new EmailAlreadyUsedException();
            }
        }

        User newUser = new User();

        String encryptedPassword = passwordEncoder.encode(password);

        newUser.setLogin(UserIdentifierUtils.normalize(login));
        // new user gets initially a generated password
        newUser.setPassword(encryptedPassword);
        newUser.setFirstName(userDTO.getFirstName());
        newUser.setLastName(userDTO.getLastName());

        if (email != null) {
            newUser.setEmail(UserIdentifierUtils.normalize(email));
        }

        newUser.setImageUrl(userDTO.getImageUrl());
        newUser.setLangKey(userDTO.getLangKey());
        // new user is not active
        newUser.setActivated(false);
        // new user gets registration key
        newUser.setActivationKey(RandomUtils.generateActivationKey());

        Set<Authority> authorities = new HashSet<>();

        authorityRepository.findByName(AuthorityConstants.ADMIN)
            .ifPresent(authorities::add);

        newUser.setAuthorities(authorities);

        userRepository.save(newUser);

        this.clearUserCaches(newUser);

        log.debug("Created User: {}", newUser);

        return newUser;
    }

    /**
     * Update all information for a specific user, and return the modified user.
     *
     * @param userDTO user to update.
     * @return updated user.
     */
    @Override
    public Optional<User> update(AdminUserDTO userDTO) {
        return Optional.of(userRepository.findById(userDTO.getId()))
            .filter(Optional::isPresent)
            .map(Optional::get)
            .map(user -> {
                this.clearUserCaches(user);

                boolean activated = user.isActivated();
                List<Long> authorityIds = user.getAuthorityIds();

                String login = userDTO.getLogin();

                user.setLogin(UserIdentifierUtils.normalize(login));
                user.setFirstName(userDTO.getFirstName());
                user.setLastName(userDTO.getLastName());

                if (userDTO.getEmail() != null) {
                    String email = userDTO.getEmail();

                    checkEmailChange(user, email);

                    if (!UserIdentifierUtils.isSame(user.getEmail(), email)) {
                        clearPendingEmail(user);
                    }

                    user.setEmail(UserIdentifierUtils.normalize(email));
                }

                user.setExternalId(userDTO.getExternalId());
                user.setImageUrl(userDTO.getImageUrl());

                if (user.isActivated() && !userDTO.isActivated()) {
                    user.setActivationKey(null);

                    persistentTokenRepository.deleteAllByUserId(userDTO.getId());
                }

                user.setActivated(userDTO.isActivated());
                user.setLangKey(userDTO.getLangKey());

                Set<String> authorityNames = userDTO.getAuthorities();

                if (authorityNames != null) {
                    user.setAuthorities(
                        authorityNames.stream()
                            .map(authorityRepository::findByName)
                            .filter(Optional::isPresent)
                            .map(Optional::get)
                            .collect(Collectors.toSet()));
                }

                if (isActivationOrAuthorityLost(activated, authorityIds, user)) {
                    checkAnotherActiveAdminRemains(user);
                }

                user = userRepository.save(user);

                this.clearUserCaches(user);

                log.debug("Changed Information for User: {}", user);

                return user;
            });
    }

    /**
     * Update basic information (first name, last name, email, language) for the current user.
     *
     * @param firstName first name of user.
     * @param lastName  last name of user.
     * @param email     email id of user.
     * @param langKey   language key.
     * @param imageUrl  image URL of user.
     */
    @Override
    public void update(String firstName, String lastName, String email, String langKey, String imageUrl) {
        SecurityUtils.fetchCurrentUserLogin()
            .flatMap(userRepository::findStoredByLogin)
            .ifPresent(user -> {
                boolean emailChanged = !Objects.equals(email, user.getEmail()) &&
                    !UserIdentifierUtils.isSame(email, user.getEmail());

                if (emailChanged && !EMAIL_VALIDATOR.isValid(email)) {
                    throw new InvalidEmailException(email);
                }

                if (emailChanged && user.getIdentityProviderId() != null) {
                    throw new AccountResourceException(
                        "The email is managed by the identity provider",
                        AccountErrorType.EMAIL_MANAGED_BY_IDENTITY_PROVIDER);
                }

                clearUserCaches(user);

                if (emailChanged) {
                    clearPendingEmail(user);
                }

                user.setFirstName(firstName);
                user.setLastName(lastName);

                if (email != null) {
                    user.setEmail(UserIdentifierUtils.normalize(email));
                }

                if (user.getIdentityProviderId() == null && user.getEmail() != null) {
                    user.setLogin(user.getEmail());
                }

                user.setLangKey(langKey);
                user.setImageUrl(imageUrl);

                userRepository.save(user);

                this.clearUserCaches(user);

                log.debug("Changed Information for User: {}", user);
            });
    }

    @Override
    @Transactional(readOnly = true)
    public Page<User> getAllActiveUsers(Pageable pageable) {
        return userRepository.findAllByIdNotNullAndActivatedIsTrue(pageable);
    }

    @Override
    public User getUser(long id) {
        return userRepository.findById(id)
            .orElseThrow(UserNotFoundException::new);
    }

    @Override
    public User getUser(String login) {
        return userRepository.findByLogin(login)
            .orElseThrow(UserNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> getUsersByExternalId(String externalId) {
        return userRepository.findAllByExternalIdOrderById(externalId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> getUsersBySimilarEmail(String email) {
        if (email == null) {
            return List.of();
        }

        return userRepository.findAllByEmailIgnoreCaseOrderById(UserIdentifierUtils.normalize(email));
    }

    @Override
    public void reserveIdentity(String identity) {
        if (!tenantService.isMultiTenantEnabled()) {
            return;
        }

        tenantService.lockUserIdentity(identity);

        String currentTenantId = TenantContext.getCurrentTenantId();

        boolean usedInAnotherTenant = Stream.concat(
            tenantService.getTenantIdsByUserEmail(identity)
                .stream(),
            tenantService.getTenantIdsByUserLogin(identity)
                .stream())
            .anyMatch(tenantId -> !tenantId.equals(currentTenantId));

        if (usedInAnotherTenant) {
            throw new IdentityProviderConflictException();
        }
    }

    @Override
    public void save(User user) {
        Long id = user.getId();

        if (id != null) {
            userRepository.findById(id)
                .ifPresent(storedUser -> {
                    if (isActivationOrAuthorityLost(storedUser.isActivated(), storedUser.getAuthorityIds(), user)) {
                        checkAnotherActiveAdminRemains(user);
                    }

                    if (storedUser.isActivated() && !user.isActivated()) {
                        user.setActivationKey(null);

                        persistentTokenRepository.deleteAllByUserId(id);
                    }

                    clearUserCaches(storedUser);
                });
        }

        User savedUser = userRepository.save(user);

        clearUserCaches(savedUser);
    }

    @Override
    public void unbindIdentityProvider(long identityProviderId) {
        List<User> users = userRepository.findAllByIdentityProviderId(identityProviderId);

        userRepository.unbindIdentityProvider(identityProviderId);

        users.forEach(this::clearUserCaches);
    }

    @Override
    public void unlinkProvider(String login) {
        User user = userRepository.findStoredByLogin(login)
            .orElseThrow(UserNotFoundException::new);

        user.setAuthProvider(UserConstants.AUTH_PROVIDER_LOCAL);
        user.setProviderId(null);

        userRepository.save(user);

        clearUserCaches(user);
    }

    @Override
    public boolean verifyTotpCode(String login, String code) {
        User user = userRepository.findByLogin(login)
            .flatMap(cachedUser -> userRepository.findById(Objects.requireNonNull(cachedUser.getId())))
            .orElse(null);

        if (user == null || !user.isActivated() || user.getTotpSecret() == null) {
            return false;
        }

        long userId = Objects.requireNonNull(user.getId());
        boolean lockoutEnabled = isTotpLockoutEnabled();

        if (lockoutEnabled) {
            registerTotpAttempt(userId);
        }

        if (code == null || code.isBlank() || !totpCodeVerifier.isValidCode(user.getTotpSecret(), code)) {
            if (lockoutEnabled) {
                logTotpLockout(userId);
            }

            return false;
        }

        if (lockoutEnabled) {
            userRepository.resetTotpAttempts(userId);
        }

        return true;
    }

    @Override
    public void removeNotActivatedUsers() {
        userRepository
            .findAllByActivatedIsFalseAndActivationKeyIsNotNullAndCreatedDateBefore(
                LocalDateTimeUtils.toLocalDateTime(
                    Instant.now()
                        .minus(NOT_ACTIVATED_USER_RETENTION_DAYS, ChronoUnit.DAYS)))
            .forEach(user -> userRepository.lockPendingRegistration(user.getId(), user.getActivationKey())
                .ifPresent(userId -> {
                    log.debug("Deleting not activated user {}", user.getLogin());

                    deleteUser(user);
                }));
    }

    private static ApplicationProperties.Security.TwoFactorAuthentication getTwoFactorAuthentication(
        ApplicationProperties applicationProperties) {

        ApplicationProperties.Security security = applicationProperties.getSecurity();

        if (security == null) {
            return new ApplicationProperties.Security.TwoFactorAuthentication();
        }

        ApplicationProperties.Security.TwoFactorAuthentication twoFactorAuthentication =
            security.getTwoFactorAuthentication();

        Duration lockoutDuration = twoFactorAuthentication.getLockoutDuration();

        if (twoFactorAuthentication.getMaxFailedAttempts() > 0 &&
            (lockoutDuration == null || !lockoutDuration.isPositive())) {

            throw new IllegalStateException(
                "bytechef.security.two-factor-authentication.lockout-duration must be positive when " +
                    "bytechef.security.two-factor-authentication.max-failed-attempts is set");
        }

        return twoFactorAuthentication;
    }

    private void activatePendingUser(User user) {
        revokeAccess(user);

        user.setActivated(true);
        user.setActivationKey(null);
        user.setInvited(false);
    }

    private User activateRegisteredUser(User user) {
        user.setActivated(true);
        user.setActivationKey(null);

        User savedUser = userRepository.save(user);

        clearUserCaches(savedUser);

        log.debug("Activated user: {}", savedUser);

        return savedUser;
    }

    private static void checkEmailChangeKey(User user, String key) {
        Instant pendingEmailDate = user.getPendingEmailDate();

        boolean valid = user.getIdentityProviderId() == null && user.getPendingEmail() != null &&
            Objects.equals(user.getPendingEmailKey(), key) && pendingEmailDate != null &&
            pendingEmailDate.isAfter(
                Instant.now()
                    .minus(EMAIL_CHANGE_VALIDITY_DAYS, ChronoUnit.DAYS));

        if (!valid) {
            throw new AccountResourceException(
                "No pending email change was found for this key", AccountErrorType.EMAIL_CHANGE_NOT_FOUND);
        }
    }

    private static void clearPendingEmail(User user) {
        user.setPendingEmail(null);
        user.setPendingEmailDate(null);
        user.setPendingEmailKey(null);
    }

    private void checkEmailChange(User user, String email) {
        if (UserIdentifierUtils.isSame(user.getEmail(), email)) {
            return;
        }

        boolean used = getUsersBySimilarEmail(email).stream()
            .anyMatch(similarEmailUser -> !Objects.equals(similarEmailUser.getId(), user.getId()));

        if (used) {
            throw new EmailAlreadyUsedException();
        }
    }

    private void checkAnotherActiveAdminRemains(User user) {
        List<Long> authorityIds = user.getAuthorityIds();

        boolean activeAdmin = user.isActivated() && authorityRepository.findByName(AuthorityConstants.ADMIN)
            .map(Authority::getId)
            .filter(authorityIds::contains)
            .isPresent();

        if (!activeAdmin) {
            checkAnotherActiveAdminRemains(Objects.requireNonNull(user.getId()));
        }
    }

    private void checkAnotherActiveAdminRemains(long userId) {
        userRepository.lockActiveUserIdsByAuthorityName(AuthorityConstants.ADMIN);

        List<Long> activeAdminIds = userRepository.findActiveUserIdsByAuthorityName(AuthorityConstants.ADMIN);

        if (activeAdminIds.equals(List.of(userId))) {
            throw new LastActiveAdminException();
        }
    }

    private static void checkIdentityProvider(User user, @Nullable Long identityProviderId) {
        Long userIdentityProviderId = user.getIdentityProviderId();

        if (identityProviderId != null && userIdentityProviderId != null &&
            !identityProviderId.equals(userIdentityProviderId)) {

            throw new IdentityProviderConflictException();
        }
    }

    private void clearUserCaches(User user) {
        evictUser(UserRepository.USERS_BY_LOGIN_CACHE, user.getLogin());

        if (user.getEmail() != null) {
            evictUser(UserRepository.USERS_BY_EMAIL_CACHE, UserIdentifierUtils.normalize(user.getEmail()));
        }
    }

    private static UserDeactivatedException createDeactivatedUserException(User user, String authProvider) {
        log.warn("Refusing a {} sign-in: user {} is deactivated", authProvider, user.getId());

        return new UserDeactivatedException();
    }

    private static Optional<User> fetchSameEmailUser(List<User> users, String email) {
        List<User> sameEmailUsers = users.stream()
            .filter(user -> UserIdentifierUtils.isSame(user.getEmail(), email))
            .toList();

        if (sameEmailUsers.size() > 1) {
            log.warn("Refusing an email lookup that matches {} users", sameEmailUsers.size());
        }

        if (sameEmailUsers.size() != 1) {
            return Optional.empty();
        }

        return Optional.of(sameEmailUsers.getFirst());
    }

    private void evictUser(String cacheName, String key) {
        Cache cache = Objects.requireNonNull(cacheManager.getCache(cacheName));
        Object tenantKey = TenantCacheKeyUtils.getKey(key);

        cache.evict(tenantKey);

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                cache.evict(tenantKey);
            }
        });
    }

    private static boolean isActivationOrAuthorityLost(boolean activated, List<Long> authorityIds, User user) {
        return (activated && !user.isActivated()) || !user.getAuthorityIds()
            .containsAll(authorityIds);
    }

    private static SocialUserStatus getSocialUserStatus(User user) {
        return isActivationPending(user) && !user.isInvited()
            ? SocialUserStatus.PENDING_REGISTRATION : SocialUserStatus.EXISTING;
    }

    private static boolean isActivationPending(User user) {
        return !user.isActivated() && user.getActivationKey() != null;
    }

    private void revokeAccess(User user) {
        user.setPassword(passwordEncoder.encode(RandomUtils.generatePassword()));
        user.setResetDate(null);
        user.setResetKey(null);

        persistentTokenRepository.deleteAllByUserId(Objects.requireNonNull(user.getId()));
    }

    private boolean isTotpLockoutEnabled() {
        return twoFactorAuthentication.getMaxFailedAttempts() > 0;
    }

    private void logTotpLockout(long userId) {
        userRepository.findById(userId)
            .map(User::getTotpLockoutUntil)
            .filter(totpLockoutUntil -> totpLockoutUntil.isAfter(Instant.now()))
            .ifPresent(totpLockoutUntil -> log.warn(
                "Two-factor verification of user {} is locked until {} after repeated wrong codes", userId,
                totpLockoutUntil));
    }

    private void registerTotpAttempt(long userId) {
        Instant now = Instant.now();

        int updatedCount = userRepository.registerTotpAttempt(
            userId, twoFactorAuthentication.getMaxFailedAttempts(), now,
            now.plus(twoFactorAuthentication.getLockoutDuration()));

        if (updatedCount == 0) {
            throw new TotpLockedException();
        }
    }

    private void deleteUser(User user) {
        long userId = Objects.requireNonNull(user.getId());

        applicationEventPublisher.publishEvent(new UserDeletingEvent(userId));

        persistentTokenRepository.deleteAllByUserId(userId);
        userRepository.deleteById(userId);

        this.clearUserCaches(user);
    }

    private boolean removePendingRegistration(User existingUser) {
        if (existingUser.isActivated() || existingUser.getActivationKey() == null || existingUser.isInvited()) {
            return false;
        }

        Optional<Long> lockedUserId = userRepository.lockPendingRegistration(
            existingUser.getId(), existingUser.getActivationKey());

        if (lockedUserId.isPresent()) {
            deleteUser(existingUser);
        } else if (userRepository.existsById(existingUser.getId())) {
            return false;
        } else {
            clearUserCaches(existingUser);
        }

        return true;
    }
}
