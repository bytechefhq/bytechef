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
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.EmailAlreadyUsedException;
import com.bytechef.platform.user.exception.LoginAlreadyUsedException;
import com.bytechef.platform.user.exception.UserNotFoundException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.validator.PasswordValidator;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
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
    private final Lock signUpActivationLock = new ReentrantLock();
    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public UserRegistrationFacadeImpl(
        ApplicationProperties applicationProperties, MailService mailService, TenantService tenantService,
        UserService userService) {

        this.mailService = mailService;
        this.signUp = applicationProperties.getSignUp();
        this.tenantService = tenantService;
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
    public void registerUser(AdminUserDTO userDTO, String password) {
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
        User user = userService.fetchUserByEmail(email)
            .orElseThrow(UserNotFoundException::new);

        mailService.sendActivationEmail(user);
    }

    private Optional<User> activateUser(String key) {
        if (!tenantService.isMultiTenantEnabled()) {
            return userService.activateRegistration(key);
        }

        String tenantId = tenantService.getTenantIdByUserActivationKey(key);

        if (tenantId != null) {
            return TenantContext.callWithTenantId(tenantId, () -> userService.activateRegistration(key));
        }

        signUpActivationLock.lock();

        try {
            return userService.activateRegistration(key, this::createTenantIfAbsent);
        } finally {
            signUpActivationLock.unlock();
        }
    }

    private static AccountResourceException createInvitationNotFoundException() {
        return new AccountResourceException(
            "No pending invitation was found for this key", AccountErrorType.USER_NOT_FOUND);
    }

    private void createTenantIfAbsent(User user) {
        if (tenantService.tenantIdsByUserEmailExist(user.getEmail())) {
            return;
        }

        String tenantId = tenantService.createTenant();

        user.setId(null);

        try {
            TenantContext.runWithTenantId(tenantId, () -> userService.save(user));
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

    private void validateSignUp(AdminUserDTO userDTO) {
        boolean multiTenantEnabled = tenantService.isMultiTenantEnabled();

        if (!signUp.isEnabled() && (multiTenantEnabled || userService.countActiveUsers() > 0)) {
            throw new AccountResourceException("Sign-up is disabled", AccountErrorType.SIGN_UP_DISABLED);
        }

        if (multiTenantEnabled) {
            if (tenantService.tenantIdsByUserLoginExist(userDTO.getLogin())) {
                throw new LoginAlreadyUsedException();
            }

            if (tenantService.tenantIdsByUserEmailExist(userDTO.getEmail())) {
                throw new EmailAlreadyUsedException();
            }
        } else if (userService.countActiveUsers() > 0) {
            throw new AccountResourceException(
                "Organization already exists", AccountErrorType.ORGANIZATION_ALREADY_EXISTS);
        }
    }
}
