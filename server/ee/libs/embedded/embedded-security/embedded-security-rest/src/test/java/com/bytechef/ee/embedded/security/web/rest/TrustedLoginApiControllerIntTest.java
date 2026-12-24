/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.facade.SigningKeyFacade;
import com.bytechef.ee.embedded.security.facade.TrustedLoginFacade;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc(addFilters = false)
@ContextConfiguration(classes = TrustedLoginApiControllerIntTest.TrustedLoginRestTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(TrustedLoginApiController.class)
class TrustedLoginApiControllerIntTest {

    private static final String REQUEST_BODY = """
        {
            "environmentId": 1,
            "externalUserIdClaim": "company_id",
            "issuerUri": "https://login.example.test",
            "name": "Customer login"
        }
        """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SigningKeyFacade signingKeyFacade;

    @MockitoBean
    private TrustedLoginFacade trustedLoginFacade;

    @Test
    void testCreateTrustedLogin() throws Exception {
        when(trustedLoginFacade.create(any())).thenReturn(createTrustedLogin());

        mockMvc.perform(
            MockMvcRequestBuilders.post("/internal/trusted-logins")
                .contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST_BODY))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.id")
                .value(7));

        ArgumentCaptor<TrustedLogin> trustedLoginArgumentCaptor = ArgumentCaptor.forClass(TrustedLogin.class);

        verify(trustedLoginFacade).create(trustedLoginArgumentCaptor.capture());

        TrustedLogin trustedLogin = trustedLoginArgumentCaptor.getValue();

        assertThat(trustedLogin.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(trustedLogin.getExternalUserIdClaim()).isEqualTo("company_id");
        assertThat(trustedLogin.getIssuerUri()).isEqualTo("https://login.example.test");
        assertThat(trustedLogin.getName()).isEqualTo("Customer login");
    }

    @Test
    void testCreateTrustedLoginRequiresTheEnvironment() throws Exception {
        mockMvc.perform(
            MockMvcRequestBuilders.post("/internal/trusted-logins")
                .contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST_BODY.replace("\"environmentId\": 1,", "")))
            .andExpect(MockMvcResultMatchers.status()
                .isBadRequest());

        verify(trustedLoginFacade, never()).create(any());
    }

    @Test
    void testDeleteTrustedLogin() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/internal/trusted-logins/7"))
            .andExpect(MockMvcResultMatchers.status()
                .isNoContent());

        verify(trustedLoginFacade).delete(7L);
    }

    @Test
    void testGetTrustedLogins() throws Exception {
        when(trustedLoginFacade.getTrustedLogins(1L)).thenReturn(List.of(createTrustedLogin()));

        mockMvc.perform(MockMvcRequestBuilders.get("/internal/trusted-logins?environmentId=1"))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$[0].environmentId")
                .value(1))
            .andExpect(MockMvcResultMatchers.jsonPath("$[0].externalUserIdClaim")
                .value("company_id"))
            .andExpect(MockMvcResultMatchers.jsonPath("$[0].issuerUri")
                .value("https://login.example.test"));
    }

    @Test
    void testUpdateTrustedLoginTakesTheIdFromThePath() throws Exception {
        when(trustedLoginFacade.update(any())).thenReturn(createTrustedLogin());

        mockMvc.perform(
            MockMvcRequestBuilders.put("/internal/trusted-logins/7")
                .contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST_BODY))
            .andExpect(MockMvcResultMatchers.status()
                .isOk());

        ArgumentCaptor<TrustedLogin> trustedLoginArgumentCaptor = ArgumentCaptor.forClass(TrustedLogin.class);

        verify(trustedLoginFacade).update(trustedLoginArgumentCaptor.capture());

        TrustedLogin trustedLogin = trustedLoginArgumentCaptor.getValue();

        assertThat(trustedLogin.getId()).isEqualTo(7L);
    }

    private static TrustedLogin createTrustedLogin() {
        TrustedLogin trustedLogin = new TrustedLogin();

        trustedLogin.setEnvironment(Environment.STAGING);
        trustedLogin.setExternalUserIdClaim("company_id");
        trustedLogin.setId(7L);
        trustedLogin.setIssuerUri("https://login.example.test");
        trustedLogin.setName("Customer login");

        return trustedLogin;
    }

    @ComponentScan(basePackages = {
        "com.bytechef.ee.embedded.security.web.rest",
        "com.bytechef.platform.configuration.web.rest.adapter",
        "com.bytechef.platform.configuration.web.rest.mapper",
        "com.bytechef.web.rest.mapper"
    })
    @Configuration
    static class TrustedLoginRestTestConfiguration {
    }
}
