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

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.ProviderLinkStatus;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.dto.SocialUserStatus;
import com.bytechef.platform.user.dto.TenantUserDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.exception.InvalidEmailException;
import com.bytechef.platform.user.exception.LoginAlreadyUsedException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.validator.PasswordValidator;
import com.bytechef.platform.user.webhook.SignUpWebhook;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class UserRegistrationFacadeImpl implements UserRegistrationFacade {

    private static final Logger log = LoggerFactory.getLogger(UserRegistrationFacadeImpl.class);

    private final MailService mailService;
    private final ApplicationProperties.SignUp signUp;
    private final SignUpWebhook signUpWebhook;
    private final TenantService tenantService;
    private final UserRegistrationLock userRegistrationLock;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public UserRegistrationFacadeImpl(
        ApplicationProperties applicationProperties, MailService mailService, SignUpWebhook signUpWebhook,
        TenantService tenantService, UserRegistrationLock userRegistrationLock, UserService userService) {

        this.mailService = mailService;
        this.signUp = applicationProperties.getSignUp();
        this.signUpWebhook = signUpWebhook;
        this.tenantService = tenantService;
        this.userRegistrationLock = userRegistrationLock;
        this.userService = userService;
    }

    @Override
    public void acceptInvitation(String key, String newPassword) {
        PasswordValidator.validate(newPassword);

        Optional<User> userOptional;

        if (tenantService.isMultiTenantEnabled()) {
            String tenantId = tenantService.getTenantIdByUserActivationKey(key);

            if (tenantId == null) {
                throw createInvitationNotFoundException();
            }

            userOptional = TenantContext.callWithTenantId(
                tenantId, () -> userService.activateInvitation(key, newPassword));
        } else {
            userOptional = userService.activateInvitation(key, newPassword);
        }

        if (userOptional.isEmpty()) {
            throw createInvitationNotFoundException();
        }
    }

    @Override
    public void activateRegistration(String key) {
        Optional<User> userOptional = activateUser(key);

        if (userOptional.isEmpty()) {
            throw new AccountResourceException(
                "No user was found for this activation key", AccountErrorType.USER_NOT_FOUND);
        }
    }

    @Override
    public TenantUserDTO linkSocialUser(SocialUserDTO socialUserDTO, String tenantId, String login) {
        return userRegistrationLock.callLocked(() -> {
            if (isLinkedInAnotherTenant(socialUserDTO, tenantId)) {
                throw createIdentityAlreadyLinkedException();
            }

            checkLinked(
                TenantContext.callWithTenantId(
                    tenantId,
                    () -> userService.linkProvider(login, socialUserDTO.authProvider(), socialUserDTO.providerId())));

            return TenantContext.callWithTenantId(
                tenantId, () -> new TenantUserDTO(userService.getUser(login), tenantId));
        });
    }

    @Override
    public void registerUser(AdminUserDTO userDTO, String password) {
        validateEmailDomain(userDTO.getEmail());
        validateSignUp(userDTO);

        PasswordValidator.validate(password);

        User user = userService.registerUser(userDTO, password);

        if (signUp.isActivationRequired()) {
            mailService.sendActivationEmail(user);
        } else {
            activateRegistration(user.getActivationKey());
        }
    }

    @Override
    public void sendActivationEmail(String email) {
        userService.fetchUserByEmail(email)
            .ifPresent(mailService::sendActivationEmail);
    }

    @Override
    public TenantUserDTO signInSocialUser(SocialUserDTO socialUserDTO, boolean registration) {
        if (tenantService.isMultiTenantEnabled()) {
            return signInTenantSocialUser(socialUserDTO, registration);
        }

        SocialUserStatus socialUserStatus = getSocialUserStatus(socialUserDTO);

        if (socialUserStatus == SocialUserStatus.EXISTING || socialUserStatus == SocialUserStatus.UNLINKED) {
            return findOrCreateSocialUser(socialUserDTO, false);
        }

        if (socialUserStatus == SocialUserStatus.NOT_FOUND) {
            validateSocialRegistration(socialUserDTO, registration);
        }

        return userRegistrationLock.callLocked(() -> registerSocialUser(socialUserDTO, registration));
    }

    private Optional<User> activateUser(String key) {
        boolean multiTenantEnabled = tenantService.isMultiTenantEnabled();

        if (multiTenantEnabled) {
            String tenantId = tenantService.getTenantIdByUserActivationKey(key);

            if (tenantId != null) {
                return TenantContext.callWithTenantId(tenantId, () -> userService.activateRegistration(key));
            }
        }

        if (!userService.isRegistrationPending(key)) {
            return Optional.empty();
        }

        return userRegistrationLock.callLocked(
            () -> userService.activateRegistration(
                key, multiTenantEnabled ? this::createTenantIfAbsent : user -> checkOrganizationAbsent()));
    }

    private <T> T callInNewTenant(Callable<T> callable) {
        String tenantId = tenantService.createTenant();

        try {
            return TenantContext.callWithTenantId(tenantId, callable);
        } catch (RuntimeException exception) {
            try {
                tenantService.deleteTenant(tenantId);
            } catch (RuntimeException deleteException) {
                exception.addSuppressed(deleteException);

                log.error("Failed to delete tenant {} after saving its user failed", tenantId, deleteException);
            }

            throw exception;
        }
    }

    private static void checkLinked(ProviderLinkStatus providerLinkStatus) {
        switch (providerLinkStatus) {
            case ACCOUNT_ALREADY_LINKED -> throw new AccountResourceException(
                "The account is already linked to a provider", AccountErrorType.ACCOUNT_ALREADY_LINKED);
            case IDENTITY_ALREADY_LINKED -> throw createIdentityAlreadyLinkedException();
            case MANAGED_BY_IDENTITY_PROVIDER -> throw new AccountResourceException(
                "The account is managed by an identity provider", AccountErrorType.PROVIDER_LINK_NOT_ALLOWED);
            case USER_NOT_FOUND -> throw new AccountResourceException(
                "No active user was found", AccountErrorType.USER_NOT_FOUND);
            default -> {
            }
        }
    }

    private void checkOrganizationAbsent() {
        if (userService.countActiveUsers() > 0) {
            throw new AccountResourceException(
                "Organization already exists", AccountErrorType.ORGANIZATION_ALREADY_EXISTS);
        }
    }

    private static void checkRegistrationRequested(boolean registration) {
        if (!registration) {
            throw new AccountResourceException("No account was found", AccountErrorType.ACCOUNT_NOT_FOUND);
        }
    }

    private void checkSignUpEnabled(boolean multiTenantEnabled) {
        if (!signUp.isEnabled() && (multiTenantEnabled || userService.countActiveUsers() > 0)) {
            throw new AccountResourceException("Sign-up is disabled", AccountErrorType.SIGN_UP_DISABLED);
        }
    }

    private static AccountResourceException createIdentityAlreadyLinkedException() {
        return new AccountResourceException(
            "The identity is already linked to another account", AccountErrorType.IDENTITY_ALREADY_LINKED);
    }

    private static AccountResourceException createInvitationNotFoundException() {
        return new AccountResourceException(
            "No pending invitation was found for this key", AccountErrorType.USER_NOT_FOUND);
    }

    private void createTenantIfAbsent(User user) {
        if (tenantService.tenantIdsByUserEmailExist(user.getEmail())) {
            return;
        }

        user.setId(null);
        user.setVersion(null);

        callInNewTenant(() -> {
            userService.save(user);

            return user;
        });
    }

    private Optional<String> fetchSocialUserTenantId(SocialUserDTO socialUserDTO) {
        String email = socialUserDTO.verifiedEmail();

        List<String> tenantIds = tenantService.getTenantIdsByUserProvider(
            socialUserDTO.authProvider(), socialUserDTO.providerId());

        if (tenantIds.isEmpty() && email != null) {
            tenantIds = tenantService.getTenantIdsByUserEmail(email);

            if (tenantIds.isEmpty() && (tenantService.tenantIdsByUserEmailExist(email) ||
                tenantService.tenantIdsByUserLoginExist(email))) {

                throw new IllegalStateException("The email address only resembles the identifier of an existing user");
            }
        }

        if (tenantIds.size() > 1) {
            throw new IllegalStateException("The identity matches users in the tenants " + tenantIds);
        }

        return tenantIds.stream()
            .findFirst();
    }

    private TenantUserDTO findOrCreateSocialUser(SocialUserDTO socialUserDTO, boolean autoProvision) {
        User user = userService.findOrCreateSocialUser(
            socialUserDTO.verifiedEmail(), truncateName(socialUserDTO.firstName()),
            truncateName(socialUserDTO.lastName()), getStorableImageUrl(socialUserDTO, autoProvision),
            socialUserDTO.authProvider(), socialUserDTO.providerId(), autoProvision,
            AuthorityConstants.ADMIN, null);

        return new TenantUserDTO(user, TenantContext.getCurrentTenantId());
    }

    private @Nullable String getStorableImageUrl(SocialUserDTO socialUserDTO, boolean autoProvision) {
        String imageUrl = socialUserDTO.imageUrl();

        if (imageUrl == null || imageUrl.length() <= UserConstants.IMAGE_URL_MAX_LENGTH) {
            return imageUrl;
        }

        if (autoProvision) {
            return null;
        }

        return userService
            .fetchUserByAuthProviderAndProviderId(socialUserDTO.authProvider(), socialUserDTO.providerId())
            .or(() -> userService.fetchUserByEmail(socialUserDTO.verifiedEmail()))
            .map(User::getImageUrl)
            .orElse(null);
    }

    private SocialUserStatus getSocialUserStatus(SocialUserDTO socialUserDTO) {
        return userService.getSocialUserStatus(
            socialUserDTO.authProvider(), socialUserDTO.providerId(), socialUserDTO.verifiedEmail());
    }

    private boolean isLinkedInAnotherTenant(SocialUserDTO socialUserDTO, String tenantId) {
        return tenantService.isMultiTenantEnabled() &&
            tenantService.getTenantIdsByUserProvider(socialUserDTO.authProvider(), socialUserDTO.providerId())
                .stream()
                .anyMatch(linkedTenantId -> !linkedTenantId.equals(tenantId));
    }

    private TenantUserDTO registerSocialUser(SocialUserDTO socialUserDTO, boolean registration) {
        return switch (getSocialUserStatus(socialUserDTO)) {
            case EXISTING, UNLINKED -> findOrCreateSocialUser(socialUserDTO, false);
            case PENDING_REGISTRATION -> {
                checkOrganizationAbsent();

                yield findOrCreateSocialUser(socialUserDTO, false);
            }
            case NOT_FOUND -> {
                checkRegistrationRequested(registration);
                checkSignUpEnabled(false);
                checkOrganizationAbsent();

                yield findOrCreateSocialUser(socialUserDTO, true);
            }
        };
    }

    private TenantUserDTO registerTenantSocialUser(SocialUserDTO socialUserDTO) {
        return fetchSocialUserTenantId(socialUserDTO)
            .map(tenantId -> signInTenantSocialUser(socialUserDTO, tenantId))
            .orElseGet(() -> callInNewTenant(() -> findOrCreateSocialUser(socialUserDTO, true)));
    }

    private TenantUserDTO signInTenantSocialUser(SocialUserDTO socialUserDTO, boolean registration) {
        Optional<String> tenantIdOptional = fetchSocialUserTenantId(socialUserDTO);

        if (tenantIdOptional.isPresent()) {
            return signInTenantSocialUser(socialUserDTO, tenantIdOptional.get());
        }

        validateSocialRegistration(socialUserDTO, registration);

        return userRegistrationLock.callLocked(() -> registerTenantSocialUser(socialUserDTO));
    }

    private TenantUserDTO signInTenantSocialUser(SocialUserDTO socialUserDTO, String tenantId) {
        SocialUserStatus socialUserStatus = TenantContext.callWithTenantId(
            tenantId, () -> getSocialUserStatus(socialUserDTO));

        if (socialUserStatus == SocialUserStatus.UNLINKED) {
            throw new AccountResourceException(
                "The email address belongs to an account that is not linked to this provider",
                AccountErrorType.ACCOUNT_NOT_LINKED);
        }

        return TenantContext.callWithTenantId(tenantId, () -> findOrCreateSocialUser(socialUserDTO, false));
    }

    private static @Nullable String truncateName(@Nullable String name) {
        if (name == null || name.length() <= UserConstants.NAME_MAX_LENGTH) {
            return name;
        }

        int endIndex = UserConstants.NAME_MAX_LENGTH;

        if (Character.isHighSurrogate(name.charAt(endIndex - 1))) {
            endIndex--;
        }

        return name.substring(0, endIndex);
    }

    private void validateSocialRegistration(SocialUserDTO socialUserDTO, boolean registration) {
        String email = socialUserDTO.verifiedEmail();

        if (email == null) {
            throw new AccountResourceException(
                "The identity provider supplied no verified email address", AccountErrorType.EMAIL_NOT_VERIFIED);
        }

        boolean multiTenantEnabled = tenantService.isMultiTenantEnabled();

        checkRegistrationRequested(registration);
        checkSignUpEnabled(multiTenantEnabled);

        if (!multiTenantEnabled) {
            checkOrganizationAbsent();
        }

        if (email.length() > UserConstants.LOGIN_MAX_LENGTH) {
            throw new InvalidEmailException(email);
        }

        validateEmailDomain(email);
    }

    private void validateEmailDomain(String email) {
        if (!signUpWebhook.isEmailDomainValid(email)) {
            throw new InvalidEmailException(email);
        }
    }

    private void validateSignUp(AdminUserDTO userDTO) {
        boolean multiTenantEnabled = tenantService.isMultiTenantEnabled();

        checkSignUpEnabled(multiTenantEnabled);

        if (multiTenantEnabled) {
            if (tenantService.tenantIdsByUserLoginExist(userDTO.getLogin())) {
                throw new LoginAlreadyUsedException();
            }

            if (tenantService.tenantIdsByUserEmailExist(userDTO.getEmail())) {
                throw new EmailAlreadyUsedException();
            }
        } else {
            checkOrganizationAbsent();
        }
    }
}
