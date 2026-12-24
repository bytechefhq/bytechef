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

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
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

    private final Lock signUpActivationLock = new ReentrantLock();
    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public UserRegistrationFacadeImpl(TenantService tenantService, UserService userService) {
        this.tenantService = tenantService;
        this.userService = userService;
    }

    @Override
    public Optional<User> activateRegistration(String key) {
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
}
