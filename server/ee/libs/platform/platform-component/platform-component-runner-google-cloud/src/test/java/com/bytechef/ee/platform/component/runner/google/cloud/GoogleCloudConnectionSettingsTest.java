/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.component.ComponentConnection;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 * @version ee
 */
class GoogleCloudConnectionSettingsTest {

    @Test
    void testTheProjectDefaultsToTheServiceAccounts() {
        GoogleCloudConnectionSettings connectionSettings = settings(GoogleCloudTestSupport.connection());

        connectionSettings.validate();

        assertThat(connectionSettings.projectId()).isEqualTo("acme-project");
        assertThat(connectionSettings.credentials()
            .getClientEmail()).isEqualTo("runner@acme-project.iam.gserviceaccount.com");
    }

    @Test
    void testAConfiguredProjectWins() {
        assertThat(
            settings(
                Map.of("serviceAccountKey", GoogleCloudTestSupport.serviceAccountKey(), "projectId", " other-project "))
                    .projectId()).isEqualTo("other-project");
    }

    @Test
    void testAProjectThatWouldChangeTheRequestPathIsRejected() {
        GoogleCloudConnectionSettings connectionSettings = settings(
            Map.of("serviceAccountKey", GoogleCloudTestSupport.serviceAccountKey(), "projectId", "a/../../b"));

        assertThatThrownBy(connectionSettings::validate).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("project ID");
    }

    @Test
    void testAnUnreadableKeyIsReportedWithoutQuotingIt() {
        assertThatThrownBy(() -> settings(Map.of()).validate()).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("service account key");
        assertThatThrownBy(() -> settings(Map.of("serviceAccountKey", "{\"secret-part\"")).validate())
            .isInstanceOf(IllegalArgumentException.class)
            .hasNoCause()
            .satisfies(exception -> assertThat(exception.getMessage()).doesNotContain("secret-part"));
    }

    @Test
    void testToStringHidesTheKey() {
        assertThat(settings(GoogleCloudTestSupport.connection()).toString()).doesNotContain("PRIVATE");
    }

    private static GoogleCloudConnectionSettings settings(Map<String, Object> parameters) {
        return GoogleCloudConnectionSettings.of(new ComponentConnection("googleCloud", 1, 1L, parameters, null));
    }
}
