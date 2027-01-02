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
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCoordinator
public class UserAccountFacadeImpl implements UserAccountFacade {

    private final AuthorityService authorityService;
    private final PersistentTokenService persistentTokenService;
    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public UserAccountFacadeImpl(
        AuthorityService authorityService, PersistentTokenService persistentTokenService, TenantService tenantService,
        UserService userService) {

        this.authorityService = authorityService;
        this.persistentTokenService = persistentTokenService;
        this.tenantService = tenantService;
        this.userService = userService;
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

        List<User> similarEmailUsers = userService.getUsersBySimilarEmail(email);

        if (isEmailUsedByAnotherUser(similarEmailUsers, email, userLogin)) {
            throw new EmailAlreadyUsedException();
        }

        if (tenantService.isMultiTenantEnabled() && isEmailUsedInAnotherTenant(similarEmailUsers, email)) {
            throw new EmailAlreadyUsedException();
        }

        userService.update(
            userDTO.getFirstName(), userDTO.getLastName(), userDTO.getEmail(), userDTO.getLangKey(),
            userDTO.getImageUrl());

        return userService.getUser(Objects.requireNonNull(user.getId()));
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
