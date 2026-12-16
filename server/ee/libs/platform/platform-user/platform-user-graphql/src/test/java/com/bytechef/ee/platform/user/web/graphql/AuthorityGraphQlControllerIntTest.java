/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.web.graphql;

import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.user.facade.AuthorityFacade;
import com.bytechef.ee.platform.user.web.graphql.config.PlatformUserGraphQlConfigurationSharedMocks;
import com.bytechef.ee.platform.user.web.graphql.config.PlatformUserGraphQlTestConfiguration;
import com.bytechef.platform.user.domain.Authority;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    PlatformUserGraphQlTestConfiguration.class,
    AuthorityGraphQlController.class
})
@GraphQlTest(
    controllers = AuthorityGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
@PlatformUserGraphQlConfigurationSharedMocks
public class AuthorityGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @Autowired
    private AuthorityFacade authorityFacade;

    @Test
    void testGetAuthorities() {
        // Given
        Authority adminAuthority = createMockAuthority(1L, "ROLE_ADMIN");
        Authority userAuthority = createMockAuthority(2L, "ROLE_USER");

        when(authorityFacade.getAuthorities()).thenReturn(List.of(adminAuthority, userAuthority));

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    authorities
                }
                """)
            .execute()
            .path("authorities")
            .entityList(String.class)
            .hasSize(2)
            .contains("ROLE_ADMIN", "ROLE_USER");
    }

    @Test
    void testGetAuthoritiesEmpty() {
        // Given
        when(authorityFacade.getAuthorities()).thenReturn(List.of());

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    authorities
                }
                """)
            .execute()
            .path("authorities")
            .entityList(String.class)
            .hasSize(0);
    }

    private Authority createMockAuthority(Long id, String name) {
        Authority authority = new Authority();

        authority.setId(id);
        authority.setName(name);

        return authority;
    }
}
