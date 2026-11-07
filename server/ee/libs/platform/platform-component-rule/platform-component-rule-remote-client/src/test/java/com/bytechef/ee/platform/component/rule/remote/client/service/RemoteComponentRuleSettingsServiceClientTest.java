/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteComponentRuleSettingsServiceClientTest {

    private static final String SETTINGS_JSON = """
        {"observeMode": true, "approvalExpiresInHours": 24}""";
    private static final String SETTINGS_URL =
        "http://configuration-app/remote/component-rule-settings-service/get-settings";

    private MockRestServiceServer mockRestServiceServer;
    private RemoteComponentRuleSettingsServiceClient remoteComponentRuleSettingsServiceClient;

    @BeforeEach
    void beforeEach() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        remoteComponentRuleSettingsServiceClient = new RemoteComponentRuleSettingsServiceClient(
            new LoadBalancedRestClient(restClientBuilder));
    }

    @Test
    void testGetSettingsOfAWorkspace() {
        mockRestServiceServer.expect(requestTo(SETTINGS_URL + "?workspaceId=3"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess(SETTINGS_JSON, MediaType.APPLICATION_JSON));

        assertThat(remoteComponentRuleSettingsServiceClient.getSettings(3L))
            .isEqualTo(new ComponentRuleSettings(true, 24));

        mockRestServiceServer.verify();
    }

    @Test
    void testGetSettingsWithoutAWorkspaceSendsNoWorkspaceId() {
        mockRestServiceServer.expect(requestTo(SETTINGS_URL))
            .andRespond(withSuccess(SETTINGS_JSON, MediaType.APPLICATION_JSON));

        assertThat(remoteComponentRuleSettingsServiceClient.getSettings(null))
            .isEqualTo(new ComponentRuleSettings(true, 24));

        mockRestServiceServer.verify();
    }

    @Test
    void testGetSettingsFallsBackToTheDefaultWhenTheRequestFails() {
        mockRestServiceServer.expect(requestTo(SETTINGS_URL + "?workspaceId=3"))
            .andRespond(withServerError());

        assertThat(remoteComponentRuleSettingsServiceClient.getSettings(3L)).isEqualTo(ComponentRuleSettings.DEFAULT);
    }
}
