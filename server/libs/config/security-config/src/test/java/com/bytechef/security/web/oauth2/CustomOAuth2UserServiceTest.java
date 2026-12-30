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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withForbiddenRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestTemplate;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
class CustomOAuth2UserServiceTest {

    private static final String GITHUB_EMAILS_URL = "https://provider.example.com/user/emails";
    private static final String GITHUB_USER =
        "{\"id\": 1, \"login\": \"octocat\", \"name\": \"Some One\", \"email\": \"profile@example.com\"}";
    private static final String USER_INFO_URI = "https://provider.example.com/user";
    private static final String VERIFIED_EMAIL = "verified@example.com";

    private final UserService userService = mock(UserService.class);
    private final CustomOAuth2UserService customOAuth2UserService = new CustomOAuth2UserService(
        mock(AuthorityService.class), userService);

    private MockRestServiceServer emailsServer;
    private MockRestServiceServer userInfoServer;

    @BeforeEach
    void beforeEach() {
        RestTemplate userInfoRestTemplate = new RestTemplate();

        customOAuth2UserService.setRestOperations(userInfoRestTemplate);

        userInfoServer = MockRestServiceServer.createServer(userInfoRestTemplate);
        emailsServer = MockRestServiceServer.createServer(
            (RestTemplate) ReflectionTestUtils.getField(customOAuth2UserService, "restTemplate"));
    }

    @Test
    void testGitHubSignInUsesThePrimaryVerifiedEmailInsteadOfTheProfileEmail() {
        mockUserInfo(GITHUB_USER);
        mockGitHubEmails(
            withSuccess(
                "[{\"email\": \"other@example.com\", \"primary\": false, \"verified\": true}, " +
                    "{\"email\": \"" + VERIFIED_EMAIL + "\", \"primary\": true, \"verified\": true}]",
                MediaType.APPLICATION_JSON));
        mockSignIn(VERIFIED_EMAIL, "GITHUB", "1");

        OAuth2User oAuth2User = customOAuth2UserService.loadUser(createUserRequest("github", "id"));

        assertThat(oAuth2User.getName()).isEqualTo("someone");
        assertThat(oAuth2User.<String>getAttribute("email")).isEqualTo(VERIFIED_EMAIL);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "[]", "[{\"email\": \"unverified@example.com\", \"primary\": true, \"verified\": false}]",
        "[{\"email\": \"secondary@example.com\", \"primary\": false, \"verified\": true}]"
    })
    void testGitHubSignInWithoutAPrimaryVerifiedEmailIsRefusedForAnUnknownIdentity(String emails) {
        mockUserInfo(GITHUB_USER);
        mockGitHubEmails(withSuccess(emails, MediaType.APPLICATION_JSON));
        mockRefusal();

        assertThatThrownBy(() -> customOAuth2UserService.loadUser(createUserRequest("github", "id")))
            .isInstanceOf(OAuth2AuthenticationException.class);

        verifyNoEmailWasUsed();
    }

    @Test
    void testGitHubSignInOfALinkedUserWorksWhenTheEmailsCannotBeRead() {
        mockUserInfo(GITHUB_USER);
        mockGitHubEmails(withForbiddenRequest());
        mockSignIn(null, "GITHUB", "1");

        OAuth2User oAuth2User = customOAuth2UserService.loadUser(createUserRequest("github", "id"));

        assertThat(oAuth2User.getName()).isEqualTo("someone");
        assertThat(oAuth2User.getAttributes()).doesNotContainKey("email");
    }

    @Test
    void testGoogleSignInUsesAVerifiedEmail() {
        mockUserInfo("{\"sub\": \"subject\", \"email\": \"" + VERIFIED_EMAIL + "\", \"email_verified\": true}");
        mockSignIn(VERIFIED_EMAIL, "GOOGLE", "subject");

        OAuth2User oAuth2User = customOAuth2UserService.loadUser(createUserRequest("google", "sub"));

        assertThat(oAuth2User.getName()).isEqualTo("someone");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", ", \"email_verified\": false", ", \"email_verified\": null"
    })
    void testGoogleSignInDoesNotIdentifyAUserByAnUnverifiedEmail(String emailVerified) {
        mockUserInfo("{\"sub\": \"subject\", \"email\": \"" + VERIFIED_EMAIL + "\"" + emailVerified + "}");
        mockRefusal();

        assertThatThrownBy(() -> customOAuth2UserService.loadUser(createUserRequest("google", "sub")))
            .isInstanceOf(OAuth2AuthenticationException.class);

        verifyNoEmailWasUsed();
    }

    @Test
    void testRefusalOfAnEmailTheProviderCallsUnverifiedIsLogged(CapturedOutput capturedOutput) {
        mockUserInfo("{\"sub\": \"subject\", \"email\": \"" + VERIFIED_EMAIL + "\", \"email_verified\": false}");
        mockSignIn(null, "SSO-1", "subject");

        assertThatThrownBy(() -> customOAuth2UserService.loadUser(createUserRequest("sso-1", "sub")))
            .isInstanceOf(OAuth2AuthenticationException.class);

        assertThat(capturedOutput.getAll()).contains("WARN")
            .contains("SSO-1")
            .contains("email_verified")
            .doesNotContain(VERIFIED_EMAIL);

        verifyNoInteractions(userService);
    }

    private static OAuth2UserRequest createUserRequest(String registrationId, String userNameAttributeName) {
        ClientRegistration clientRegistration = ClientRegistration.withRegistrationId(registrationId)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .authorizationUri("https://provider.example.com/authorize")
            .clientId("client-id")
            .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
            .tokenUri("https://provider.example.com/token")
            .userInfoUri(USER_INFO_URI)
            .userNameAttributeName(userNameAttributeName)
            .build();

        Instant issuedAt = Instant.now();

        return new OAuth2UserRequest(
            clientRegistration,
            new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, "access-token", issuedAt, issuedAt.plusSeconds(60)));
    }

    private void mockGitHubEmails(ResponseCreator responseCreator) {
        emailsServer.expect(requestTo(GITHUB_EMAILS_URL))
            .andRespond(responseCreator);
    }

    private void mockRefusal() {
        when(
            userService.findOrCreateSocialUser(
                isNull(), any(), any(), any(), anyString(), anyString(), eq(false), any(), any()))
                    .thenThrow(new IllegalStateException("No verified email"));
    }

    private void mockSignIn(String email, String authProvider, String providerId) {
        User user = new User();

        user.setLogin("someone");

        when(
            userService.findOrCreateSocialUser(
                eq(email), any(), any(), any(), eq(authProvider), eq(providerId), eq(false), any(), any()))
                    .thenReturn(user);
    }

    private void mockUserInfo(String userInfo) {
        userInfoServer.expect(requestTo(USER_INFO_URI))
            .andRespond(withSuccess(userInfo, MediaType.APPLICATION_JSON));
    }

    private void verifyNoEmailWasUsed() {
        verify(userService, never()).findOrCreateSocialUser(
            anyString(), any(), any(), any(), any(), any(), anyBoolean(), any(), any());
    }
}
