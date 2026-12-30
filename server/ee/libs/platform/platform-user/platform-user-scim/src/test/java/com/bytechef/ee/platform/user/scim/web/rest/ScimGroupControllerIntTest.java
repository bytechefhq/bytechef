/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.web.rest;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.domain.ScimGroupMember;
import com.bytechef.ee.platform.user.domain.ScimGroupUpdate;
import com.bytechef.ee.platform.user.scim.facade.ScimGroupFacade;
import com.bytechef.ee.platform.user.scim.filter.ScimGroupFilter;
import com.bytechef.ee.platform.user.scim.model.ScimGroupResource;
import com.bytechef.ee.platform.user.scim.web.authentication.ScimClientAuthentication;
import com.bytechef.ee.platform.user.scim.web.rest.config.ScimRestTestConfiguration;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc(addFilters = false)
@ContextConfiguration(classes = ScimRestTestConfiguration.class)
@WebMvcTest(
    controllers = ScimGroupController.class,
    properties = {
        "bytechef.edition=ee", "bytechef.security.sso.enabled=true", "bytechef.tenant.mode=multi"
    })
class ScimGroupControllerIntTest {

    private static final String ERROR_SCHEMA = "urn:ietf:params:scim:api:messages:2.0:Error";
    private static final String GROUPS_PATH = "/api/scim/v2/Groups";
    private static final String GROUP_PATH = GROUPS_PATH + "/group-7";
    private static final long GROUP_ID = 7L;
    private static final long IDENTITY_PROVIDER_ID = 5L;
    private static final String LIST_RESPONSE_SCHEMA = "urn:ietf:params:scim:api:messages:2.0:ListResponse";
    private static final MediaType SCIM_JSON = MediaType.parseMediaType("application/scim+json");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ScimGroupFacade scimGroupFacade;

    @BeforeEach
    void beforeEach() {
        IdentityProvider identityProvider = new IdentityProvider();

        identityProvider.setId(IDENTITY_PROVIDER_ID);
        identityProvider.setName("Okta");

        setAuthentication(ScimClientAuthentication.of(identityProvider));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @CsvSource({
        "GET,''", "POST,''", "GET,/group-7", "PUT,/group-7", "PATCH,/group-7", "DELETE,/group-7"
    })
    void testARequestOfAnotherCallerIsUnauthorized(String method, String path) throws Exception {
        setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                "admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

        mockMvc.perform(
            request(HttpMethod.valueOf(method), GROUPS_PATH + path)
                .contentType(SCIM_JSON)
                .content("{\"displayName\":\"Finance\"}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.schemas[0]").value(ERROR_SCHEMA));

        verifyNoInteractions(scimGroupFacade);
    }

    @Test
    void testListGroupsReturnsTheGroupsWithTheirMembers() throws Exception {
        when(scimGroupFacade.getGroups(eq(IDENTITY_PROVIDER_ID), any(Pageable.class)))
            .thenReturn(
                new PageImpl<>(
                    List.of(createGroup(7L, "Finance"), createGroup(8L, "Sales")), new ScimOffsetPageRequest(2, 2),
                    4));
        when(scimGroupFacade.getMembers(IDENTITY_PROVIDER_ID, List.of(7L, 8L)))
            .thenReturn(List.of(new ScimGroupMember(7L, 11L, "anna@example.com")));

        mockMvc.perform(get(GROUPS_PATH + "?startIndex=3&count=2"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(SCIM_JSON))
            .andExpect(jsonPath("$.schemas[0]").value(LIST_RESPONSE_SCHEMA))
            .andExpect(jsonPath("$.totalResults").value(4))
            .andExpect(jsonPath("$.startIndex").value(3))
            .andExpect(jsonPath("$.itemsPerPage").value(2))
            .andExpect(jsonPath("$.Resources[0].id").value("group-7"))
            .andExpect(jsonPath("$.Resources[0].members[0].value").value("11"))
            .andExpect(jsonPath("$.Resources[0].members[0].display").value("anna@example.com"))
            .andExpect(jsonPath("$.Resources[1].displayName").value("Sales"))
            .andExpect(jsonPath("$.Resources[1].members", hasSize(0)));

        verify(scimGroupFacade).getGroups(IDENTITY_PROVIDER_ID, new ScimOffsetPageRequest(2, 2));
    }

    @Test
    void testListGroupsWithCountZeroReturnsOnlyTheTotal() throws Exception {
        when(scimGroupFacade.countGroups(IDENTITY_PROVIDER_ID)).thenReturn(4L);

        mockMvc.perform(get(GROUPS_PATH + "?count=0"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalResults").value(4))
            .andExpect(jsonPath("$.Resources", hasSize(0)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "members", "MEMBERS", "displayName, members", "urn:ietf:params:scim:schemas:core:2.0:Group:members"
    })
    void testMembersCanBeExcluded(String excludedAttributes) throws Exception {
        ScimGroup scimGroup = createGroup(GROUP_ID, "Finance");

        when(scimGroupFacade.fetchGroup(IDENTITY_PROVIDER_ID, GROUP_ID)).thenReturn(Optional.of(scimGroup));
        when(scimGroupFacade.getGroups(eq(IDENTITY_PROVIDER_ID), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(scimGroup)));
        when(scimGroupFacade.getGroups(IDENTITY_PROVIDER_ID, new ScimGroupFilter("Finance", null)))
            .thenReturn(List.of(scimGroup));

        mockMvc.perform(get(GROUP_PATH).param("excludedAttributes", excludedAttributes))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value("Finance"))
            .andExpect(jsonPath("$.members").doesNotExist());

        mockMvc.perform(get(GROUPS_PATH).param("excludedAttributes", excludedAttributes))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.Resources[0].displayName").value("Finance"))
            .andExpect(jsonPath("$.Resources[0].members").doesNotExist());

        mockMvc.perform(
            get(GROUPS_PATH).param("excludedAttributes", excludedAttributes)
                .param("filter", "displayName eq \"Finance\""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalResults").value(1))
            .andExpect(jsonPath("$.Resources[0].members").doesNotExist());

        verify(scimGroupFacade, never()).getMembers(anyLong(), any());
    }

    @Test
    void testListGroupsWithAFilterReadsTheMembersOfTheReturnedGroupsOnly() throws Exception {
        List<ScimGroup> scimGroups = LongStream.rangeClosed(1, 3)
            .mapToObj(id -> createGroup(id, "Group " + id))
            .toList();

        when(scimGroupFacade.getGroups(IDENTITY_PROVIDER_ID, new ScimGroupFilter(null, "ext-1")))
            .thenReturn(scimGroups);

        mockMvc.perform(
            get(GROUPS_PATH).param("filter", "externalId eq \"ext-1\"")
                .param("startIndex", "2")
                .param("count", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalResults").value(3))
            .andExpect(jsonPath("$.startIndex").value(2))
            .andExpect(jsonPath("$.itemsPerPage").value(1))
            .andExpect(jsonPath("$.Resources[0].id").value("group-2"));

        verify(scimGroupFacade).getMembers(IDENTITY_PROVIDER_ID, List.of(2L));
    }

    @Test
    void testAFilterWithoutAMatchReturnsAnEmptyList() throws Exception {
        mockMvc.perform(get(GROUPS_PATH).param("filter", "displayName eq \"unknown\""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalResults").value(0))
            .andExpect(jsonPath("$.Resources", hasSize(0)));
    }

    @Test
    void testAnUnsupportedFilterIsRefused() throws Exception {
        mockMvc.perform(get(GROUPS_PATH).param("filter", "displayName co \"Fin\""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.scimType").value("invalidFilter"));

        verifyNoInteractions(scimGroupFacade);
    }

    @Test
    void testCreateGroupReturnsTheCreatedGroup() throws Exception {
        when(scimGroupFacade.createGroup(eq(IDENTITY_PROVIDER_ID), any(ScimGroupResource.class)))
            .thenReturn(new ScimGroupUpdate(createGroup(GROUP_ID, "Finance"), 1, 0, 1));
        when(scimGroupFacade.getMembers(IDENTITY_PROVIDER_ID, List.of(GROUP_ID)))
            .thenReturn(List.of(new ScimGroupMember(GROUP_ID, 11L, "anna@example.com")));

        mockMvc.perform(
            post(GROUPS_PATH)
                .contentType(SCIM_JSON)
                .content(
                    "{\"schemas\":[\"" + ScimGroupResource.SCHEMA + "\"],\"displayName\":\"Finance\"," +
                        "\"externalId\":\"ext-Finance\",\"members\":[{\"value\":\"11\",\"display\":\"Anna\"}," +
                        "{\"value\":\"99\"}]}"))
            .andExpect(status().isCreated())
            .andExpect(content().contentTypeCompatibleWith(SCIM_JSON))
            .andExpect(jsonPath("$.schemas[0]").value(ScimGroupResource.SCHEMA))
            .andExpect(jsonPath("$.id").value("group-7"))
            .andExpect(jsonPath("$.externalId").value("ext-Finance"))
            .andExpect(jsonPath("$.displayName").value("Finance"))
            .andExpect(jsonPath("$.members", hasSize(1)))
            .andExpect(jsonPath("$.members[0].value").value("11"))
            .andExpect(jsonPath("$.meta.resourceType").value("Group"))
            .andExpect(jsonPath("$.meta.location").value(GROUP_PATH));
    }

    @ParameterizedTest
    @CsvSource({
        "POST,''", "PUT,/group-7"
    })
    void testAnInvalidGroupIsRefusedBeforeTheFacadeIsCalled(String method, String path) throws Exception {
        mockMvc.perform(
            request(HttpMethod.valueOf(method), GROUPS_PATH + path)
                .contentType(SCIM_JSON)
                .content("{\"members\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.scimType").value("invalidValue"));

        verifyNoInteractions(scimGroupFacade);
    }

    @ParameterizedTest
    @CsvSource({
        "POST,''", "PUT,/group-7"
    })
    void testANameThatIsTakenIsAConflict(String method, String path) throws Exception {
        when(scimGroupFacade.createGroup(anyLong(), any())).thenThrow(new DuplicateKeyException("duplicate"));
        when(scimGroupFacade.replaceGroup(anyLong(), anyLong(), any())).thenThrow(
            new DuplicateKeyException("duplicate"));

        mockMvc.perform(
            request(HttpMethod.valueOf(method), GROUPS_PATH + path)
                .contentType(SCIM_JSON)
                .content("{\"displayName\":\"Finance\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.scimType").value("uniqueness"))
            .andExpect(jsonPath("$.detail").value("A group with the same displayName already exists"));
    }

    @Test
    void testReplaceGroupReturnsTheGroup() throws Exception {
        when(scimGroupFacade.replaceGroup(eq(IDENTITY_PROVIDER_ID), eq(GROUP_ID), any()))
            .thenReturn(Optional.of(new ScimGroupUpdate(createGroup(GROUP_ID, "Finance"), 0, 0, 0)));

        mockMvc.perform(
            put(GROUP_PATH)
                .contentType(SCIM_JSON)
                .content("{\"displayName\":\"Finance\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value("group-7"))
            .andExpect(jsonPath("$.members", hasSize(0)));
    }

    @Test
    void testPatchGroupAnswersWithoutABody() throws Exception {
        when(scimGroupFacade.patchGroup(eq(IDENTITY_PROVIDER_ID), eq(GROUP_ID), any()))
            .thenReturn(Optional.of(new ScimGroupUpdate(createGroup(GROUP_ID, "Finance"), 1, 0, 0)));

        mockMvc.perform(
            patch(GROUP_PATH)
                .contentType(SCIM_JSON)
                .content(
                    "{\"Operations\":[{\"op\":\"Add\",\"path\":\"members\",\"value\":[{\"value\":\"11\"}]}]}"))
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));
    }

    @Test
    void testAnUnsupportedPatchIsRefusedBeforeTheFacadeIsCalled() throws Exception {
        mockMvc.perform(
            patch(GROUP_PATH)
                .contentType(SCIM_JSON)
                .content("{\"Operations\":[{\"op\":\"Replace\",\"path\":\"description\",\"value\":\"x\"}]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.scimType").value("invalidPath"));

        verifyNoInteractions(scimGroupFacade);
    }

    @Test
    void testAPatchToANameThatIsTakenIsAConflict() throws Exception {
        when(scimGroupFacade.patchGroup(anyLong(), anyLong(), any())).thenThrow(
            new DuplicateKeyException("duplicate"));

        mockMvc.perform(
            patch(GROUP_PATH)
                .contentType(SCIM_JSON)
                .content(
                    "{\"Operations\":[{\"op\":\"Replace\",\"path\":\"displayName\",\"value\":\"Sales\"}]}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.scimType").value("uniqueness"));
    }

    @Test
    void testDeleteGroupAnswersWithoutABody() throws Exception {
        when(scimGroupFacade.deleteGroup(IDENTITY_PROVIDER_ID, GROUP_ID)).thenReturn(true);

        mockMvc.perform(delete(GROUP_PATH))
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));
    }

    @ParameterizedTest
    @CsvSource({
        "GET,group-8", "PUT,group-8", "PATCH,group-8", "DELETE,group-8", "GET,group-x", "PUT,group-x",
        "PATCH,group-x", "DELETE,group-x", "GET,group-07", "PUT,group-07", "PATCH,group-07", "DELETE,group-07",
        "GET,group-", "GET,GROUP-7", "GET,group-99999999999999999999"
    })
    void testAMissingGroupIsNotFound(String method, String id) throws Exception {
        mockMvc.perform(
            request(HttpMethod.valueOf(method), GROUPS_PATH + "/" + id)
                .contentType(SCIM_JSON)
                .content(
                    "{\"displayName\":\"Finance\",\"Operations\":[{\"op\":\"remove\",\"path\":\"members\"}]}"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(SCIM_JSON))
            .andExpect(jsonPath("$.schemas[0]").value(ERROR_SCHEMA))
            .andExpect(jsonPath("$.detail").value("Group " + id + " not found"))
            .andExpect(jsonPath("$.status").value("404"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "GET", "PUT", "PATCH", "DELETE"
    })
    void testAnIdOfAGroupSavedBeforeTheUpgradeIsNotFound(String method) throws Exception {
        mockMvc.perform(
            request(HttpMethod.valueOf(method), GROUPS_PATH + "/" + GROUP_ID)
                .contentType(SCIM_JSON)
                .content(
                    "{\"displayName\":\"Finance\",\"Operations\":[{\"op\":\"remove\",\"path\":\"members\"}]}"))
            .andExpect(status().isNotFound());

        verifyNoInteractions(scimGroupFacade);
    }

    private static ScimGroup createGroup(long id, String displayName) {
        ScimGroup scimGroup = new ScimGroup();

        scimGroup.setDisplayName(displayName);
        scimGroup.setExternalId("ext-" + displayName);
        scimGroup.setId(id);
        scimGroup.setIdentityProviderId(IDENTITY_PROVIDER_ID);

        return scimGroup;
    }

    private static void setAuthentication(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }
}
