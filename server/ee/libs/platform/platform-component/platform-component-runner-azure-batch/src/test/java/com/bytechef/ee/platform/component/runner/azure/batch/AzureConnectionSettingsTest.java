/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.component.ComponentConnection;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 * @version ee
 */
class AzureConnectionSettingsTest {

    @Test
    void testAddresses() {
        AzureConnectionSettings connectionSettings = settings(AzureTestSupport.connection());

        connectionSettings.validateBatch();

        assertThat(connectionSettings.batchAccountEndpoint()).isEqualTo("https://acme.westeurope.batch.azure.com");
        assertThat(connectionSettings.batchAccountName()).isEqualTo("acme");
        assertThat(connectionSettings.storageEndpoint()).isEqualTo("https://acmestorage.blob.core.windows.net");
    }

    @ParameterizedTest
    @CsvSource({
        "batchAccountEndpoint,http://acme.westeurope.batch.azure.com,https://",
        "batchAccountEndpoint,'',https://",
        "batchAccountKey,not base64!,Batch account key",
        "storageAccountName,Acme/other,storage account name",
        "storageAccountKey,'',storage account key",
        "storageEndpoint,http://acme.blob,storage endpoint"
    })
    void testValidateNamesWhatIsWrong(String name, String value, String message) {
        Map<String, Object> parameters = AzureTestSupport.connection();

        parameters.put(name, value);

        assertThatThrownBy(() -> settings(parameters).validateBatch()).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(message);
    }

    @Test
    void testToStringHidesTheKeys() {
        assertThat(settings(AzureTestSupport.connection()).toString())
            .doesNotContain(AzureTestSupport.key("batch-key"), AzureTestSupport.key("storage-key"));
    }

    private static AzureConnectionSettings settings(Map<String, Object> parameters) {
        return AzureConnectionSettings.of(new ComponentConnection("azure", 1, 1L, parameters, null));
    }
}
