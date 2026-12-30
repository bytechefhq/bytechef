/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.web.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.facade.IdentityProviderFacade;
import com.bytechef.ee.platform.user.web.graphql.config.PlatformUserGraphQlConfigurationSharedMocks;
import com.bytechef.ee.platform.user.web.graphql.config.PlatformUserGraphQlTestConfiguration;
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
    IdentityProviderGraphQlController.class
})
@GraphQlTest(
    controllers = IdentityProviderGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
@PlatformUserGraphQlConfigurationSharedMocks
class IdentityProviderGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @Autowired
    private IdentityProviderFacade identityProviderFacade;

    @Test
    void testCreateIdentityProviderAcceptsSamlWithoutAClientSecret() {
        when(identityProviderFacade.create(any())).thenAnswer(invocation -> {
            IdentityProvider identityProvider = invocation.getArgument(0);

            identityProvider.setId(5L);

            return identityProvider;
        });

        graphQlTester
            .document("""
                mutation {
                    createIdentityProvider(input: {
                        domains: ["example.com"], metadataUri: "https://idp.example.com/metadata", name: "Example",
                        type: "SAML"
                    }) {
                        id
                        type
                    }
                }
                """)
            .execute()
            .path("createIdentityProvider.id")
            .entity(String.class)
            .isEqualTo("5")
            .path("createIdentityProvider.type")
            .entity(String.class)
            .isEqualTo("SAML");

        verify(identityProviderFacade).create(
            argThat(identityProvider -> "https://idp.example.com/metadata".equals(identityProvider.getMetadataUri())));
    }
}
