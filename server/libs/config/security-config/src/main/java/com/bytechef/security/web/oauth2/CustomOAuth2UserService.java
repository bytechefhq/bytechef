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

import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * Custom OAuth2UserService that integrates OAuth2 provider users with the internal ByteChef user model. On each OAuth2
 * login, this service finds or creates the corresponding internal user and returns a {@link CustomOAuth2User} whose
 * {@code getName()} returns the internal login — required for remember-me compatibility.
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnExpression("${bytechef.security.login.enabled:true} and (${bytechef.security.social-login.enabled} or ${bytechef.security.sso.enabled})")
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private static final Logger log = LoggerFactory.getLogger(CustomOAuth2UserService.class);

    private static final String GITHUB_EMAILS_PATH = "/emails";
    private static final Set<String> SOCIAL_REGISTRATION_IDS = Set.of("GITHUB", "GOOGLE");

    private final AuthorityService authorityService;
    private final RestTemplate restTemplate;
    private final UserRegistrationFacade userRegistrationFacade;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public CustomOAuth2UserService(
        AuthorityService authorityService, UserRegistrationFacade userRegistrationFacade, UserService userService) {

        this.authorityService = authorityService;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();

        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));

        this.restTemplate = new RestTemplate(requestFactory);
        this.userRegistrationFacade = userRegistrationFacade;
        this.userService = userService;
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(userRequest);

        String registrationId = userRequest.getClientRegistration()
            .getRegistrationId()
            .toUpperCase(Locale.ROOT);

        if (oAuth2User == null) {
            throw new OAuth2AuthenticationException("No user returned by OAuth2 provider " + registrationId);
        }

        Map<String, Object> attributes = new LinkedHashMap<>(oAuth2User.getAttributes());

        String email;
        boolean emailUnavailable = false;

        try {
            email = extractEmail(registrationId, attributes, userRequest);
        } catch (RestClientException restClientException) {
            log.warn("Failed to retrieve email from GitHub", restClientException);

            email = null;
            emailUnavailable = true;
        }

        String firstName = extractFirstName(registrationId, attributes);
        String lastName = extractLastName(registrationId, attributes);
        String imageUrl = extractImageUrl(registrationId, attributes);
        String providerId = extractProviderId(registrationId, attributes);

        if (email == null) {
            attributes.remove("email");
        } else {
            attributes.put("email", email);
        }

        if (SOCIAL_REGISTRATION_IDS.contains(registrationId)) {
            try {
                TenantUser tenantUser = SocialUserResolver.resolveSocialUser(
                    authorityService, userRegistrationFacade,
                    new SocialUserDTO(registrationId, providerId, email, firstName, lastName, imageUrl));

                return new SocialOAuth2User(tenantUser, attributes);
            } catch (OAuth2AuthenticationException oAuth2AuthenticationException) {
                if (emailUnavailable && isEmailMissing(oAuth2AuthenticationException)) {
                    throw new OAuth2AuthenticationException(
                        new OAuth2Error(SocialLoginErrorCode.EMAIL_UNAVAILABLE.getCode()),
                        "The email address could not be retrieved",
                        oAuth2AuthenticationException);
                }

                throw oAuth2AuthenticationException;
            }
        }

        User user;

        try {
            user = SocialUserResolver.resolveInvitedUser(
                userService, email, firstName, lastName, imageUrl, registrationId, providerId);
        } catch (OAuth2AuthenticationException oAuth2AuthenticationException) {
            SocialUserResolver.logRefusedUnverifiedEmail(registrationId, attributes);

            throw oAuth2AuthenticationException;
        }

        List<SimpleGrantedAuthority> grantedAuthorities = user.getAuthorityIds()
            .stream()
            .map(authorityId -> authorityService.fetchAuthority(authorityId)
                .orElseThrow(() -> new OAuth2AuthenticationException(
                    "Unknown authority id " + authorityId + " for user " + user.getLogin())))
            .map(Authority::getName)
            .map(SimpleGrantedAuthority::new)
            .toList();

        return new CustomOAuth2User(user.getLogin(), grantedAuthorities, attributes);
    }

    private @Nullable String extractEmail(
        String registrationId, Map<String, Object> attributes, OAuth2UserRequest userRequest) {

        if ("GOOGLE".equals(registrationId)) {
            return SocialUserResolver.getVerifiedEmail(attributes);
        }

        if ("GITHUB".equals(registrationId)) {
            return fetchGitHubPrimaryEmail(userRequest);
        }

        SocialUserResolver.refuseUnverifiedEmail(registrationId, attributes);

        return SocialUserResolver.getEmailUnlessUnverified(attributes);
    }

    private String extractFirstName(String registrationId, Map<String, Object> attributes) {
        if ("GOOGLE".equals(registrationId)) {
            return (String) attributes.get("given_name");
        }

        if ("GITHUB".equals(registrationId)) {
            String name = (String) attributes.get("name");

            if (name != null && name.contains(" ")) {
                return name.substring(0, name.indexOf(' '));
            }

            return name;
        }

        return (String) attributes.get("given_name");
    }

    private String extractImageUrl(String registrationId, Map<String, Object> attributes) {
        if ("GOOGLE".equals(registrationId)) {
            return (String) attributes.get("picture");
        }

        if ("GITHUB".equals(registrationId)) {
            return (String) attributes.get("avatar_url");
        }

        return (String) attributes.get("picture");
    }

    private String extractLastName(String registrationId, Map<String, Object> attributes) {
        if ("GOOGLE".equals(registrationId)) {
            return (String) attributes.get("family_name");
        }

        if ("GITHUB".equals(registrationId)) {
            String name = (String) attributes.get("name");

            if (name != null && name.contains(" ")) {
                return name.substring(name.indexOf(' ') + 1);
            }

            return null;
        }

        return (String) attributes.get("family_name");
    }

    private String extractProviderId(String registrationId, Map<String, Object> attributes) {
        if ("GOOGLE".equals(registrationId)) {
            return (String) attributes.get("sub");
        }

        if ("GITHUB".equals(registrationId)) {
            Object githubId = attributes.get("id");

            return githubId != null ? githubId.toString() : null;
        }

        return (String) attributes.get("sub");
    }

    private @Nullable String fetchGitHubPrimaryEmail(OAuth2UserRequest userRequest) {
        String accessToken = userRequest.getAccessToken()
            .getTokenValue();

        ClientRegistration.ProviderDetails providerDetails = userRequest.getClientRegistration()
            .getProviderDetails();

        ClientRegistration.ProviderDetails.UserInfoEndpoint userInfoEndpoint = providerDetails.getUserInfoEndpoint();

        HttpHeaders headers = new HttpHeaders();

        headers.setBearerAuth(accessToken);

        ResponseEntity<List<Map<String, Object>>> response = restTemplate.exchange(
            userInfoEndpoint.getUri() + GITHUB_EMAILS_PATH, HttpMethod.GET, new HttpEntity<>(headers),
            new ParameterizedTypeReference<>() {});

        List<Map<String, Object>> emails = response.getBody();

        if (emails == null) {
            return null;
        }

        for (Map<String, Object> emailEntry : emails) {
            Boolean primary = (Boolean) emailEntry.get("primary");
            Boolean verified = (Boolean) emailEntry.get("verified");

            if (Boolean.TRUE.equals(primary) && Boolean.TRUE.equals(verified)) {
                return (String) emailEntry.get("email");
            }
        }

        return null;
    }

    private static boolean isEmailMissing(OAuth2AuthenticationException oAuth2AuthenticationException) {
        OAuth2Error oAuth2Error = oAuth2AuthenticationException.getError();

        return Objects.equals(oAuth2Error.getErrorCode(), SocialLoginErrorCode.EMAIL_NOT_VERIFIED.getCode());
    }
}
