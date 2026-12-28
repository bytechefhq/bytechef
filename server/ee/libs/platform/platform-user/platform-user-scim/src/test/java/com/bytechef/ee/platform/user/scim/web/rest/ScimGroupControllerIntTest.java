/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.web.rest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.platform.user.scim.web.rest.config.ScimRestTestConfiguration;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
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
    private static final String LIST_RESPONSE_SCHEMA = "urn:ietf:params:scim:api:messages:2.0:ListResponse";
    private static final MediaType SCIM_JSON = MediaType.parseMediaType("application/scim+json");

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {
        "", "?startIndex=1&count=100", "?filter=displayName%20eq%20%22ROLE_ADMIN%22"
    })
    void testListGroupsReturnsNoResources(String query) throws Exception {
        mockMvc.perform(get(URI.create(GROUPS_PATH + query)))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(SCIM_JSON))
            .andExpect(jsonPath("$.schemas[0]").value(LIST_RESPONSE_SCHEMA))
            .andExpect(jsonPath("$.totalResults").value(0))
            .andExpect(jsonPath("$.Resources.length()").value(0));
    }

    @Test
    void testGetGroupReturnsNotFound() throws Exception {
        mockMvc.perform(get(GROUPS_PATH + "/1"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(SCIM_JSON))
            .andExpect(jsonPath("$.schemas[0]").value(ERROR_SCHEMA))
            .andExpect(jsonPath("$.status").value("404"));
    }

    @ParameterizedTest
    @CsvSource({
        "POST,''", "PUT,/1", "PATCH,/1", "DELETE,/1"
    })
    void testGroupWritesAreNotImplemented(String method, String path) throws Exception {
        mockMvc.perform(
            request(HttpMethod.valueOf(method), GROUPS_PATH + path)
                .contentType(SCIM_JSON)
                .content("{\"displayName\":\"ROLE_ADMIN\",\"members\":[{\"value\":\"1\"}]}"))
            .andExpect(status().isNotImplemented())
            .andExpect(content().contentTypeCompatibleWith(SCIM_JSON))
            .andExpect(jsonPath("$.schemas[0]").value(ERROR_SCHEMA))
            .andExpect(jsonPath("$.status").value("501"));
    }
}
