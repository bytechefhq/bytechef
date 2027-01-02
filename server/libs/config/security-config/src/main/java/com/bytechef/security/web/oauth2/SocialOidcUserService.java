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

import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.security.web.authentication.TenantUser;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Locale;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

/**
 * OIDC user service for social login (Google, GitHub, ...): signs an OIDC provider user in, or registers one that comes
 * from the Register page. External-IdP (SSO) provisioning that reads {@code IdentityProvider} records is an enterprise
 * capability and lives in the EE {@code CustomOidcUserService}.
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnProperty(prefix = "bytechef.security.social-login", name = "enabled", havingValue = "true")
@ConditionalOnProperty(name = "bytechef.security.login.enabled", havingValue = "true", matchIfMissing = true)
public class SocialOidcUserService extends OidcUserService {

    private final AuthorityService authorityService;
    private final UserRegistrationFacade userRegistrationFacade;

    @SuppressFBWarnings("EI")
    public SocialOidcUserService(AuthorityService authorityService, UserRegistrationFacade userRegistrationFacade) {
        this.authorityService = authorityService;
        this.userRegistrationFacade = userRegistrationFacade;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = super.loadUser(userRequest);

        if (oidcUser == null) {
            throw new OAuth2AuthenticationException("No user returned by OIDC provider");
        }

        String email = SocialUserResolver.getVerifiedEmail(oidcUser.getClaims());

        String registrationId = userRequest.getClientRegistration()
            .getRegistrationId();

        SocialUserDTO socialUserDTO = new SocialUserDTO(
            registrationId.toUpperCase(Locale.ROOT), oidcUser.getSubject(), email, oidcUser.getGivenName(),
            oidcUser.getFamilyName(), oidcUser.getPicture());

        TenantUser tenantUser = SocialUserResolver.resolveSocialUser(
            authorityService, userRegistrationFacade, socialUserDTO);

        return new SocialOidcUser(tenantUser, oidcUser, email != null);
    }
}
