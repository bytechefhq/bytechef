/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.ScimGroupSummary;
import com.bytechef.ee.platform.user.facade.IdentityProviderFacade;
import com.bytechef.ee.platform.user.web.graphql.config.PlatformUserGraphQlConfigurationSharedMocks;
import com.bytechef.ee.platform.user.web.graphql.config.PlatformUserGraphQlTestConfiguration;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import java.util.Locale;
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

    @Test
    void testGenerateAndRevokeIdentityProviderScimKey() {
        when(identityProviderFacade.generateScimKey(5L)).thenReturn("generated-key");

        graphQlTester
            .document("mutation { generateIdentityProviderScimKey(id: 5) }")
            .execute()
            .path("generateIdentityProviderScimKey")
            .entity(String.class)
            .isEqualTo("generated-key");

        graphQlTester
            .document("mutation { revokeIdentityProviderScimKey(id: 5) }")
            .execute()
            .path("revokeIdentityProviderScimKey")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(identityProviderFacade).revokeScimKey(5L);
    }

    @Test
    void testScimGroups() {
        when(identityProviderFacade.getScimGroups(5L)).thenReturn(List.of(new ScimGroupSummary(7L, "Marketing", 3)));

        graphQlTester
            .document("{ scimGroups(identityProviderId: 5) { id displayName memberCount } }")
            .execute()
            .path("scimGroups")
            .matchesJson("[{\"id\": \"7\", \"displayName\": \"Marketing\", \"memberCount\": 3}]");
    }

    @Test
    void testIdentityProviderTellsOnlyThatAScimKeyIsConfigured() {
        IdentityProvider identityProvider = mock(IdentityProvider.class);

        when(identityProvider.isScimKeyConfigured()).thenReturn(true);
        when(identityProvider.getDefaultAuthority()).thenReturn("ROLE_USER");
        when(identityProvider.getId()).thenReturn(5L);
        when(identityProvider.getName()).thenReturn("Example");
        when(identityProvider.getType()).thenReturn("OIDC");
        when(identityProviderFacade.getIdentityProvider(5L)).thenReturn(identityProvider);

        graphQlTester
            .document("{ identityProvider(id: 5) { scimKeyConfigured } }")
            .execute()
            .path("identityProvider.scimKeyConfigured")
            .entity(Boolean.class)
            .isEqualTo(true);

        graphQlTester
            .document("{ __type(name: \"IdentityProviderType\") { fields { name } } }")
            .execute()
            .path("__type.fields[*].name")
            .entityList(String.class)
            .satisfies(
                names -> assertThat(names).filteredOn(name -> name.toLowerCase(Locale.ROOT)
                    .contains("scim"))
                    .containsExactly("scimKeyConfigured"));
    }

    @Test
    void testRegistrationIdOfAnIdentityProviderNamesItsTenant() {
        IdentityProvider identityProvider = new IdentityProvider();

        identityProvider.setDefaultAuthority("ROLE_USER");
        identityProvider.setId(5L);
        identityProvider.setName("Example");
        identityProvider.setType("SAML");

        when(identityProviderFacade.getIdentityProvider(5L)).thenReturn(identityProvider);

        assertThat(fetchRegistrationId()).isEqualTo("saml-5");

        String registrationId = TenantContext.callWithTenantId("000001", this::fetchRegistrationId);

        assertThat(registrationId).isEqualTo("saml-000001-5");
    }

    private String fetchRegistrationId() {
        return graphQlTester
            .document("{ identityProvider(id: 5) { registrationId } }")
            .execute()
            .path("identityProvider.registrationId")
            .entity(String.class)
            .get();
    }
}
