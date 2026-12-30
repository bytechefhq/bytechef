/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.scim.config.ScimIntTestConfiguration;
import com.bytechef.ee.platform.user.scim.web.filter.ScimBearerTokenAuthenticationFilter;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@DisplayName("Provisioning cycles built from the documentation of the identity providers, not from recorded traffic")
class ScimProvisioningCycleIntTest {

    @SpringBootTest(classes = {
        ScimIntTestConfiguration.class, ScimProvisioningCycle.ScimProvisioningCycleTestConfiguration.class
    })
    abstract static class ScimProvisioningCycle {

        private static final String ADOPTED_EMAIL = "adopted.user@example.com";
        private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

        private long identityProviderId;

        @Autowired
        private IdentityProviderService identityProviderService;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        private MockMvc mockMvc;
        private String scimKey;

        @Autowired
        private TenantService tenantService;

        @Autowired
        private UserService userService;

        @Autowired
        private WebApplicationContext webApplicationContext;

        abstract String getTenantId();

        @BeforeEach
        void beforeEach() {
            when(tenantService.getTenantIds()).thenReturn(List.of(getTenantId()));
            when(tenantService.isMultiTenantEnabled())
                .thenReturn(!TenantContext.DEFAULT_TENANT_ID.equals(getTenantId()));

            AdminUserDTO adminUserDTO = new AdminUserDTO();

            adminUserDTO.setAuthorities(Set.of(AuthorityConstants.USER));
            adminUserDTO.setEmail(ADOPTED_EMAIL);
            adminUserDTO.setLogin("adopted");

            userService.create(adminUserDTO);

            IdentityProvider identityProvider = new IdentityProvider();

            identityProvider.setClientId("client");
            identityProvider.setClientSecret("secret");
            identityProvider.setDomains(Set.of(new IdentityProviderDomain("example.com")));
            identityProvider.setIssuerUri("https://idp.example.com");
            identityProvider.setName("Identity provider");
            identityProvider.setType("OIDC");

            IdentityProvider createdIdentityProvider = identityProviderService.create(identityProvider);

            identityProviderId = createdIdentityProvider.getId();
            scimKey = TenantContext.callWithTenantId(
                getTenantId(), () -> identityProviderService.generateScimKey(identityProviderId));

            mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(new ScimBearerTokenAuthenticationFilter(identityProviderService, tenantService))
                .build();
        }

        @AfterEach
        void afterEach() {
            identityProviderService.delete(identityProviderId);

            userService.delete("adopted");
            userService.delete("new.user@example.com");
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "entra/default", "entra/aad-optscim-062020", "okta/patch", "okta/put"
        })
        void testProvisioningCycle(String name) throws Exception {
            JsonNode cycle = readCycle(name);
            Map<String, String> variables = new HashMap<>();

            List<Map<String, Object>> authorities = getRows("SELECT * FROM authority ORDER BY id");

            for (JsonNode step : cycle.get("steps")) {
                String stepName = name + ": " + step.path("name")
                    .asText();
                int status = step.path("status")
                    .asInt();

                String response = perform(stepName, step, status, variables);

                for (Map.Entry<String, JsonNode> entry : step.path("saved")
                    .properties()) {

                    String path = entry.getValue()
                        .asText();

                    variables.put(entry.getKey(), JsonPath.read(response, path));
                }

                checkState(stepName, step);

                List<List<Map<String, Object>>> state = getState();

                perform(
                    stepName + ", repeated", step, step.path("repeatedStatus")
                        .asInt(status),
                    variables);

                assertThat(getState()).as(stepName)
                    .isEqualTo(state);

                checkState(stepName, step);
            }

            assertThat(getRows("SELECT * FROM scim_group")).isEmpty();
            assertThat(getRows("SELECT * FROM scim_group_member")).isEmpty();
            assertThat(getRows("SELECT * FROM authority ORDER BY id")).isEqualTo(authorities);
            assertThat(
                getRows(
                    "SELECT u.login, a.name FROM \"user\" u JOIN user_authority ua ON ua.user_id = u.id " +
                        "JOIN authority a ON a.id = ua.authority_id WHERE u.identity_provider_id IS NOT NULL " +
                        "ORDER BY u.login"))
                            .containsExactly(
                                Map.of("login", "adopted", "name", AuthorityConstants.USER),
                                Map.of("login", "new.user@example.com", "name", AuthorityConstants.USER));
        }

        private void checkSignIn(String stepName, boolean allowed) {
            if (allowed) {
                User user = signIn();

                assertThat(user.getLogin()).as(stepName)
                    .isEqualTo("adopted");
            } else {
                assertThatThrownBy(this::signIn).as(stepName)
                    .isInstanceOf(RuntimeException.class);
            }
        }

        private void checkState(String stepName, JsonNode step) {
            JsonNode groupName = step.path("groupName");

            if (!groupName.isMissingNode()) {
                assertThat(jdbcTemplate.queryForList("SELECT display_name FROM scim_group", String.class))
                    .as(stepName)
                    .containsExactly(groupName.asText());
            }

            JsonNode members = step.path("members");

            if (!members.isMissingNode()) {
                List<String> emails = StreamSupport.stream(members.spliterator(), false)
                    .map(JsonNode::asText)
                    .toList();

                assertThat(
                    jdbcTemplate.queryForList(
                        "SELECT u.email FROM scim_group_member m JOIN \"user\" u ON u.id = m.user_id " +
                            "ORDER BY u.email",
                        String.class)).as(stepName)
                            .isEqualTo(emails);
            }

            JsonNode signIn = step.path("signIn");

            if (!signIn.isMissingNode()) {
                checkSignIn(stepName, signIn.asBoolean());
            }
        }

        @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
        private List<Map<String, Object>> getRows(String query) {
            return jdbcTemplate.queryForList(query);
        }

        private List<List<Map<String, Object>>> getState() {
            List<List<Map<String, Object>>> state = new ArrayList<>();

            state.add(
                getRows(
                    "SELECT id, login, email, activated, external_id, identity_provider_id, scim_user_name, " +
                        "first_name, last_name, password_hash FROM \"user\" ORDER BY id"));
            state.add(getRows("SELECT * FROM scim_group ORDER BY id"));
            state.add(getRows("SELECT * FROM scim_group_member ORDER BY scim_group_id, user_id"));
            state.add(getRows("SELECT * FROM user_authority ORDER BY user_id, authority_id"));

            return state;
        }

        private String perform(String stepName, JsonNode step, int status, Map<String, String> variables)
            throws Exception {

            HttpMethod httpMethod = HttpMethod.valueOf(
                step.path("method")
                    .asText());

            MockHttpServletRequestBuilder requestBuilder = MockMvcRequestBuilders.request(
                httpMethod, toUri(resolve(step.path("path"), variables)))
                .header("Authorization", "Bearer " + scimKey);

            JsonNode body = step.path("body");

            if (!body.isMissingNode()) {
                requestBuilder.contentType("application/scim+json")
                    .content(resolve(body, variables));
            }

            MvcResult mvcResult = mockMvc.perform(requestBuilder)
                .andReturn();

            MockHttpServletResponse mockHttpServletResponse = mvcResult.getResponse();

            String response = mockHttpServletResponse.getContentAsString();

            assertThat(mockHttpServletResponse.getStatus()).as(stepName + ": " + response)
                .isEqualTo(status);

            if (status < 300) {
                for (Map.Entry<String, JsonNode> entry : step.path("expected")
                    .properties()) {

                    assertThat(String.valueOf(JsonPath.<Object>read(response, entry.getKey())))
                        .as(stepName + ": " + entry.getKey())
                        .isEqualTo(resolve(entry.getValue(), variables));
                }
            }

            return response;
        }

        private static JsonNode readCycle(String name) throws IOException {
            ClassPathResource classPathResource = new ClassPathResource("scim/" + name + ".json");

            try (InputStream inputStream = classPathResource.getInputStream()) {
                return OBJECT_MAPPER.readTree(inputStream);
            }
        }

        private static String resolve(JsonNode jsonNode, Map<String, String> variables) {
            String text = jsonNode.isTextual() ? jsonNode.asText() : jsonNode.toString();

            for (Map.Entry<String, String> entry : variables.entrySet()) {
                text = text.replace("{" + entry.getKey() + "}", entry.getValue());
            }

            return text;
        }

        private User signIn() {
            return userService.findOrCreateSocialUser(
                ADOPTED_EMAIL, "Given", "Adopted", null, "SSO-" + identityProviderId, "subject", true,
                AuthorityConstants.USER, identityProviderId);
        }

        private static URI toUri(String path) {
            return UriComponentsBuilder.fromUriString("/api/scim/v2" + path)
                .encode()
                .build()
                .toUri();
        }

        @ComponentScan(
            basePackages = {
                "com.bytechef.ee.platform.user.scim.audit", "com.bytechef.ee.platform.user.scim.web.rest"
            },
            excludeFilters = @Filter(type = FilterType.REGEX, pattern = ".*Test(\\$.*|Configuration)"))
        @TestConfiguration
        static class ScimProvisioningCycleTestConfiguration {
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.edition=ee", "bytechef.security.sso.enabled=true", "bytechef.tenant.mode=single"
    })
    class SingleTenant extends ScimProvisioningCycle {

        @Override
        String getTenantId() {
            return TenantContext.DEFAULT_TENANT_ID;
        }
    }

    @Nested
    @TestPropertySource(properties = {
        "bytechef.edition=ee", "bytechef.security.sso.enabled=true", "bytechef.tenant.mode=multi"
    })
    class MultiTenant extends ScimProvisioningCycle {

        @Override
        String getTenantId() {
            return "000001";
        }
    }
}
