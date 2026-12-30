/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SsoRegistrationTest {

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @ParameterizedTest
    @CsvSource({
        "sso-5,false,public,SSO-5,/oauth2/authorization/sso-5",
        "saml-5,true,public,SAML-5,/saml2/authenticate/saml-5",
        "sso-000001-5,false,000001,SSO-5,/oauth2/authorization/sso-000001-5",
        "saml-000001-5,true,000001,SAML-5,/saml2/authenticate/saml-000001-5",
        "sso-acme-eu_1-5,false,acme-eu_1,SSO-5,/oauth2/authorization/sso-acme-eu_1-5"
    })
    void testRegistrationIdIsReadBack(
        String registrationId, boolean saml, String tenantId, String authProvider, String signInPath) {

        SsoRegistration ssoRegistration = new SsoRegistration(saml, tenantId, 5);

        assertThat(ssoRegistration.getAuthProvider()).isEqualTo(authProvider);
        assertThat(ssoRegistration.getRegistrationId()).isEqualTo(registrationId);
        assertThat(ssoRegistration.getSignInPath()).isEqualTo(signInPath);
        assertThat(SsoRegistration.parse(registrationId)).contains(ssoRegistration);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", "5", "google", "sso-", "saml-", "sso-x", "sso--5", "sso-05", "sso-+5", "sso-5-", "sso-public-5",
        "sso-000001-", "sso-000001-05", "sso-000001-x", "sso-000001;-5", "sso-0000 01-5", "SSO-5",
        "sso-9223372036854775808"
    })
    void testAnotherValueIsNoRegistration(String registrationId) {
        assertThat(SsoRegistration.parse(registrationId)).isEmpty();
    }

    @Test
    void testRegistrationOfAnIdentityProviderCarriesTheCurrentTenant() {
        IdentityProvider identityProvider = new IdentityProvider();

        identityProvider.setId(5L);
        identityProvider.setType("SAML");

        assertThat(SsoRegistration.of(identityProvider)).isEqualTo(new SsoRegistration(true, "public", 5));

        TenantContext.setCurrentTenantId("000001");

        identityProvider.setType("OIDC");

        assertThat(SsoRegistration.of(identityProvider)).isEqualTo(new SsoRegistration(false, "000001", 5));
    }
}
