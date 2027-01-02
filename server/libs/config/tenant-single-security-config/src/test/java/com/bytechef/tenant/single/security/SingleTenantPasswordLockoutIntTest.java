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

package com.bytechef.tenant.single.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.jdbc.config.AuditingJdbcConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.mail.MailService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.config.SecurityConfiguration;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.Cookie;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jdbc.repository.config.AbstractJdbcConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationFailureLockedEvent;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc
@ComponentScan(
    basePackages = {
        "com.bytechef.encryption", "com.bytechef.platform.user", "com.bytechef.security",
        "com.bytechef.tenant.single.security"
    },
    excludeFilters = @ComponentScan.Filter(classes = TestConfiguration.class))
@EnableAutoConfiguration
@EnableConfigurationProperties(ApplicationProperties.class)
@RecordApplicationEvents
@SpringBootTest(
    classes = {
        AuditingJdbcConfiguration.class, CacheConfiguration.class, LiquibaseConfiguration.class,
        PostgreSQLContainerConfiguration.class, SecurityConfiguration.class,
        SingleTenantPasswordLockoutIntTest.LockoutConfiguration.class
    },
    properties = {
        "bytechef.security.login.lockout-duration=15m", "bytechef.security.login.max-failed-attempts=3"
    })
@SuppressFBWarnings("HARD_CODE_PASSWORD")
class SingleTenantPasswordLockoutIntTest {

    private static final String EMAIL = "locked-user@example.com";
    private static final String LOGIN = "locked-user";
    private static final String PASSWORD = "Password1";
    private static final String PROTECTED_PATH = "/api/password-lockout-probe";
    private static final String WRONG_PASSWORD = "wrong-password";

    @Autowired
    private ApplicationEvents applicationEvents;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private MailService mailService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private TenantService tenantService;

    @Autowired
    private UserDetailsService userDetailsService;

    @Autowired
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        User user = new User();

        user.setLogin(LOGIN);
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setActivated(true);
        user.setEmail(EMAIL);
        user.setLangKey("en");

        userService.save(user);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM persistent_token");

        userService.delete(LOGIN);
    }

    @Test
    void testAnswersOfALockedAccountAWrongPasswordAndAnUnknownLoginAreTheSame() throws Exception {
        Map<String, Object> unknownLoginAnswer = getAnswer(signIn("unknown-user", PASSWORD));
        Map<String, Object> wrongPasswordAnswer = getAnswer(signIn(LOGIN, WRONG_PASSWORD));

        signIn(EMAIL, WRONG_PASSWORD);

        Map<String, Object> lockingAnswer = getAnswer(signIn(LOGIN, WRONG_PASSWORD));

        assertThat(userService.isPasswordLocked(LOGIN)).isTrue();

        assertThat(wrongPasswordAnswer).containsEntry("status", 401)
            .isEqualTo(unknownLoginAnswer);
        assertThat(lockingAnswer).isEqualTo(unknownLoginAnswer);
        assertThat(getAnswer(signIn(LOGIN, WRONG_PASSWORD))).isEqualTo(unknownLoginAnswer);
        assertThat(getAnswer(signIn(LOGIN, PASSWORD))).isEqualTo(unknownLoginAnswer);
        assertThat(getAnswer(signIn(EMAIL, PASSWORD))).isEqualTo(unknownLoginAnswer);
    }

    @Test
    void testCorrectPasswordResetsTheCount() throws Exception {
        for (int round = 0; round < 2; round++) {
            signIn(LOGIN, WRONG_PASSWORD);
            signIn(LOGIN, WRONG_PASSWORD);

            assertThat(getStatus(signIn(LOGIN, PASSWORD))).isEqualTo(200);
        }
    }

    @Test
    void testSignInWorksAgainAfterTheLockExpires() throws Exception {
        lockBySigningIn();

        assertThat(getStatus(signIn(LOGIN, PASSWORD))).isEqualTo(401);

        Instant expiredInstant = Instant.now()
            .minusSeconds(1);

        jdbcTemplate.update(
            "UPDATE \"user\" SET password_lockout_until = ? WHERE login = ?", Timestamp.from(expiredInstant), LOGIN);

        assertThat(getStatus(signIn(LOGIN, PASSWORD))).isEqualTo(200);
    }

    @Test
    void testPasswordResetClearsTheLock() throws Exception {
        lockBySigningIn();

        User user = userService.requestPasswordReset(EMAIL)
            .orElseThrow();

        userService.completePasswordReset("NewPassword1", user.getResetKey());

        assertThat(getStatus(signIn(LOGIN, "NewPassword1"))).isEqualTo(200);
    }

    @Test
    void testSessionAndRememberMeKeepWorkingDuringTheLock() throws Exception {
        MvcResult signInResult = mockMvc.perform(
            post("/api/authentication").param("username", LOGIN)
                .param("password", PASSWORD)
                .param("remember-me", "true")
                .with(csrf()))
            .andReturn();

        MockHttpSession session = (MockHttpSession) signInResult.getRequest()
            .getSession(false);
        Cookie rememberMeCookie = signInResult.getResponse()
            .getCookie("remember-me");

        assertThat(session).isNotNull();
        assertThat(rememberMeCookie).isNotNull();

        lockBySigningIn();

        assertThat(getStatus(mockMvc.perform(get(PROTECTED_PATH))
            .andReturn())).isEqualTo(401);
        assertThat(getStatus(mockMvc.perform(get(PROTECTED_PATH).session(session))
            .andReturn())).isNotEqualTo(401);
        assertThat(getStatus(mockMvc.perform(get(PROTECTED_PATH).cookie(rememberMeCookie))
            .andReturn())).isNotEqualTo(401);
    }

    @Test
    void testSignInWithoutAPasswordIsNotAffectedByTheLock() throws Exception {
        lockBySigningIn();

        UserDetails userDetails = userDetailsService.loadUserByUsername(EMAIL);

        assertThat(userDetails.isAccountNonLocked()).isTrue();
        assertThat(userDetails.isEnabled()).isTrue();
    }

    @Test
    void testHttpBasicCountsWrongPasswordsAndHonorsTheLock() throws Exception {
        assertThat(getStatus(getActuator(PASSWORD))).isEqualTo(403);

        for (int attempt = 0; attempt < 3; attempt++) {
            assertThat(getStatus(getActuator(WRONG_PASSWORD))).isEqualTo(401);
        }

        assertThat(userService.isPasswordLocked(LOGIN)).isTrue();
        assertThat(getStatus(getActuator(PASSWORD))).isEqualTo(401);
        assertThat(getStatus(signIn(LOGIN, PASSWORD))).isEqualTo(401);
    }

    @Test
    void testFailedSignInsPublishAuthenticationEvents() throws Exception {
        lockBySigningIn();
        signIn(LOGIN, PASSWORD);

        assertThat(applicationEvents.stream(AuthenticationFailureBadCredentialsEvent.class)).hasSize(2);
        assertThat(applicationEvents.stream(AuthenticationFailureLockedEvent.class)).hasSize(2);
    }

    private MvcResult getActuator(String password) throws Exception {
        return mockMvc.perform(get("/actuator/env").with(httpBasic(LOGIN, password)))
            .andReturn();
    }

    private static Map<String, Object> getAnswer(MvcResult mvcResult) throws Exception {
        MockHttpServletResponse response = mvcResult.getResponse();

        Map<String, Object> answer = new HashMap<>();

        answer.put("body", response.getContentAsString());
        answer.put("errorMessage", String.valueOf(response.getErrorMessage()));
        answer.put("status", response.getStatus());

        Collection<String> headerNames = response.getHeaderNames();

        for (String headerName : headerNames) {
            List<String> headerValues = response.getHeaders(headerName);

            answer.put("header." + headerName, headerValues);
        }

        return answer;
    }

    private static int getStatus(MvcResult mvcResult) {
        return mvcResult.getResponse()
            .getStatus();
    }

    private void lockBySigningIn() throws Exception {
        for (int attempt = 0; attempt < 3; attempt++) {
            signIn(LOGIN, WRONG_PASSWORD);
        }

        assertThat(userService.isPasswordLocked(LOGIN)).isTrue();
    }

    private MvcResult signIn(String username, String password) throws Exception {
        return mockMvc.perform(
            post("/api/authentication").param("username", username)
                .param("password", password)
                .with(csrf()))
            .andReturn();
    }

    static class LockoutConfiguration extends AbstractJdbcConfiguration {

        @Bean
        EncryptionKey encryptionKey() {
            return () -> "tTB1/UBIbYLuCXVi4PPfzA==";
        }
    }
}
