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

package com.bytechef.platform.user.web.graphql;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.facade.UserManagementFacade;
import com.bytechef.platform.user.facade.UserManagementFacade.UserWithAuthorities;
import com.bytechef.platform.user.facade.UserManagementFacade.UsersWithAuthorities;
import com.bytechef.platform.user.web.graphql.config.PlatformUserGraphQlConfigurationSharedMocks;
import com.bytechef.platform.user.web.graphql.config.PlatformUserGraphQlTestConfiguration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    PlatformUserGraphQlTestConfiguration.class,
    UserGraphQlController.class
})
@GraphQlTest(
    controllers = UserGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
@PlatformUserGraphQlConfigurationSharedMocks
public class UserGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @Autowired
    private UserManagementFacade userManagementFacade;

    @Test
    void testActivateUser() {
        this.graphQlTester
            .document("""
                mutation {
                    activateUser(login: "testuser")
                }
                """)
            .execute()
            .path("activateUser")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(userManagementFacade).activateUser("testuser");
    }

    @Test
    void testDeactivateUser() {
        this.graphQlTester
            .document("""
                mutation {
                    deactivateUser(login: "testuser")
                }
                """)
            .execute()
            .path("deactivateUser")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(userManagementFacade).deactivateUser("testuser");
    }

    @Test
    void testDeleteUser() {
        // Given
        doNothing().when(userManagementFacade)
            .deleteUser(anyString());

        // When & Then
        this.graphQlTester
            .document("""
                mutation {
                    deleteUser(login: "testuser")
                }
                """)
            .execute()
            .path("deleteUser")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(userManagementFacade).deleteUser("testuser");
    }

    @Test
    void testGetUser() {
        // Given
        Authority authority = createMockAuthority(1L, "ROLE_ADMIN");
        User mockUser = createMockUser(1L, "john", "john@example.com");

        mockUser.setAuthorities(Set.of(authority));

        when(userManagementFacade.fetchUser("john"))
            .thenReturn(Optional.of(new UserWithAuthorities(mockUser, List.of(authority))));

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    user(login: "john") {
                        id
                        login
                        email
                        authorities
                    }
                }
                """)
            .execute()
            .path("user.login")
            .entity(String.class)
            .isEqualTo("john")
            .path("user.email")
            .entity(String.class)
            .isEqualTo("john@example.com")
            .path("user.authorities")
            .entityList(String.class)
            .hasSize(1)
            .contains("ROLE_ADMIN");
    }

    @Test
    void testGetUserWithExternalId() {
        Authority authority = createMockAuthority(1L, "ROLE_USER");
        User mockUser = createMockUser(1L, "jane", "jane@example.com");

        mockUser.setAuthorities(Set.of(authority));
        mockUser.setExternalId("idp-jane-123");

        when(userManagementFacade.fetchUser("jane"))
            .thenReturn(Optional.of(new UserWithAuthorities(mockUser, List.of(authority))));

        this.graphQlTester
            .document("""
                query {
                    user(login: "jane") {
                        login
                        externalId
                    }
                }
                """)
            .execute()
            .path("user.login")
            .entity(String.class)
            .isEqualTo("jane")
            .path("user.externalId")
            .entity(String.class)
            .isEqualTo("idp-jane-123");
    }

    @Test
    void testGetUserNotFound() {
        // Given
        when(userManagementFacade.fetchUser("unknown")).thenReturn(Optional.empty());

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    user(login: "unknown") {
                        id
                        login
                    }
                }
                """)
            .execute()
            .path("user")
            .valueIsNull();
    }

    @Test
    void testGetUsers() {
        // Given
        Authority authority = createMockAuthority(1L, "ROLE_USER");
        User user1 = createMockUser(1L, "user1", "user1@example.com");
        User user2 = createMockUser(2L, "user2", "user2@example.com");

        user1.setAuthorities(Set.of(authority));
        user1.setExternalId("idp-user1");
        user2.setAuthorities(Set.of(authority));

        Page<User> userPage = new PageImpl<>(List.of(user1, user2), PageRequest.of(0, 20), 2);

        when(userManagementFacade.getUsers(null, null))
            .thenReturn(new UsersWithAuthorities(userPage, List.of(authority)));

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    users {
                        content {
                            id
                            login
                            email
                            externalId
                        }
                        totalElements
                        totalPages
                        number
                        size
                    }
                }
                """)
            .execute()
            .path("users.content")
            .entityList(Object.class)
            .hasSize(2)
            .path("users.content[0].login")
            .entity(String.class)
            .isEqualTo("user1")
            .path("users.content[0].externalId")
            .entity(String.class)
            .isEqualTo("idp-user1")
            .path("users.content[1].login")
            .entity(String.class)
            .isEqualTo("user2")
            .path("users.content[1].externalId")
            .valueIsNull()
            .path("users.totalElements")
            .entity(Integer.class)
            .isEqualTo(2)
            .path("users.totalPages")
            .entity(Integer.class)
            .isEqualTo(1)
            .path("users.number")
            .entity(Integer.class)
            .isEqualTo(0)
            .path("users.size")
            .entity(Integer.class)
            .isEqualTo(20);
    }

    @Test
    void testGetUsersWithPagination() {
        // Given
        Authority authority = createMockAuthority(1L, "ROLE_USER");
        User user1 = createMockUser(3L, "user3", "user3@example.com");

        user1.setAuthorities(Set.of(authority));

        Page<User> userPage = new PageImpl<>(List.of(user1), PageRequest.of(1, 10), 25);

        when(userManagementFacade.getUsers(1, 10))
            .thenReturn(new UsersWithAuthorities(userPage, List.of(authority)));

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    users(pageNumber: 1, pageSize: 10) {
                        content {
                            login
                        }
                        totalElements
                        totalPages
                        number
                        size
                    }
                }
                """)
            .execute()
            .path("users.content")
            .entityList(Object.class)
            .hasSize(1)
            .path("users.content[0].login")
            .entity(String.class)
            .isEqualTo("user3")
            .path("users.totalElements")
            .entity(Integer.class)
            .isEqualTo(25)
            .path("users.totalPages")
            .entity(Integer.class)
            .isEqualTo(3)
            .path("users.number")
            .entity(Integer.class)
            .isEqualTo(1)
            .path("users.size")
            .entity(Integer.class)
            .isEqualTo(10);

        verify(userManagementFacade).getUsers(1, 10);
    }

    @Test
    void testGetUsersTellsPendingUsersFromDeactivatedOnes() {
        User activeUser = createMockUser(1L, "active", "active@example.com");
        User pendingUser = createMockUser(2L, "pending", "pending@example.com");
        User deactivatedUser = createMockUser(3L, "deactivated", "deactivated@example.com");

        pendingUser.setActivated(false);
        pendingUser.setActivationKey("key");
        deactivatedUser.setActivated(false);

        Page<User> userPage = new PageImpl<>(
            List.of(activeUser, pendingUser, deactivatedUser), PageRequest.of(0, 20), 3);

        when(userManagementFacade.getUsers(null, null))
            .thenReturn(new UsersWithAuthorities(userPage, List.of()));

        this.graphQlTester
            .document("""
                query {
                    users {
                        content {
                            activated
                            activationPending
                        }
                    }
                }
                """)
            .execute()
            .path("users.content[*].activated")
            .entityList(Boolean.class)
            .containsExactly(true, false, false)
            .path("users.content[*].activationPending")
            .entityList(Boolean.class)
            .containsExactly(false, true, false);
    }

    @Test
    void testGetUsersEmpty() {
        // Given
        Authority authority = createMockAuthority(1L, "ROLE_USER");
        Page<User> emptyPage = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);

        when(userManagementFacade.getUsers(null, null))
            .thenReturn(new UsersWithAuthorities(emptyPage, List.of(authority)));

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    users {
                        content {
                            login
                        }
                        totalElements
                        totalPages
                    }
                }
                """)
            .execute()
            .path("users.content")
            .entityList(Object.class)
            .hasSize(0)
            .path("users.totalElements")
            .entity(Integer.class)
            .isEqualTo(0)
            .path("users.totalPages")
            .entity(Integer.class)
            .isEqualTo(0);
    }

    @Test
    void testInviteUser() {
        // Given
        doNothing().when(userManagementFacade)
            .inviteUser(anyString(), anyString());

        // When & Then
        this.graphQlTester
            .document("""
                mutation {
                    inviteUser(email: "newuser@example.com", role: "ROLE_USER")
                }
                """)
            .execute()
            .path("inviteUser")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(userManagementFacade).inviteUser("newuser@example.com", "ROLE_USER");
    }

    @Test
    void testUpdateUser() {
        // Given
        Authority adminAuthority = createMockAuthority(1L, "ROLE_ADMIN");
        Authority userAuthority = createMockAuthority(2L, "ROLE_USER");
        User mockUser = createMockUser(1L, "john", "john@example.com");

        mockUser.setAuthorities(Set.of(adminAuthority));

        when(userManagementFacade.updateUserRole("john", "ROLE_ADMIN"))
            .thenReturn(new UserWithAuthorities(mockUser, List.of(adminAuthority, userAuthority)));

        // When & Then
        this.graphQlTester
            .document("""
                mutation {
                    updateUser(login: "john", role: "ROLE_ADMIN") {
                        id
                        login
                        email
                    }
                }
                """)
            .execute()
            .path("updateUser.login")
            .entity(String.class)
            .isEqualTo("john")
            .path("updateUser.email")
            .entity(String.class)
            .isEqualTo("john@example.com");
    }

    private User createMockUser(Long id, String login, String email) {
        User user = new User();

        user.setId(id);
        user.setLogin(login);
        user.setEmail(email);
        user.setActivated(true);

        return user;
    }

    private Authority createMockAuthority(Long id, String name) {
        Authority authority = new Authority();

        authority.setId(id);
        authority.setName(name);

        return authority;
    }
}
