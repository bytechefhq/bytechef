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

package com.bytechef.security.web.authentication;

import com.bytechef.platform.security.web.authentication.TenantPrincipal;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnProperty(name = "bytechef.security.login.enabled", havingValue = "true", matchIfMissing = true)
public final class AccountAuthenticationProvider extends DaoAuthenticationProvider {

    private static final Logger log = LoggerFactory.getLogger(AccountAuthenticationProvider.class);

    private final ObjectProvider<UserService> userServiceProvider;

    public AccountAuthenticationProvider(
        PasswordEncoder passwordEncoder, UserDetailsService userDetailsService,
        ObjectProvider<UserService> userServiceProvider) {

        super(userDetailsService);

        this.userServiceProvider = userServiceProvider;

        setPasswordEncoder(passwordEncoder);
    }

    @Override
    protected void additionalAuthenticationChecks(
        UserDetails userDetails, UsernamePasswordAuthenticationToken authentication) throws AuthenticationException {

        if (authentication.getCredentials() == null) {
            super.additionalAuthenticationChecks(userDetails, authentication);

            return;
        }

        String login = userDetails.getUsername();
        String tenantId = getTenantId(userDetails);
        UserService userService = userServiceProvider.getObject();

        boolean attemptAllowed = callWithTenantId(tenantId, () -> userService.registerPasswordAttempt(login));

        BadCredentialsException badCredentialsException = checkPassword(userDetails, authentication);

        if (attemptAllowed && badCredentialsException == null) {
            callWithTenantId(tenantId, () -> {
                userService.resetPasswordAttempts(login);

                return true;
            });

            return;
        }

        boolean locked = callWithTenantId(tenantId, () -> userService.isPasswordLocked(login));

        if (locked && attemptAllowed) {
            log.warn("Password sign-in of user {} is locked after repeated wrong passwords", login);
        }

        if (!locked && badCredentialsException != null) {
            throw badCredentialsException;
        }

        throw new LockedException("Password sign-in is locked after repeated wrong passwords");
    }

    private static boolean callWithTenantId(@Nullable String tenantId, Callable<Boolean> callable) {
        try {
            return tenantId == null ? callable.call() : TenantContext.callWithTenantId(tenantId, callable);
        } catch (Exception exception) {
            log.error("Failed to read or update the password attempts", exception);

            throw new InternalAuthenticationServiceException(
                "Failed to read or update the password attempts", exception);
        }
    }

    private @Nullable BadCredentialsException checkPassword(
        UserDetails userDetails, UsernamePasswordAuthenticationToken authentication) {

        try {
            super.additionalAuthenticationChecks(userDetails, authentication);

            return null;
        } catch (BadCredentialsException badCredentialsException) {
            return badCredentialsException;
        }
    }

    private static @Nullable String getTenantId(UserDetails userDetails) {
        return userDetails instanceof TenantPrincipal tenantPrincipal ? tenantPrincipal.getTenantId() : null;
    }
}
