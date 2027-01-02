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

package com.bytechef.security.web.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.platform.security.web.config.OAuth2LoginCustomizer;
import com.bytechef.tenant.service.TenantService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.authentication.RememberMeServices;

/**
 * @author Ivica Cardic
 */
class SocialOAuth2LoginCustomizerTest {

    @Test
    void testSocialLoginIsSkippedWhenLoginDisabled() {
        new ApplicationContextRunner()
            .withPropertyValues(
                "bytechef.security.login.enabled=false", "bytechef.security.social-login.enabled=true",
                "bytechef.security.sso.enabled=false", "bytechef.tenant.mode=single")
            .withUserConfiguration(
                CustomOAuth2UserService.class, SocialOAuth2LoginCustomizer.class, SocialOidcUserService.class)
            .run(context -> assertThat(context)
                .hasNotFailed()
                .doesNotHaveBean(OAuth2LoginCustomizer.class));
    }

    @ParameterizedTest
    @CsvSource({
        "ce,single,false,true", "ce,single,true,true", "ee,multi,false,true", "ee,multi,true,false",
        "ee,single,false,true", "ee,single,true,false"
    })
    void testCompanySsoReplacesTheCustomizer(String edition, String tenantMode, boolean ssoEnabled, boolean active) {
        new ApplicationContextRunner()
            .withPropertyValues(
                "bytechef.edition=" + edition, "bytechef.security.social-login.enabled=true",
                "bytechef.security.sso.enabled=" + ssoEnabled, "bytechef.tenant.mode=" + tenantMode)
            .withBean(ClientRegistrationRepository.class, () -> mock(ClientRegistrationRepository.class))
            .withBean(CustomOAuth2UserService.class, () -> mock(CustomOAuth2UserService.class))
            .withBean(RememberMeServices.class, () -> mock(RememberMeServices.class))
            .withBean(SocialOidcUserService.class, () -> mock(SocialOidcUserService.class))
            .withBean(TenantService.class, () -> mock(TenantService.class))
            .withUserConfiguration(SocialOAuth2LoginCustomizer.class)
            .run(context -> assertThat(context.getBeansOfType(OAuth2LoginCustomizer.class)).hasSize(active ? 1 : 0));
    }
}
