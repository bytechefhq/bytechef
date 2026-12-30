/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.audit.aspect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.audit.config.AuditIntTestConfiguration;
import com.bytechef.ee.platform.user.scim.audit.ScimGroupAuditEvents;
import com.bytechef.ee.platform.user.scim.audit.ScimGroupAuditMapper;
import com.bytechef.ee.platform.user.scim.audit.ScimUserAuditEvents;
import com.bytechef.ee.platform.user.scim.audit.ScimUserAuditMapper;
import com.bytechef.ee.platform.user.scim.facade.ScimGroupFacade;
import com.bytechef.ee.platform.user.scim.facade.ScimUserFacade;
import com.bytechef.ee.platform.user.scim.web.filter.ScimBearerTokenAuthenticationFilter;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.service.IdentityProviderServiceImpl;
import com.bytechef.ee.platform.user.service.ScimGroupServiceImpl;
import com.bytechef.ee.platform.user.service.ScimUserServiceImpl;
import com.bytechef.ee.platform.user.util.ScimKeyUtils;
import com.bytechef.encryption.Encryption;
import com.bytechef.platform.user.callback.UserCallback;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.exception.IdentityProviderConflictException;
import com.bytechef.platform.user.repository.AuthorityRepository;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.AuthorityServiceImpl;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.service.UserServiceImpl;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.tenant.sql.BaseDataSource;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.jayway.jsonpath.JsonPath;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AuditIntTestConfiguration.class, ScimAuditIntTest.Config.class
    },
    properties = {
        "bytechef.security.sso.enabled=true", "bytechef.tenant.mode=multi"
    })
@ActiveProfiles("testint")
@Import(PostgreSQLContainerConfiguration.class)
public class ScimAuditIntTest {

    private static final String DEFAULT_SCHEMA = "public";
    private static final String EXTERNAL_ID = "00u-external";
    private static final long IDENTITY_PROVIDER_ID = 5L;
    private static final MediaType SCIM_JSON = MediaType.parseMediaType("application/scim+json");
    private static final String SCIM_API_KEY = "scim_000001_" + "a_-".repeat(14) + "b";
    private static final String SCIM_PRINCIPAL = "scim:Okta (5)";
    private static final String TENANT_ID = "000001";
    private static final String TENANT_SCHEMA = "bytechef_" + TENANT_ID;

    @MockitoSpyBean
    private AuthorityRepository authorityRepository;

    @MockitoSpyBean
    private AuthorityService authorityService;

    @Autowired
    private IdentityProviderService identityProviderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TenantService tenantService;

    @Autowired
    private UserService userService;

    @Autowired
    private WebApplicationContext webApplicationContext;

    private MockMvc mockMvc;

    @BeforeEach
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public void beforeEach() {
        jdbcTemplate.execute("CREATE SCHEMA IF NOT EXISTS " + TENANT_SCHEMA);

        List<String> tables = List.of(
            "\"user\"", "authority", "user_authority", "identity_provider", "identity_provider_domain", "scim_group",
            "scim_group_member", "persistent_audit_event", "persistent_audit_event_data");

        for (String table : tables) {
            jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS " + TENANT_SCHEMA + "." + table + " (LIKE public." + table +
                    " INCLUDING ALL)");
        }

        jdbcTemplate.update(
            "INSERT INTO " + TENANT_SCHEMA + ".authority (id, name) SELECT id, name FROM public.authority");
        jdbcTemplate.update(
            "INSERT INTO " + TENANT_SCHEMA + ".identity_provider (id, name, issuer_uri, client_id, client_secret, " +
                "scim_key_hash) VALUES (?, 'Okta', 'https://okta.example.com', 'client', 'secret', ?)",
            IDENTITY_PROVIDER_ID, ScimKeyUtils.hash(SCIM_API_KEY));
        jdbcTemplate.update(
            "INSERT INTO " + TENANT_SCHEMA + ".identity_provider_domain (id, identity_provider_id, domain) " +
                "VALUES (1, ?, 'example.com')",
            IDENTITY_PROVIDER_ID);

        when(tenantService.getTenantIds()).thenReturn(List.of(TenantContext.DEFAULT_TENANT_ID, TENANT_ID));

        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .addFilters(new ScimBearerTokenAuthenticationFilter(identityProviderService, tenantService))
            .build();
    }

    @AfterEach
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public void afterEach() {
        TenantContext.resetCurrentTenantId();

        jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + TENANT_SCHEMA + " CASCADE");
        jdbcTemplate.update("DELETE FROM public.persistent_audit_event_data");
        jdbcTemplate.update("DELETE FROM public.persistent_audit_event");
    }

    @Test
    public void testCreateUserRecordsTheCreatedUserUnderTheScimClientInItsTenant() throws Exception {
        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.post("/api/scim/v2/Users"))
                    .content(userJson("jane@example.com", "jane@example.com", "Jane", "Doe", true)))
            .andExpect(MockMvcResultMatchers.status()
                .isCreated());

        assertThat(countUsers(TENANT_SCHEMA, "jane@example.com")).isEqualTo(1);
        assertThat(countUsers(DEFAULT_SCHEMA, "jane@example.com")).isZero();

        Long userId = findUserId("jane@example.com");
        String passwordHash = findUserColumn(userId, "password_hash");

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_CREATED);
        assertThat(auditEventRow.principal()).isEqualTo(SCIM_PRINCIPAL);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("userId", String.valueOf(userId))
            .containsEntry("login", "jane@example.com")
            .containsEntry("userName", "jane@example.com")
            .containsEntry("email", "jane@example.com")
            .containsEntry("externalId", "00u-external")
            .containsEntry("active", "true")
            .doesNotContainKey("changedFields")
            .doesNotContainValue(passwordHash)
            .doesNotContainValue(SCIM_API_KEY);
    }

    @Test
    public void testFailedCreateUserRollsBackAndRecordsAnErrorWithTheRequestedLogin() throws Exception {
        createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.post("/api/scim/v2/Users"))
                    .content(userJson("jane.new@example.com", "jane@example.com", "Jane", "Doe", true)))
            .andExpect(MockMvcResultMatchers.status()
                .isConflict())
            .andExpect(MockMvcResultMatchers.jsonPath("$.scimType")
                .value("uniqueness"));

        assertThat(countUsers(TENANT_SCHEMA, "jane")).isEqualTo(1);
        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + TENANT_SCHEMA + ".\"user\" WHERE scim_user_name = ?", Integer.class,
                "jane.new@example.com")).isZero();

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_CREATED);
        assertThat(auditEventRow.principal()).isEqualTo(SCIM_PRINCIPAL);
        assertThat(auditEventRow.data())
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", IdentityProviderConflictException.class.getName())
            .containsEntry("userName", "jane.new@example.com")
            .containsEntry("externalId", "00u-external");
    }

    @Test
    public void testCreateUserWithActiveFalsePersistsADisabledUser() throws Exception {
        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.post("/api/scim/v2/Users"))
                    .content(userJson("jane@example.com", "jane@example.com", "Jane", "Doe", false)))
            .andExpect(MockMvcResultMatchers.status()
                .isCreated())
            .andExpect(MockMvcResultMatchers.jsonPath("$.active")
                .value(false));

        Long userId = findUserId("jane@example.com");

        assertThat(findUserColumn(userId, "activated")).isEqualTo("false");
        assertThat(findUserColumn(userId, "activation_key")).isNull();

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_CREATED);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("active", "false");
    }

    @Test
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public void testReplaceUserKeepsLangKeyAndImageUrl() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        jdbcTemplate.update(
            "UPDATE " + TENANT_SCHEMA + ".\"user\" SET lang_key = 'de', image_url = 'https://example.com/jane.png' " +
                "WHERE id = ?",
            userId);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.put("/api/scim/v2/Users/" + userId))
                    .content(userJson("jane@example.com", "jane@example.com", "Janet", "Doe", true)))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertThat(findUserColumn(userId, "first_name")).isEqualTo("Janet");
        assertThat(findUserColumn(userId, "lang_key")).isEqualTo("de");
        assertThat(findUserColumn(userId, "image_url")).isEqualTo("https://example.com/jane.png");
    }

    @Test
    public void testListUsersPagesByItemOffsetAndReportsTheRealTotal() throws Exception {
        createUser("anna", "anna@example.com", true);
        createUser("bert", "bert@example.com", true);
        createUser("carl", "carl@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Users"))
                    .param("startIndex", "2")
                    .param("count", "2"))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.totalResults")
                .value(3))
            .andExpect(MockMvcResultMatchers.jsonPath("$.itemsPerPage")
                .value(2))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources[0].userName")
                .value("bert@example.com"))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources[1].userName")
                .value("carl@example.com"));

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Users"))
                    .param("filter", "userName eq \"BERT@example.com\""))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.totalResults")
                .value(1))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources[0].userName")
                .value("bert@example.com"));

        assertNoAuditEvents();
    }

    @Test
    public void testListUsersIncludesDeactivatedUsersInTheResourcesAndTheTotal() throws Exception {
        createUser("anna", "anna@example.com", true);
        createUser("bert", "bert@example.com", false);
        createUser("carl", "carl@example.com", true);

        mockMvc
            .perform(scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Users")))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.totalResults")
                .value(3))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources.length()")
                .value(3))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources[1].userName")
                .value("bert@example.com"))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources[1].active")
                .value(false));

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Users"))
                    .param("startIndex", "2")
                    .param("count", "1"))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.totalResults")
                .value(3))
            .andExpect(MockMvcResultMatchers.jsonPath("$.startIndex")
                .value(2))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources[0].userName")
                .value("bert@example.com"));

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Users"))
                    .param("count", "0"))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.totalResults")
                .value(3))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources.length()")
                .value(0));

        assertNoAuditEvents();
    }

    @Test
    public void testCreateUserPersistsTheExternalIdAndFiltersByIt() throws Exception {
        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.post("/api/scim/v2/Users"))
                    .content(userJson("jane@example.com", "jane@example.com", "Jane", "Doe", true)))
            .andExpect(MockMvcResultMatchers.status()
                .isCreated())
            .andExpect(MockMvcResultMatchers.jsonPath("$.externalId")
                .value(EXTERNAL_ID));

        Long userId = findUserId("jane@example.com");

        assertThat(findUserColumn(userId, "external_id")).isEqualTo(EXTERNAL_ID);

        mockMvc
            .perform(scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Users/" + userId)))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.externalId")
                .value(EXTERNAL_ID))
            .andExpect(MockMvcResultMatchers.jsonPath("$.emails[0].value")
                .value("jane@example.com"));

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Users"))
                    .param("filter", "externalId eq \"" + EXTERNAL_ID + "\""))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.totalResults")
                .value(1))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources[0].id")
                .value(String.valueOf(userId)))
            .andExpect(MockMvcResultMatchers.jsonPath("$.Resources[0].externalId")
                .value(EXTERNAL_ID));

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Users"))
                    .param("filter", "externalId eq \"jane@example.com\""))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.totalResults")
                .value(0));
    }

    @Test
    public void testReplaceAndPatchUserReplaceTheExternalId() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.put("/api/scim/v2/Users/" + userId))
                    .content(userJson("jane@example.com", "jane@example.com", "Jane", "Doe", true, "00u-replaced")))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.externalId")
                .value("00u-replaced"));

        assertThat(findUserColumn(userId, "external_id")).isEqualTo("00u-replaced");

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(patchJson("\"path\": \"externalId\", \"value\": \"00u-patched\"")))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.externalId")
                .value("00u-patched"));

        assertThat(findUserColumn(userId, "external_id")).isEqualTo("00u-patched");
        assertThat(findUserColumn(userId, "email")).isEqualTo("jane@example.com");
    }

    @Test
    public void testReplaceUserRecordsTheChangedFields() throws Exception {
        long authorityId = findAuthorityId("ROLE_ADMIN");
        long userId = createUser("jane", "jane@example.com", true);

        assignAuthority(userId, authorityId);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.put("/api/scim/v2/Users/" + userId))
                    .content(userJson("jane.doe@example.com", "jane.doe@example.com", "Janet", "Doe", true)))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertThat(findUserColumn(userId, "login")).isEqualTo("jane");
        assertThat(findUserColumn(userId, "scim_user_name")).isEqualTo("jane.doe@example.com");
        assertThat(findUserColumn(userId, "first_name")).isEqualTo("Janet");
        assertThat(findAuthorityIds(userId)).contains(authorityId);

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_UPDATED);
        assertThat(auditEventRow.principal()).isEqualTo(SCIM_PRINCIPAL);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("userId", String.valueOf(userId))
            .containsEntry("login", "jane")
            .containsEntry("userName", "jane.doe@example.com")
            .containsEntry("email", "jane.doe@example.com")
            .containsEntry("externalId", "00u-external")
            .containsEntry("active", "true")
            .containsEntry("changedFields", "userName,email,firstName")
            .containsEntry("previousUserName", "jane@example.com")
            .containsEntry("previousEmail", "jane@example.com")
            .doesNotContainKey("previousActive");
    }

    @Test
    public void testReplaceUserThatDeactivatesTheUserRecordsOneDeactivation() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.put("/api/scim/v2/Users/" + userId))
                    .content(userJson("jane@example.com", "jane@example.com", "Jane", "Doe", false)))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertThat(findUserColumn(userId, "activated")).isEqualTo("false");

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_DEACTIVATED);
        assertThat(auditEventRow.principal()).isEqualTo(SCIM_PRINCIPAL);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("userId", String.valueOf(userId))
            .containsEntry("login", "jane")
            .containsEntry("active", "false")
            .containsEntry("previousActive", "true")
            .containsEntry("changedFields", "active");
    }

    @Test
    public void testPatchUserRecordsThePatchedFields() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(patchJson("\"path\": \"name.familyName\", \"value\": \"Roe\"")))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertThat(findUserColumn(userId, "last_name")).isEqualTo("Roe");

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_PATCHED);
        assertThat(auditEventRow.principal()).isEqualTo(SCIM_PRINCIPAL);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("userId", String.valueOf(userId))
            .containsEntry("login", "jane")
            .containsEntry("active", "true")
            .containsEntry("externalId", EXTERNAL_ID)
            .containsEntry("changedFields", "lastName");
    }

    @Test
    public void testPatchUserThatDeactivatesTheUserRecordsOneDeactivation() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(patchJson("\"path\": \"active\", \"value\": \"False\"")))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertThat(findUserColumn(userId, "activated")).isEqualTo("false");

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_DEACTIVATED);
        assertThat(auditEventRow.principal()).isEqualTo(SCIM_PRINCIPAL);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("userId", String.valueOf(userId))
            .containsEntry("active", "false")
            .containsEntry("previousActive", "true")
            .containsEntry("changedFields", "active");
    }

    @Test
    public void testPatchOfAnInactiveUserToInactiveIsRecordedAsAPatch() throws Exception {
        long userId = createUser("jane", "jane@example.com", false);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(patchJson("\"value\": {\"active\": false}")))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertThat(findUserColumn(userId, "activated")).isEqualTo("false");

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_PATCHED);
        assertThat(auditEventRow.data())
            .containsEntry("active", "false")
            .containsEntry("changedFields", "")
            .doesNotContainKey("previousActive");
    }

    @Test
    public void testAzureStyleAddOfTheExternalIdReplacesItAndRecordsAPatch() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(
                        patchOperationsJson(
                            "{\"op\": \"Add\", \"path\": \"externalId\", \"value\": \"00u-added\"}")))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.externalId")
                .value("00u-added"));

        assertThat(findUserColumn(userId, "external_id")).isEqualTo("00u-added");
        assertThat(findUserColumn(userId, "login")).isEqualTo("jane");

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_PATCHED);
        assertThat(auditEventRow.principal()).isEqualTo(SCIM_PRINCIPAL);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("userId", String.valueOf(userId))
            .containsEntry("externalId", "00u-added")
            .containsEntry("previousExternalId", EXTERNAL_ID)
            .containsEntry("changedFields", "externalId");
    }

    @Test
    public void testPathlessAddAppliesEveryAttributeOfTheValue() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(
                        patchOperationsJson(
                            """
                                {"op": "Add", "value": {"externalId": "00u-added", "name.givenName": "Janet", \
                                "name": {"familyName": "Roe"}, "title": "ignored"}}\
                                """)))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertThat(findUserColumn(userId, "external_id")).isEqualTo("00u-added");
        assertThat(findUserColumn(userId, "first_name")).isEqualTo("Janet");
        assertThat(findUserColumn(userId, "last_name")).isEqualTo("Roe");
        assertThat(findUserColumn(userId, "activated")).isEqualTo("true");

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_PATCHED);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("changedFields", "externalId,firstName,lastName");
    }

    @Test
    public void testPathlessAddOfActiveFalseRecordsOneDeactivation() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(patchOperationsJson("{\"op\": \"add\", \"value\": {\"active\": false}}")))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertThat(findUserColumn(userId, "activated")).isEqualTo("false");

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_DEACTIVATED);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("previousActive", "true")
            .containsEntry("changedFields", "active");
    }

    @Test
    public void testRemoveOfTheExternalIdUnassignsItAndRecordsTheRemovedValue() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(patchOperationsJson("{\"op\": \"Remove\", \"path\": \"externalId\"}")))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertThat(findUserColumn(userId, "external_id")).isNull();
        assertThat(findUserColumn(userId, "login")).isEqualTo("jane");

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_PATCHED);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("changedFields", "externalId")
            .containsEntry("previousExternalId", EXTERNAL_ID)
            .doesNotContainKey("externalId");
    }

    @Test
    public void testRemoveOfTheUserNameIsRejectedWithoutChangingOrRecordingAnything() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(
                        patchOperationsJson(
                            "{\"op\": \"Remove\", \"path\": \"externalId\"}, " +
                                "{\"op\": \"remove\", \"path\": \"userName\"}")))
            .andExpect(MockMvcResultMatchers.status()
                .isBadRequest())
            .andExpect(MockMvcResultMatchers.jsonPath("$.scimType")
                .value("mutability"));

        assertThat(findUserColumn(userId, "login")).isEqualTo("jane");
        assertThat(findUserColumn(userId, "external_id")).isEqualTo(EXTERNAL_ID);

        assertNoAuditEvents();
    }

    @Test
    public void testUnknownPatchOperationIsRejectedWithInvalidSyntax() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(patchOperationsJson("{\"op\": \"Move\", \"path\": \"externalId\", \"value\": \"x\"}")))
            .andExpect(MockMvcResultMatchers.status()
                .isBadRequest())
            .andExpect(MockMvcResultMatchers.jsonPath("$.scimType")
                .value("invalidSyntax"));

        assertThat(findUserColumn(userId, "external_id")).isEqualTo(EXTERNAL_ID);

        assertNoAuditEvents();
    }

    @Test
    public void testExternalIdLongerThan255CharactersIsRejectedBeforeAnythingIsWritten() throws Exception {
        String tooLongExternalId = "x".repeat(256);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.post("/api/scim/v2/Users"))
                    .content(userJson("john@example.com", "john@example.com", "John", "Doe", true, tooLongExternalId)))
            .andExpect(MockMvcResultMatchers.status()
                .isBadRequest())
            .andExpect(MockMvcResultMatchers.jsonPath("$.schemas[0]")
                .value("urn:ietf:params:scim:api:messages:2.0:Error"))
            .andExpect(MockMvcResultMatchers.jsonPath("$.scimType")
                .value("invalidValue"))
            .andExpect(MockMvcResultMatchers.jsonPath("$.status")
                .value("400"));

        assertThat(countUsers(TENANT_SCHEMA, "john@example.com")).isZero();

        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.put("/api/scim/v2/Users/" + userId))
                    .content(userJson("jane@example.com", "jane@example.com", "Jane", "Doe", true, tooLongExternalId)))
            .andExpect(MockMvcResultMatchers.status()
                .isBadRequest())
            .andExpect(MockMvcResultMatchers.jsonPath("$.scimType")
                .value("invalidValue"));

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch("/api/scim/v2/Users/" + userId))
                    .content(
                        patchOperationsJson(
                            "{\"op\": \"Add\", \"path\": \"externalId\", \"value\": \"" + tooLongExternalId + "\"}")))
            .andExpect(MockMvcResultMatchers.status()
                .isBadRequest())
            .andExpect(MockMvcResultMatchers.jsonPath("$.scimType")
                .value("invalidValue"));

        assertThat(findUserColumn(userId, "external_id")).isEqualTo(EXTERNAL_ID);

        assertNoAuditEvents();
    }

    @Test
    public void testExternalIdOf255CharactersIsStored() throws Exception {
        String externalId = "x".repeat(255);

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.post("/api/scim/v2/Users"))
                    .content(userJson("john@example.com", "john@example.com", "John", "Doe", true, externalId)))
            .andExpect(MockMvcResultMatchers.status()
                .isCreated());

        assertThat(findUserColumn(findUserId("john@example.com"), "external_id")).isEqualTo(externalId);
    }

    @Test
    public void testDeleteUserRecordsOneDeactivationAndKeepsTheUser() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        for (int i = 0; i < 2; i++) {
            mockMvc
                .perform(scimRequest(MockMvcRequestBuilders.delete("/api/scim/v2/Users/" + userId)))
                .andExpect(MockMvcResultMatchers.status()
                    .isNoContent());
        }

        assertThat(findUserColumn(userId, "activated")).isEqualTo("false");
        assertThat(findUserColumn(userId, "identity_provider_id")).isEqualTo(String.valueOf(IDENTITY_PROVIDER_ID));

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimUserAuditEvents.SCIM_USER_DEACTIVATED);
        assertThat(auditEventRow.principal()).isEqualTo(SCIM_PRINCIPAL);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("userId", String.valueOf(userId))
            .containsEntry("login", "jane")
            .containsEntry("email", "jane@example.com")
            .containsEntry("active", "false")
            .containsEntry("previousActive", "true")
            .containsEntry("changedFields", "active");
    }

    @Test
    public void testDeleteOfMissingUserRecordsNothing() throws Exception {
        mockMvc
            .perform(scimRequest(MockMvcRequestBuilders.delete("/api/scim/v2/Users/" + Long.MAX_VALUE)))
            .andExpect(MockMvcResultMatchers.status()
                .isNotFound());

        assertNoAuditEvents();
    }

    @Test
    public void testReadingUsersRecordsNothing() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Users/" + userId)))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        assertNoAuditEvents();
    }

    @Test
    public void testRequestWithAnUnknownScimApiKeyRecordsNothing() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        mockMvc
            .perform(
                MockMvcRequestBuilders.delete("/api/scim/v2/Users/" + userId)
                    .header("Authorization", "Bearer unknown"))
            .andExpect(MockMvcResultMatchers.status()
                .isUnauthorized());

        assertThat(countUsers(TENANT_SCHEMA, "jane")).isEqualTo(1);

        assertNoAuditEvents();
    }

    @Test
    public void testNoGroupRequestReadsOrChangesTheAuthorities() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        assignAuthority(userId, findAuthorityId("ROLE_USER"));

        List<Map<String, Object>> authorities = getAuthorities();
        List<Long> authorityIds = findAuthorityIds(userId);

        assertThat(authorityIds).hasSize(1);

        clearInvocations(authorityRepository, authorityService);

        for (String displayName : List.of("ROLE_ADMIN", "ROLE_USER", "Finance")) {
            mockMvc
                .perform(
                    scimRequest(MockMvcRequestBuilders.get("/api/scim/v2/Groups"))
                        .param("filter", "displayName eq \"" + displayName + "\""))
                .andExpect(MockMvcResultMatchers.status()
                    .isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.totalResults")
                    .value(0));

            String groupPath = createGroup(displayName, userId);

            mockMvc.perform(scimRequest(MockMvcRequestBuilders.get(groupPath)))
                .andExpect(MockMvcResultMatchers.status()
                    .isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.members[0].value")
                    .value(String.valueOf(userId)));

            mockMvc
                .perform(
                    scimRequest(MockMvcRequestBuilders.put(groupPath))
                        .content(groupJson(displayName, userId)))
                .andExpect(MockMvcResultMatchers.status()
                    .isOk());
            mockMvc
                .perform(
                    scimRequest(MockMvcRequestBuilders.patch(groupPath))
                        .content(
                            patchOperationsJson(
                                "{\"op\": \"Remove\", \"path\": \"members[value eq \\\"" + userId + "\\\"]\"}," +
                                    "{\"op\": \"Add\", \"path\": \"members\", \"value\": [{\"value\": \"" + userId +
                                    "\"}]}")))
                .andExpect(MockMvcResultMatchers.status()
                    .isNoContent());

            assertThat(getAuthorities()).isEqualTo(authorities);
            assertThat(findAuthorityIds(userId)).isEqualTo(authorityIds);

            mockMvc.perform(scimRequest(MockMvcRequestBuilders.delete(groupPath)))
                .andExpect(MockMvcResultMatchers.status()
                    .isNoContent());

            assertThat(getAuthorities()).isEqualTo(authorities);
            assertThat(findAuthorityIds(userId)).isEqualTo(authorityIds);
        }

        verifyNoInteractions(authorityRepository, authorityService);
    }

    @Test
    public void testCreateGroupRecordsTheNumbersOfItsMembers() throws Exception {
        long userId = createUser("jane", "jane@example.com", true);

        String groupPath = createGroup("Finance", userId, userId + 1000);

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimGroupAuditEvents.SCIM_GROUP_CREATED);
        assertThat(auditEventRow.principal()).isEqualTo(SCIM_PRINCIPAL);
        assertThat(auditEventRow.data())
            .containsEntry("result", "SUCCESS")
            .containsEntry("groupId", StringUtils.substringAfterLast(groupPath, "/"))
            .containsEntry("name", "Finance")
            .containsEntry("addedMembers", "1")
            .containsEntry("removedMembers", "0")
            .containsEntry("skippedMembers", "1");
    }

    @Test
    public void testReplaceGroupRecordsTheChanges() throws Exception {
        long janeId = createUser("jane", "jane@example.com", true);
        long johnId = createUser("john", "john@example.com", true);

        String groupPath = createGroup("Finance", janeId);

        deleteAuditEvents();

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.put(groupPath))
                    .content(groupJson("Accounting", johnId)))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimGroupAuditEvents.SCIM_GROUP_UPDATED);
        assertThat(auditEventRow.data())
            .containsEntry("name", "Accounting")
            .containsEntry("previousName", "Finance")
            .containsEntry("addedMembers", "1")
            .containsEntry("removedMembers", "1")
            .containsEntry("skippedMembers", "0");
    }

    @Test
    public void testPatchGroupRecordsTheChanges() throws Exception {
        long janeId = createUser("jane", "jane@example.com", true);
        long johnId = createUser("john", "john@example.com", true);

        String groupPath = createGroup("Finance", janeId);

        deleteAuditEvents();

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.patch(groupPath))
                    .content(
                        patchOperationsJson(
                            "{\"op\": \"Remove\", \"path\": \"members\"}," +
                                "{\"op\": \"Add\", \"path\": \"members\", \"value\": [{\"value\": \"" + johnId +
                                "\"}, {\"value\": \"unknown\"}]}")))
            .andExpect(MockMvcResultMatchers.status()
                .isNoContent());

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimGroupAuditEvents.SCIM_GROUP_PATCHED);
        assertThat(auditEventRow.data())
            .containsEntry("name", "Finance")
            .doesNotContainKey("previousName")
            .containsEntry("addedMembers", "1")
            .containsEntry("removedMembers", "1")
            .containsEntry("skippedMembers", "1");
    }

    @Test
    public void testDeleteGroupRecordsItsNameOnce() throws Exception {
        String groupPath = createGroup("Finance");

        deleteAuditEvents();

        mockMvc.perform(scimRequest(MockMvcRequestBuilders.delete(groupPath)))
            .andExpect(MockMvcResultMatchers.status()
                .isNoContent());
        mockMvc.perform(scimRequest(MockMvcRequestBuilders.delete(groupPath)))
            .andExpect(MockMvcResultMatchers.status()
                .isNotFound());

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimGroupAuditEvents.SCIM_GROUP_DELETED);
        assertThat(auditEventRow.data())
            .containsEntry("groupId", StringUtils.substringAfterLast(groupPath, "/"))
            .containsEntry("name", "Finance");
    }

    @Test
    public void testCreateGroupWithATakenNameRecordsAnError() throws Exception {
        createGroup("Finance");

        deleteAuditEvents();

        mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.post("/api/scim/v2/Groups"))
                    .content(groupJson("FINANCE")))
            .andExpect(MockMvcResultMatchers.status()
                .isConflict())
            .andExpect(MockMvcResultMatchers.jsonPath("$.scimType")
                .value("uniqueness"));

        AuditEventRow auditEventRow = getSingleAuditEvent();

        assertThat(auditEventRow.eventType()).isEqualTo(ScimGroupAuditEvents.SCIM_GROUP_CREATED);
        assertThat(auditEventRow.data())
            .containsEntry("result", "ERROR")
            .containsEntry("name", "FINANCE");
    }

    @Test
    public void testReadingGroupsRecordsNothing() throws Exception {
        String groupPath = createGroup("Finance");

        deleteAuditEvents();

        for (String path : List.of("/api/scim/v2/Groups", groupPath)) {
            mockMvc.perform(scimRequest(MockMvcRequestBuilders.get(path)))
                .andExpect(MockMvcResultMatchers.status()
                    .isOk());
        }

        assertNoAuditEvents();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private void assignAuthority(long userId, long authorityId) {
        jdbcTemplate.update(
            "INSERT INTO " + TENANT_SCHEMA + ".user_authority (user_id, authority_id) VALUES (?, ?)", userId,
            authorityId);
    }

    private void assertNoAuditEvents() {
        assertThat(countAuditEvents(TENANT_SCHEMA)).isZero();
        assertThat(countAuditEvents(DEFAULT_SCHEMA)).isZero();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private Integer countAuditEvents(String schema) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + schema + ".persistent_audit_event", Integer.class);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private Integer countUsers(String schema, String login) {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM " + schema + ".\"user\" WHERE login = ?", Integer.class, login);
    }

    private String createGroup(String displayName, Long... memberIds) throws Exception {
        MvcResult mvcResult = mockMvc
            .perform(
                scimRequest(MockMvcRequestBuilders.post("/api/scim/v2/Groups"))
                    .content(groupJson(displayName, memberIds)))
            .andExpect(MockMvcResultMatchers.status()
                .isCreated())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        return JsonPath.read(response.getContentAsString(), "$.meta.location");
    }

    private long createUser(String login, String email, boolean activated) {
        AdminUserDTO adminUserDTO = new AdminUserDTO();

        adminUserDTO.setEmail(email);
        adminUserDTO.setExternalId(EXTERNAL_ID);
        adminUserDTO.setFirstName("Jane");
        adminUserDTO.setLastName("Doe");
        adminUserDTO.setLogin(login);

        User user = TenantContext.callWithTenantId(TENANT_ID, () -> {
            User createdUser = userService.create(adminUserDTO);

            return userService.bindIdentityProvider(createdUser.getId(), IDENTITY_PROVIDER_ID, email, activated);
        });

        return user.getId();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private void deleteAuditEvents() {
        jdbcTemplate.update("DELETE FROM " + TENANT_SCHEMA + ".persistent_audit_event_data");
        jdbcTemplate.update("DELETE FROM " + TENANT_SCHEMA + ".persistent_audit_event");
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private long findAuthorityId(String name) {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "SELECT id FROM " + TENANT_SCHEMA + ".authority WHERE name = ?", Long.class, name));
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<Long> findAuthorityIds(long userId) {
        return jdbcTemplate.queryForList(
            "SELECT authority_id FROM " + TENANT_SCHEMA + ".user_authority WHERE user_id = ? ORDER BY authority_id",
            Long.class, userId);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private String findUserColumn(long userId, String column) {
        return jdbcTemplate.queryForObject(
            "SELECT " + column + "::text FROM " + TENANT_SCHEMA + ".\"user\" WHERE id = ?", String.class, userId);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private Long findUserId(String login) {
        return jdbcTemplate.queryForObject(
            "SELECT id FROM " + TENANT_SCHEMA + ".\"user\" WHERE login = ?", Long.class, login);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<Map<String, Object>> getAuthorities() {
        return jdbcTemplate.queryForList("SELECT * FROM " + TENANT_SCHEMA + ".authority ORDER BY id");
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private AuditEventRow getSingleAuditEvent() {
        assertThat(countAuditEvents(DEFAULT_SCHEMA)).isZero();
        assertThat(countAuditEvents(TENANT_SCHEMA)).isEqualTo(1);

        Map<String, Object> auditEvent = jdbcTemplate.queryForMap(
            "SELECT id, event_type, principal FROM " + TENANT_SCHEMA + ".persistent_audit_event");

        Map<String, String> data = new HashMap<>();

        jdbcTemplate.query(
            "SELECT key, value FROM " + TENANT_SCHEMA
                + ".persistent_audit_event_data WHERE persistent_audit_event_id = ?",
            (RowCallbackHandler) resultSet -> data.put(resultSet.getString("key"), resultSet.getString("value")),
            auditEvent.get("id"));

        return new AuditEventRow((String) auditEvent.get("event_type"), (String) auditEvent.get("principal"), data);
    }

    private static String groupJson(String displayName, Long... memberIds) {
        String members = Arrays.stream(memberIds)
            .map(memberId -> "{\"value\": \"" + memberId + "\"}")
            .collect(Collectors.joining(","));

        return """
            { \
              "schemas": ["urn:ietf:params:scim:schemas:core:2.0:Group"], \
              "displayName": "%s", \
              "members": [%s] \
            } \
            """.formatted(displayName, members);
    }

    private static String patchJson(String operationBody) {
        return """
            { \
              "schemas": ["urn:ietf:params:scim:api:messages:2.0:PatchOp"], \
              "Operations": [{"op": "Replace", %s}] \
            } \
            """.formatted(operationBody);
    }

    private static String patchOperationsJson(String operations) {
        return """
            { \
              "schemas": ["urn:ietf:params:scim:api:messages:2.0:PatchOp"], \
              "Operations": [%s] \
            } \
            """.formatted(operations);
    }

    private static MockHttpServletRequestBuilder scimRequest(MockHttpServletRequestBuilder requestBuilder) {
        return requestBuilder.header("Authorization", "Bearer " + SCIM_API_KEY)
            .contentType(SCIM_JSON);
    }

    private static String userJson(
        String userName, String email, String givenName, String familyName, boolean active) {

        return userJson(userName, email, givenName, familyName, active, EXTERNAL_ID);
    }

    private static String userJson(
        String userName, String email, String givenName, String familyName, boolean active, String externalId) {

        return """
            { \
              "schemas": ["urn:ietf:params:scim:schemas:core:2.0:User"], \
              "externalId": "%s", \
              "userName": "%s", \
              "name": {"givenName": "%s", "familyName": "%s"}, \
              "emails": [{"value": "%s", "type": "work", "primary": true}], \
              "active": %s \
            } \
            """.formatted(externalId, userName, givenName, familyName, email, active);
    }

    private record AuditEventRow(String eventType, String principal, Map<String, String> data) {
    }

    @ComponentScan("com.bytechef.ee.platform.user.scim.web.rest")
    @EnableWebMvc
    @TestConfiguration(proxyBeanMethods = false)
    @Import({
        AuthorityServiceImpl.class, IdentityProviderServiceImpl.class, ScimGroupAuditMapper.class,
        ScimGroupFacade.class, ScimGroupServiceImpl.class, ScimUserAuditMapper.class, ScimUserFacade.class,
        ScimUserServiceImpl.class, UserCallback.class, UserServiceImpl.class
    })
    static class Config {

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager();
        }

        @Bean
        Encryption encryption() {
            return mock(Encryption.class);
        }

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder(4);
        }

        @Bean
        static BeanPostProcessor tenantSchemaDataSourceBeanPostProcessor() {
            return new BeanPostProcessor() {

                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof DataSource dataSource && !(bean instanceof TenantSchemaDataSource)) {
                        return new TenantSchemaDataSource(dataSource);
                    }

                    return bean;
                }
            };
        }
    }

    private static final class TenantSchemaDataSource extends BaseDataSource {

        private TenantSchemaDataSource(DataSource dataSource) {
            super(dataSource);
        }
    }
}
