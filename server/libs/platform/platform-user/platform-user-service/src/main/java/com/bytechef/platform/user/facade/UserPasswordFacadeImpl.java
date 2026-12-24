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
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.validator.PasswordValidator;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCoordinator
public class UserPasswordFacadeImpl implements UserPasswordFacade {

    private static final Logger log = LoggerFactory.getLogger(UserPasswordFacadeImpl.class);

    private final MailService mailService;
    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public UserPasswordFacadeImpl(MailService mailService, TenantService tenantService, UserService userService) {
        this.mailService = mailService;
        this.tenantService = tenantService;
        this.userService = userService;
    }

    @Override
    public void changePassword(String currentPassword, String newPassword) {
        PasswordValidator.validate(newPassword);

        userService.changePassword(currentPassword, newPassword);
    }

    @Override
    public void completePasswordReset(String key, String newPassword) {
        PasswordValidator.validate(newPassword);

        Optional<User> userOptional;

        if (tenantService.isMultiTenantEnabled()) {
            String tenantId = tenantService.getTenantIdByUserResetKey(key);

            if (tenantId == null) {
                throw createResetKeyNotFoundException();
            }

            userOptional = TenantContext.callWithTenantId(
                tenantId, () -> userService.completePasswordReset(newPassword, key));
        } else {
            userOptional = userService.completePasswordReset(newPassword, key);
        }

        if (userOptional.isEmpty()) {
            throw createResetKeyNotFoundException();
        }
    }

    @Override
    public void requestPasswordReset(String email) {
        Optional<User> userOptional;

        if (tenantService.isMultiTenantEnabled()) {
            List<String> tenantIds = tenantService.getTenantIdsByUserEmail(email);

            userOptional = tenantIds.stream()
                .findFirst()
                .flatMap(tenantId -> TenantContext.callWithTenantId(
                    tenantId, () -> userService.requestPasswordReset(email)));
        } else {
            userOptional = userService.requestPasswordReset(email);
        }

        if (userOptional.isPresent()) {
            mailService.sendPasswordResetMail(userOptional.get());
        } else {
            log.warn("Password reset requested for non existing mail");
        }
    }

    private static AccountResourceException createResetKeyNotFoundException() {
        return new AccountResourceException("No user was found for this reset key", AccountErrorType.USER_NOT_FOUND);
    }
}
