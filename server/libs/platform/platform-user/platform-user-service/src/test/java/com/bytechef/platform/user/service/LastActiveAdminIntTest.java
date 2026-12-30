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

package com.bytechef.platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.config.UserIntTestConfiguration;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.exception.LastActiveAdminException;
import com.bytechef.platform.user.facade.UserManagementFacade;
import com.bytechef.platform.user.repository.AuthorityRepository;
import com.bytechef.platform.user.repository.PersistentTokenRepository;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class LastActiveAdminIntTest {

    abstract static class LastActiveAdmin {

        @Autowired
        private AuthorityRepository authorityRepository;

        @Autowired
        private CacheManager cacheManager;

        @Autowired
        private PersistentTokenRepository persistentTokenRepository;

        @Autowired
        private UserManagementFacade userManagementFacade;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private UserService userService;

        private User firstAdmin;

        @BeforeEach
        void beforeEach() {
            for (String cacheName : cacheManager.getCacheNames()) {
                Cache cache = Objects.requireNonNull(cacheManager.getCache(cacheName));

                cache.clear();
            }

            persistentTokenRepository.deleteAll();
            userRepository.deleteAll();

            firstAdmin = saveUser("first", true, AuthorityConstants.ADMIN);

            authenticate();
        }

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();
        }

        @ParameterizedTest
        @EnumSource
        void testTheLastActiveAdminIsKept(UserChange userChange) {
            saveUser("inactive", false, AuthorityConstants.ADMIN);
            saveUser("member", true, AuthorityConstants.USER);

            PersistentToken persistentToken = saveToken(firstAdmin);

            assertThatThrownBy(() -> change(userChange, "first"))
                .isInstanceOf(LastActiveAdminException.class);

            assertThat(getActiveAdminLogins()).containsExactly("first");
            assertThat(persistentTokenRepository.findById(persistentToken.getSeries())).isPresent();
        }

        @ParameterizedTest
        @EnumSource
        void testAnAdminIsChangedWhenAnotherActiveAdminRemains(UserChange userChange) {
            saveUser("second", true, AuthorityConstants.ADMIN);

            change(userChange, "first");

            assertThat(getActiveAdminLogins()).containsExactly("second");
        }

        @ParameterizedTest
        @EnumSource
        void testAUserWhoIsNoAdminIsChanged(UserChange userChange) {
            saveUser("member", true, AuthorityConstants.USER);

            change(userChange, "member");

            assertThat(getActiveAdminLogins()).containsExactly("first");
        }

        @ParameterizedTest
        @EnumSource
        void testAnInactiveAdminIsChanged(UserChange userChange) {
            saveUser("inactive", false, AuthorityConstants.ADMIN);

            change(userChange, "inactive");

            assertThat(getActiveAdminLogins()).containsExactly("first");
        }

        @Test
        void testTheLastActiveAdminIsRenamedAndGetsAnotherAuthority() {
            User user = userRepository.findStoredByLogin("first")
                .orElseThrow();

            user.setAuthorities(Set.of(getAuthority(AuthorityConstants.ADMIN), getAuthority(AuthorityConstants.USER)));
            user.setFirstName("Renamed");

            userService.save(user);

            assertThat(userRepository.findStoredByLogin("first"))
                .map(User::getFirstName)
                .contains("Renamed");
            assertThat(getActiveAdminLogins()).containsExactly("first");
        }

        @Test
        void testTheSignUpUserOfAPurgedOrganizationIsDeletedWithoutAnotherActiveAdmin() {
            PersistentToken persistentToken = saveToken(firstAdmin);

            userService.deleteSignUpUser("first");

            assertThat(userRepository.findStoredByLogin("first")).isEmpty();
            assertThat(persistentTokenRepository.findById(persistentToken.getSeries())).isEmpty();
        }

        @RepeatedTest(5)
        void testTwoDeactivationsAtOnceLeaveOneAdmin() throws Exception {
            assertOneOfTwoChangesSucceeds(UserChange.DEACTIVATE, UserChange.DEACTIVATE);
        }

        @RepeatedTest(5)
        void testADemotionAndADeactivationAtOnceLeaveOneAdmin() throws Exception {
            assertOneOfTwoChangesSucceeds(UserChange.DEMOTE, UserChange.DEACTIVATE);
        }

        @RepeatedTest(5)
        void testADeletionAndADemotionAtOnceLeaveOneAdmin() throws Exception {
            assertOneOfTwoChangesSucceeds(UserChange.DELETE, UserChange.DEMOTE);
        }

        private void assertOneOfTwoChangesSucceeds(UserChange firstChange, UserChange secondChange)
            throws InterruptedException {

            saveUser("second", true, AuthorityConstants.ADMIN);

            CyclicBarrier cyclicBarrier = new CyclicBarrier(2);
            List<Throwable> failures = new ArrayList<>();

            try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
                List<Future<?>> futures = List.of(
                    executorService.submit(() -> changeAtOnce(cyclicBarrier, firstChange, "first")),
                    executorService.submit(() -> changeAtOnce(cyclicBarrier, secondChange, "second")));

                for (Future<?> future : futures) {
                    try {
                        future.get();
                    } catch (ExecutionException executionException) {
                        failures.add(executionException.getCause());
                    }
                }
            }

            assertThat(failures).singleElement()
                .isInstanceOfAny(LastActiveAdminException.class, DataAccessException.class);
            assertThat(getActiveAdminLogins()).hasSize(1);
        }

        private static void authenticate() {
            SecurityContext securityContext = SecurityContextHolder.getContext();

            securityContext.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                    "test", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));
        }

        private void change(UserChange userChange, String login) {
            User user = userRepository.findStoredByLogin(login)
                .orElseThrow();

            switch (userChange) {
                case DEACTIVATE -> userService.deactivate(Objects.requireNonNull(user.getId()));
                case DELETE -> userManagementFacade.deleteUser(login);
                case DEMOTE -> userManagementFacade.updateUserRole(login, AuthorityConstants.USER);
                case SAVE_DEACTIVATED -> {
                    user.setActivated(false);

                    userService.save(user);
                }
                case UPDATE_DEACTIVATED -> {
                    AdminUserDTO adminUserDTO = new AdminUserDTO(user, authorityRepository.findAll());

                    adminUserDTO.setActivated(false);
                    adminUserDTO.setAuthorities(null);

                    userService.update(adminUserDTO);
                }
                case UPDATE_DEMOTED -> {
                    AdminUserDTO adminUserDTO = new AdminUserDTO(user, authorityRepository.findAll());

                    adminUserDTO.setAuthorities(Set.of(AuthorityConstants.USER));

                    userService.update(adminUserDTO);
                }
                default -> throw new IllegalArgumentException("Unknown change: " + userChange);
            }
        }

        private Void changeAtOnce(CyclicBarrier cyclicBarrier, UserChange userChange, String login) throws Exception {
            authenticate();

            cyclicBarrier.await();

            change(userChange, login);

            return null;
        }

        private List<String> getActiveAdminLogins() {
            Authority authority = getAuthority(AuthorityConstants.ADMIN);

            Stream<User> stream = userRepository.findAll()
                .stream();

            return stream.filter(User::isActivated)
                .filter(user -> user.getAuthorityIds()
                    .contains(authority.getId()))
                .map(User::getLogin)
                .toList();
        }

        private Authority getAuthority(String name) {
            return authorityRepository.findByName(name)
                .orElseThrow();
        }

        private PersistentToken saveToken(User user) {
            PersistentToken persistentToken = new PersistentToken();

            persistentToken.setNew(true);
            persistentToken.setSeries("series");
            persistentToken.setTokenDate(LocalDate.now());
            persistentToken.setTokenValue("token");
            persistentToken.setUser(user);

            return persistentTokenRepository.save(persistentToken);
        }

        private User saveUser(String login, boolean activated, String authorityName) {
            User user = new User();

            user.setActivated(activated);
            user.setAuthorities(Set.of(getAuthority(authorityName)));
            user.setEmail(login + "@example.com");
            user.setLangKey("en");
            user.setLogin(login);
            user.setPassword(RandomStringUtils.secure()
                .nextAlphanumeric(60));

            return userRepository.save(user);
        }
    }

    @Nested
    @Import({
        CacheConfiguration.class, H2DataSourceConfiguration.class
    })
    @SpringBootTest(classes = UserIntTestConfiguration.class)
    class H2 extends LastActiveAdmin {
    }

    @Nested
    @Import(CacheConfiguration.class)
    @SpringBootTest(classes = UserIntTestConfiguration.class)
    class PostgreSQL extends LastActiveAdmin {
    }

    private enum UserChange {
        DEACTIVATE, DELETE, DEMOTE, SAVE_DEACTIVATED, UPDATE_DEACTIVATED, UPDATE_DEMOTED
    }
}
