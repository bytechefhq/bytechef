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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.facade.AppSharingFacade;
import com.bytechef.ee.automation.configuration.facade.WorkspaceUserFacade;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class AppSignInIntTest extends AbstractAppSignInIntTest {

    @Autowired
    private AppSharingFacade appSharingFacade;

    @Autowired
    private WorkspaceUserFacade workspaceUserFacade;

    @Test
    void testMemberWithAppUseSignsInToAnInstanceThatRequiresSignIn() throws Exception {
        User owner = createUser("owner", AuthorityConstants.ADMIN, WorkspaceRole.ADMIN);
        User member = createUser("member", AuthorityConstants.USER, WorkspaceRole.VIEWER);

        AppInstance appInstance = insertAppInstanceWithUrl(owner, ResourceVisibility.WORKSPACE)
            .appInstance();

        try (HttpClient httpClient = createHttpClient()) {
            String location = authorize(httpClient, login(httpClient, member), appInstance);

            assertThat(location).startsWith(appInstance.getUrl() + "/auth/callback?");
            assertThat(extractQueryParameter(location, "code")).isNotBlank();
            assertThat(extractQueryParameter(location, "state")).isEqualTo(CLIENT_STATE);
        }
    }

    @Test
    void testUserWithoutAppUseGetsAccessDenied() throws Exception {
        User owner = createUser("owner", AuthorityConstants.ADMIN, WorkspaceRole.ADMIN);
        User outsider = createUser("outsider", AuthorityConstants.USER, null);

        AppInstance appInstance = insertAppInstanceWithUrl(owner, ResourceVisibility.WORKSPACE)
            .appInstance();

        try (HttpClient httpClient = createHttpClient()) {
            assertAccessDenied(authorize(httpClient, login(httpClient, outsider), appInstance), appInstance);
        }
    }

    @Test
    void testUserOfPrivateInstanceWithoutGrantGetsAccessDenied() throws Exception {
        User owner = createUser("owner", AuthorityConstants.ADMIN, WorkspaceRole.ADMIN);
        User member = createUser("member", AuthorityConstants.USER, WorkspaceRole.VIEWER);

        AppInstance appInstance = insertAppInstanceWithUrl(owner, ResourceVisibility.PRIVATE)
            .appInstance();

        try (HttpClient httpClient = createHttpClient()) {
            assertAccessDenied(authorize(httpClient, login(httpClient, member), appInstance), appInstance);
        }
    }

    @Test
    void testSignedInMemberLosesMeWhenAccessIsWithdrawnAndWhenRemoved() throws Exception {
        User owner = createUser("owner", AuthorityConstants.ADMIN, WorkspaceRole.ADMIN);
        User member = createUser("member", AuthorityConstants.USER, WorkspaceRole.VIEWER);

        CreatedAppInstance createdAppInstance = insertAppInstanceWithUrl(owner, ResourceVisibility.WORKSPACE);

        AppInstance appInstance = createdAppInstance.appInstance();

        try (HttpClient httpClient = createHttpClient()) {
            String location = authorize(httpClient, login(httpClient, member), appInstance);

            String accessToken = exchangeCode(
                httpClient, appInstance, Objects.requireNonNull(extractQueryParameter(location, "code")));

            HttpResponse<String> withoutTokenResponse = getMe(httpClient, createdAppInstance.secretKey(), null);

            assertThat(withoutTokenResponse.statusCode()).isEqualTo(401);
            assertThat(withoutTokenResponse.body()).contains("APP_USER_REQUIRED");

            HttpResponse<String> meResponse = getMe(httpClient, createdAppInstance.secretKey(), accessToken);

            assertThat(meResponse.statusCode())
                .as(meResponse.body())
                .isEqualTo(200);
            assertThat(meResponse.body()).contains("\"login\":\"" + member.getLogin() + "\"");
            assertThat(meResponse.body()).contains("APP_USE");

            authenticateAsTenantAdmin(owner.getLogin());

            try {
                appSharingFacade.setAppInstanceVisibility(
                    Workspace.DEFAULT_WORKSPACE_ID, Objects.requireNonNull(appInstance.getId()),
                    ResourceVisibility.PRIVATE);
            } finally {
                SecurityContextHolder.clearContext();
            }

            HttpResponse<String> privateResponse = getMe(httpClient, createdAppInstance.secretKey(), accessToken);

            assertThat(privateResponse.statusCode())
                .as(privateResponse.body())
                .isEqualTo(403);
            assertThat(privateResponse.body()).contains("APP_USER_FORBIDDEN");

            authenticateAsTenantAdmin(owner.getLogin());

            try {
                workspaceUserFacade.removeWorkspaceUser(
                    Objects.requireNonNull(member.getId()), Workspace.DEFAULT_WORKSPACE_ID);
            } finally {
                SecurityContextHolder.clearContext();
            }

            HttpResponse<String> removedResponse = getMe(httpClient, createdAppInstance.secretKey(), accessToken);

            assertThat(removedResponse.statusCode())
                .as(removedResponse.body())
                .isEqualTo(401);
            assertThat(removedResponse.body()).contains("APP_USER_TOKEN_INVALID");
        }
    }

    @Test
    void testMemberWaitingForTheTwoFactorCodeIsRefused() throws Exception {
        User owner = createUser("owner", AuthorityConstants.ADMIN, WorkspaceRole.ADMIN);
        User member = createUser("member", AuthorityConstants.USER, WorkspaceRole.VIEWER);

        enableTwoFactorAuthentication(member);

        AppInstance appInstance = insertAppInstanceWithUrl(owner, ResourceVisibility.WORKSPACE)
            .appInstance();

        try (HttpClient httpClient = createHttpClient()) {
            HttpResponse<String> authorizeResponse = sendAuthorizeRequest(
                httpClient, login(httpClient, member, 202), appInstance);

            assertThat(authorizeResponse.statusCode()).isEqualTo(403);
            assertThat(authorizeResponse.headers()
                .firstValue("Location")).isEmpty();
        }
    }

    private void assertAccessDenied(String location, AppInstance appInstance) {
        assertThat(location).startsWith(appInstance.getUrl() + "/auth/callback?");
        assertThat(extractQueryParameter(location, "error")).isEqualTo("access_denied");
        assertThat(location).doesNotContain("code=");
    }

    private HttpResponse<String> getMe(HttpClient httpClient, String secretKey, @Nullable String userToken)
        throws Exception {

        HttpRequest.Builder meRequestBuilder = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl() + "/api/app/v1/me"))
            .header("Authorization", "Bearer " + secretKey)
            .GET();

        if (userToken != null) {
            meRequestBuilder.header(USER_TOKEN_HEADER, userToken);
        }

        return httpClient.send(meRequestBuilder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
