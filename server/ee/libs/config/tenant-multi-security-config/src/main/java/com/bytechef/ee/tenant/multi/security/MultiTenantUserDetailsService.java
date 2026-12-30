/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.multi.security;

import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.util.UserIdentifierUtils;
import com.bytechef.security.web.authentication.LoginUserDetailsLoader;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.apache.commons.validator.routines.EmailValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/**
 * Authenticate a user from the database.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class MultiTenantUserDetailsService
    implements UserDetailsService, LoginUserDetailsLoader, ApplicationContextAware {

    private static final Logger log = LoggerFactory.getLogger(MultiTenantUserDetailsService.class);

    private ApplicationContext applicationContext;
    private final AuthorityService authorityService;
    private final TenantService tenantService;
    private UserService userService;

    @SuppressFBWarnings("EI")
    public MultiTenantUserDetailsService(AuthorityService authorityService, TenantService tenantService) {
        this.authorityService = authorityService;
        this.tenantService = tenantService;
    }

    @Override
    public UserDetails loadUserByLogin(String tenantId, String login) {
        return TenantContext.callWithTenantId(tenantId, () -> getUserService().fetchUserByLogin(login))
            .map(user -> createSpringSecurityUser(login, user, tenantId))
            .orElseThrow(() -> new UsernameNotFoundException("User " + login + " was not found in the database"));
    }

    @Override
    public UserDetails loadUserByUsername(final String login) {
        log.debug("Authenticating {}", login);

        EmailValidator emailValidator = EmailValidator.getInstance();

        if (emailValidator.isValid(login)) {
            String tenantId = getSingleTenantId(tenantService.getTenantIdsByUserEmail(login), login);

            return TenantContext.callWithTenantId(tenantId, () -> getUserService().fetchUserByEmail(login))
                .map(user -> createSpringSecurityUser(login, user, tenantId))
                .orElseThrow(() -> new UsernameNotFoundException(
                    "User with email " + login + " was not found in the database"));
        }

        String lowercaseLogin = login.toLowerCase(Locale.ENGLISH);

        String tenantId = getSingleTenantId(tenantService.getTenantIdsByUserLogin(login), lowercaseLogin);

        return TenantContext.callWithTenantId(tenantId, () -> getUserService().fetchUserByLogin(lowercaseLogin))
            .filter(user -> UserIdentifierUtils.isSame(user.getLogin(), login))
            .map(user -> createSpringSecurityUser(lowercaseLogin, user, tenantId))
            .orElseThrow(
                () -> new UsernameNotFoundException("User " + lowercaseLogin + " was not found in the database"));
    }

    private static String getSingleTenantId(List<String> tenantIds, String login) {
        if (tenantIds.isEmpty()) {
            throw new UsernameNotFoundException("User " + login + " was not found in the database");
        }

        if (tenantIds.size() > 1) {
            log.warn("Refusing the sign-in of {}: it matches users in {} tenants", login, tenantIds.size());

            throw new UsernameNotFoundException("User " + login + " matches users in more than one tenant");
        }

        return tenantIds.getFirst();
    }

    private TenantUser createSpringSecurityUser(String lowercaseLogin, User user, String tenantId) {
        boolean activated = TenantContext.callWithTenantId(
            tenantId, () -> getUserService().isUserActivated(user.getLogin()));

        if (!activated) {
            throw new UserNotActivatedException("User " + lowercaseLogin + " was not activated");
        }

        List<SimpleGrantedAuthority> grantedAuthorities = TenantContext.callWithTenantId(
            tenantId, () -> user.getAuthorityIds()
                .stream()
                .map(authorityService::fetchAuthority)
                .map(Optional::get)
                .map(Authority::getName)
                .map(SimpleGrantedAuthority::new)
                .toList());

        return new TenantUser(user.getLogin(), user.getPassword(), grantedAuthorities, tenantId);
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }

    private UserService getUserService() {
        if (userService == null) {
            userService = applicationContext.getBean(UserService.class);
        }

        return userService;
    }
}
