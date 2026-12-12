/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.repository.ApiConnectorRepository;
import com.bytechef.file.storage.domain.FileEntry;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ApiConnectorServiceTest {

    private final ApiConnectorRepository apiConnectorRepository = mock(ApiConnectorRepository.class);
    private final ApiConnectorService apiConnectorService = new ApiConnectorServiceImpl(apiConnectorRepository);

    @Test
    void testUpdatePersistsTheDefinitionIconAndTitle() {
        ApiConnector persistedApiConnector = createApiConnector("old");

        when(apiConnectorRepository.findById(1L)).thenReturn(Optional.of(persistedApiConnector));
        when(apiConnectorRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ApiConnector apiConnector = createApiConnector("new");

        ApiConnector updatedApiConnector = apiConnectorService.update(apiConnector);

        assertThat(updatedApiConnector.getDefinition()).isEqualTo(apiConnector.getDefinition());
        assertThat(updatedApiConnector.getDescription()).isEqualTo("new description");
        assertThat(updatedApiConnector.getIcon()).isEqualTo("new icon");
        assertThat(updatedApiConnector.getName()).isEqualTo("new");
        assertThat(updatedApiConnector.getSpecification()).isEqualTo(apiConnector.getSpecification());
        assertThat(updatedApiConnector.getTitle()).isEqualTo("new title");
    }

    @Test
    void testUpdateKeepsTheCallersVersionSoAConcurrentChangeIsDetected() {
        ApiConnector persistedApiConnector = createApiConnector("old");

        persistedApiConnector.setVersion(4);

        when(apiConnectorRepository.findById(1L)).thenReturn(Optional.of(persistedApiConnector));
        when(apiConnectorRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ApiConnector apiConnector = createApiConnector("new");

        apiConnector.setVersion(3);

        ApiConnector updatedApiConnector = apiConnectorService.update(apiConnector);

        assertThat(updatedApiConnector.getVersion()).isEqualTo(3);
    }

    private static ApiConnector createApiConnector(String name) {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setDefinition(new FileEntry("definition.json", "file:///" + name + "-definition.json"));
        apiConnector.setDescription(name + " description");
        apiConnector.setIcon(name + " icon");
        apiConnector.setId(1L);
        apiConnector.setName(name);
        apiConnector.setSpecification(
            new FileEntry("specification.yaml", "file:///" + name + "-specification.yaml"));
        apiConnector.setTitle(name + " title");

        return apiConnector;
    }
}
