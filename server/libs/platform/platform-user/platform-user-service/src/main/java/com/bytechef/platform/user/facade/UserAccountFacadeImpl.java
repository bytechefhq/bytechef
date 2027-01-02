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

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.LinkedAccountDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.PersistentTokenService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.util.UserIdentifierUtils;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCoordinator
public class UserAccountFacadeImpl implements UserAccountFacade {

    private static final Logger log = LoggerFactory.getLogger(UserAccountFacadeImpl.class);

    private final AuthorityService authorityService;
    private final MailService mailService;
    private final PersistentTokenService persistentTokenService;
    private final ApplicationProperties.SignUp signUp;
    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public UserAccountFacadeImpl(
        ApplicationProperties applicationProperties, AuthorityService authorityService, MailService mailService,
        PersistentTokenService persistentTokenService, TenantService tenantService, UserService userService) {

        this.authorityService = authorityService;
        this.mailService = mailService;
        this.persistentTokenService = persistentTokenService;
        this.signUp = applicationProperties.getSignUp();
        this.tenantService = tenantService;
        this.userService = userService;
    }

    @Override
    public void cancelEmailChange() {
        userService.cancelEmailChange(Objects.requireNonNull(getCurrentUser().getId()));
    }

    @Override
    public User confirmEmailChange(String key) {
        User user = getStoredCurrentUser();

        if (user.getPendingEmail() != null) {
            checkEmailUnused(user.getPendingEmail(), user.getLogin());
        }

        return userService.confirmEmailChange(Objects.requireNonNull(user.getId()), key);
    }

    @Override
    public AdminUserDTO getAccount() {
        List<Authority> authorities = authorityService.getAuthorities();

        return new AdminUserDTO(getCurrentUser(), authorities);
    }

    @Override
    public LinkedAccountDTO getLinkedAccount() {
        User user = getCurrentUser();

        return new LinkedAccountDTO(
            user.getAuthProvider(), user.getProviderId(), user.getPassword() != null,
            user.getIdentityProviderId() != null);
    }

    @Override
    public List<PersistentToken> getSessions() {
        User user = userService.fetchUserByLogin(getCurrentUserLogin())
            .orElseThrow(UserAccountFacadeImpl::createUserNotFoundException);

        return persistentTokenService.getUserPersistentTokens(user.getId());
    }

    @Override
    public void invalidateSession(String series) {
        SecurityUtils.fetchCurrentUserLogin()
            .flatMap(userService::fetchUserByLogin)
            .ifPresent(user -> {
                List<PersistentToken> persistentTokens = persistentTokenService.getUserPersistentTokens(user.getId());

                boolean ownSession = persistentTokens.stream()
                    .anyMatch(persistentToken -> Objects.equals(persistentToken.getSeries(), series));

                if (ownSession) {
                    persistentTokenService.delete(series);
                }
            });
    }

    @Override
    public void resendEmailChange() {
        User user = getStoredCurrentUser();

        String pendingEmail = user.getPendingEmail();

        if (pendingEmail == null) {
            throw new AccountResourceException(
                "No pending email change was found", AccountErrorType.EMAIL_CHANGE_NOT_FOUND);
        }

        checkEmailUnused(pendingEmail, user.getLogin());

        sendEmailChangeConfirmationEmail(user);

        userService.renewEmailChange(Objects.requireNonNull(user.getId()), user.getPendingEmailKey());
    }

    @Override
    public void unlinkProvider(String provider) {
        User user = getCurrentUser();

        if (!provider.equals(user.getAuthProvider())) {
            throw new AccountResourceException(
                "Provider does not match the user's current auth provider",
                AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED);
        }

        if (!UserConstants.SOCIAL_AUTH_PROVIDERS.contains(provider)) {
            throw new AccountResourceException(
                "Only Google and GitHub can be unlinked", AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED);
        }

        if (user.getIdentityProviderId() != null) {
            throw new AccountResourceException(
                "The account is managed by the identity provider", AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED);
        }

        if (user.getPassword() == null) {
            throw new AccountResourceException(
                "Cannot unlink provider without a password set", AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED);
        }

        userService.unlinkProvider(user.getLogin());
    }

    @Override
    public User updateAccount(AdminUserDTO userDTO) {
        String userLogin = getCurrentUserLogin();

        User user = userService.fetchUserByLogin(userLogin)
            .orElseThrow(UserAccountFacadeImpl::createUserNotFoundException);

        String email = userDTO.getEmail();

        if (user.getIdentityProviderId() != null && !UserIdentifierUtils.isSame(email, user.getEmail())) {
            throw new AccountResourceException(
                "The email is managed by the identity provider", AccountErrorType.EMAIL_MANAGED_BY_IDENTITY_PROVIDER);
        }

        checkEmailUnused(email, userLogin);

        long userId = Objects.requireNonNull(user.getId());

        boolean confirmationRequired = signUp.isActivationRequired() && email != null &&
            !UserIdentifierUtils.isSame(email, user.getEmail());

        if (!confirmationRequired) {
            userService.update(
                userDTO.getFirstName(), userDTO.getLastName(), email, userDTO.getLangKey(), userDTO.getImageUrl());

            return userService.getUser(userId);
        }

        User changedUser = userService.requestEmailChange(
            userId, userDTO.getFirstName(), userDTO.getLastName(), email, userDTO.getLangKey(),
            userDTO.getImageUrl());

        try {
            sendEmailChangeConfirmationEmail(changedUser);
        } catch (AccountResourceException accountResourceException) {
            userService.cancelEmailChange(userId, changedUser.getPendingEmailKey());

            throw accountResourceException;
        }

        mailService.sendEmailChangeNoticeEmail(changedUser);

        return changedUser;
    }

    private void checkEmailUnused(@Nullable String email, String userLogin) {
        List<User> similarEmailUsers = userService.getUsersBySimilarEmail(email);

        if (isEmailUsedByAnotherUser(similarEmailUsers, email, userLogin)) {
            throw new EmailAlreadyUsedException();
        }

        if (tenantService.isMultiTenantEnabled() && isEmailUsedInAnotherTenant(similarEmailUsers, email)) {
            throw new EmailAlreadyUsedException();
        }
    }

    private static AccountResourceException createUserNotFoundException() {
        return new AccountResourceException("User could not be found", AccountErrorType.USER_NOT_FOUND);
    }

    private User getCurrentUser() {
        return userService.fetchCurrentUser()
            .orElseThrow(UserAccountFacadeImpl::createUserNotFoundException);
    }

    private static String getCurrentUserLogin() {
        return SecurityUtils.fetchCurrentUserLogin()
            .orElseThrow(() -> new AccountResourceException(
                "Current user login not found", AccountErrorType.USER_NOT_FOUND));
    }

    private User getStoredCurrentUser() {
        return userService.getUser(Objects.requireNonNull(getCurrentUser().getId()));
    }

    private void sendEmailChangeConfirmationEmail(User user) {
        try {
            mailService.sendEmailChangeConfirmationEmail(user);
        } catch (MailException mailException) {
            log.error("Email change confirmation could not be sent", mailException);

            throw new AccountResourceException(
                "The email with the confirmation link could not be sent",
                AccountErrorType.EMAIL_CHANGE_MAIL_NOT_SENT);
        }
    }

    private static boolean isEmailUsedByAnotherUser(List<User> similarEmailUsers, String email, String userLogin) {
        boolean emailUnchanged = similarEmailUsers.stream()
            .filter(user -> UserIdentifierUtils.isSame(user.getLogin(), userLogin))
            .anyMatch(user -> UserIdentifierUtils.isSame(user.getEmail(), email));

        if (emailUnchanged) {
            return false;
        }

        return similarEmailUsers.stream()
            .anyMatch(user -> !UserIdentifierUtils.isSame(user.getLogin(), userLogin));
    }

    private boolean isEmailUsedInAnotherTenant(List<User> similarEmailUsers, String email) {
        if (similarEmailUsers.isEmpty()) {
            return tenantService.tenantIdsByUserEmailExist(email);
        }

        boolean emailUnchanged = similarEmailUsers.stream()
            .anyMatch(user -> UserIdentifierUtils.isSame(user.getEmail(), email));

        if (emailUnchanged) {
            return false;
        }

        String currentTenantId = TenantContext.getCurrentTenantId();

        return tenantService.getTenantIdsBySimilarUserEmail(email)
            .stream()
            .anyMatch(tenantId -> !tenantId.equals(currentTenantId));
    }
}
