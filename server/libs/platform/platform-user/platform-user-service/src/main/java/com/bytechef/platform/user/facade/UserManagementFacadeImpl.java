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
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.audit.UserAuditEvents;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.exception.LastAdministratorException;
import com.bytechef.platform.user.exception.SelfDeletionException;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.lang3.Strings;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
class UserManagementFacadeImpl implements UserManagementFacade {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private final AuthorityService authorityService;
    private final TenantService tenantService;
    private final UserInvitationFacade userInvitationFacade;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    UserManagementFacadeImpl(
        AuthorityService authorityService, TenantService tenantService, UserInvitationFacade userInvitationFacade,
        UserService userService) {

        this.authorityService = authorityService;
        this.tenantService = tenantService;
        this.userInvitationFacade = userInvitationFacade;
        this.userService = userService;
    }

    @Override
    @Audited(event = UserAuditEvents.USER_DELETED, data = {
        @AuditData(key = "login", value = "#login")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void deleteUser(String login) {
        User user = userService.getUser(login);

        if (Strings.CI.equals(user.getLogin(), SecurityUtils.getCurrentUserLogin())) {
            throw new SelfDeletionException();
        }

        requireOtherAdministrator(user, authorityService.getAuthorities());

        userService.delete(login);
    }

    @Override
    @Audited(event = UserAuditEvents.USER_INVITED, data = {
        @AuditData(key = "email", value = "#email"),
        @AuditData(key = "role", value = "#role")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void inviteUser(String email, String role) {
        if (tenantService.isMultiTenantEnabled() && tenantService.tenantIdsByUserEmailExist(email)) {
            throw new EmailAlreadyUsedException();
        }

        Optional<User> existingUser = userService.fetchUserByEmail(email);

        if (existingUser.isPresent()) {
            throw new EmailAlreadyUsedException();
        }

        userInvitationFacade.inviteUser(email, role);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Optional<UserWithAuthorities> fetchUser(String login) {
        List<Authority> authorities = authorityService.getAuthorities();

        return userService.fetchUserByLogin(login)
            .map(user -> new UserWithAuthorities(user, authorities));
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public UsersWithAuthorities getUsers(Integer pageNumber, Integer pageSize) {
        List<Authority> authorities = authorityService.getAuthorities();

        int page = pageNumber != null ? pageNumber : 0;
        int size = pageSize != null ? pageSize : DEFAULT_PAGE_SIZE;

        Page<User> usersPage = userService.getAllManagedUsers(PageRequest.of(page, size));

        return new UsersWithAuthorities(usersPage, authorities);
    }

    @Override
    @Audited(event = UserAuditEvents.USER_ROLE_UPDATED, data = {
        @AuditData(key = "login", value = "#login"),
        @AuditData(key = "role", value = "#role")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public UserWithAuthorities updateUserRole(String login, String role) {
        List<Authority> allAuthorities = authorityService.getAuthorities();
        Optional<User> userOptional = userService.fetchUserByLogin(login);

        if (userOptional.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        User user = userOptional.get();

        Authority authority = allAuthorities.stream()
            .filter(curAuthority -> Objects.equals(curAuthority.getName(), role))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role: " + role));

        if (!AuthorityConstants.ADMIN.equals(role)) {
            requireOtherAdministrator(user, allAuthorities);
        }

        user.setAuthorities(Set.of(authority));

        User updatedUser = userService.update(new AdminUserDTO(user, allAuthorities))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        return new UserWithAuthorities(updatedUser, allAuthorities);
    }

    /**
     * Only an administrator can manage users and delete the organization, so one always has to remain.
     */
    private void requireOtherAdministrator(User user, List<Authority> authorities) {
        List<Long> authorityIds = user.getAuthorityIds();

        boolean administrator = authorities.stream()
            .filter(authority -> AuthorityConstants.ADMIN.equals(authority.getName()))
            .anyMatch(authority -> authorityIds.contains(authority.getId()));

        if (administrator && !userService.existsOtherActivatedUser(user.getLogin(), AuthorityConstants.ADMIN)) {
            throw new LastAdministratorException();
        }
    }
}
