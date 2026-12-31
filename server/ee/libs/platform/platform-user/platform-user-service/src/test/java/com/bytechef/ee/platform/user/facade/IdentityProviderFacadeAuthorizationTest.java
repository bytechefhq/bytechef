/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.facade;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Pins the {@link PreAuthorize} annotations on {@link IdentityProviderFacadeImpl}. The guards were moved off
 * {@code IdentityProviderGraphQlController} onto the facade so they protect every caller of the facade, not just the
 * GraphQL entry point; this reflection test catches a refactor that silently drops one.
 *
 * <p>
 * In particular {@code getIdentityProvider} is guarded here even though the underlying
 * {@code IdentityProviderService.getIdentityProvider} must stay unguarded (it is called by the unauthenticated SSO
 * login flows) — the facade is the seam that keeps the admin-only read separate from the login-time read.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
class IdentityProviderFacadeAuthorizationTest {

    private static final String ADMIN_EXPRESSION = "hasAuthority(\"ROLE_ADMIN\")";

    @Test
    void testCreateRequiresAdmin() {
        assertAdminOnly("create");
    }

    @Test
    void testDeleteRequiresAdmin() {
        assertAdminOnly("delete");
    }

    @Test
    void testGenerateScimKeyRequiresAdmin() {
        assertAdminOnly("generateScimKey");
    }

    @Test
    void testGetIdentityProviderRequiresAdmin() {
        assertAdminOnly("getIdentityProvider");
    }

    @Test
    void testGetIdentityProvidersRequiresAdmin() {
        assertAdminOnly("getIdentityProviders");
    }

    @Test
    void testGetScimGroupsRequiresAdminAuthority() {
        assertAdminOnly("getScimGroups");
    }

    @Test
    void testRevokeScimKeyRequiresAdmin() {
        assertAdminOnly("revokeScimKey");
    }

    @Test
    void testUpdateRequiresAdmin() {
        assertAdminOnly("update");
    }

    private static void assertAdminOnly(String methodName) {
        PreAuthorize preAuthorize = findMethod(methodName).getAnnotation(PreAuthorize.class);

        assertThat(preAuthorize)
            .as(
                "Method '%s' must have @PreAuthorize(hasAuthority(\"ROLE_ADMIN\")); dropping it would silently let "
                    + "every authenticated user perform an admin-only operation.",
                methodName)
            .isNotNull();

        assertThat(preAuthorize.value())
            .as("Method '%s' @PreAuthorize expression must require ROLE_ADMIN", methodName)
            .isEqualTo(ADMIN_EXPRESSION);
    }

    private static Method findMethod(String methodName) {
        List<Method> matches = Arrays.stream(IdentityProviderFacadeImpl.class.getDeclaredMethods())
            .filter(method -> !method.isSynthetic())
            .filter(method -> method.getName()
                .equals(methodName))
            .toList();

        assertThat(matches)
            .as("Expected exactly one non-synthetic '%s' method on IdentityProviderFacadeImpl", methodName)
            .hasSize(1);

        return matches.get(0);
    }
}
