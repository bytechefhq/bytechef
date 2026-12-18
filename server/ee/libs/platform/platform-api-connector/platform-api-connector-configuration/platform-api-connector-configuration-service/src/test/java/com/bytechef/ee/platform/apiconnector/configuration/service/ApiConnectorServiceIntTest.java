/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.apiconnector.configuration.config.ApiConnectorIntTestConfiguration;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.repository.ApiConnectorRepository;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = ApiConnectorIntTestConfiguration.class, properties = "bytechef.edition=ee")
class ApiConnectorServiceIntTest {

    @Autowired
    private ApiConnectorRepository apiConnectorRepository;

    @Autowired
    private ApiConnectorService apiConnectorService;

    @AfterEach
    void afterEach() {
        apiConnectorRepository.deleteAll();
    }

    @Test
    void testUpdatePersistsTheDefinitionIconAndTitle() {
        ApiConnector apiConnector = apiConnectorService.create(createApiConnector("old"));

        ApiConnector newApiConnector = createApiConnector("new");

        newApiConnector.setId(apiConnector.getId());
        newApiConnector.setVersion(apiConnector.getVersion());

        apiConnectorService.update(newApiConnector);

        ApiConnector updatedApiConnector = apiConnectorService.getApiConnector(apiConnector.getId());

        assertThat(updatedApiConnector.getDefinition()).isEqualTo(newApiConnector.getDefinition());
        assertThat(updatedApiConnector.getDescription()).isEqualTo("new description");
        assertThat(updatedApiConnector.getIcon()).isEqualTo("new icon");
        assertThat(updatedApiConnector.getName()).isEqualTo("new");
        assertThat(updatedApiConnector.getSpecification()).isEqualTo(newApiConnector.getSpecification());
        assertThat(updatedApiConnector.getTitle()).isEqualTo("new title");
        assertThat(updatedApiConnector.getVersion()).isEqualTo(apiConnector.getVersion() + 1);
    }

    @Test
    void testUpdateKeepsTheCallersVersionSoAConcurrentChangeIsDetected() {
        ApiConnector apiConnector = apiConnectorService.create(createApiConnector("old"));

        ApiConnector firstApiConnector = apiConnectorService.getApiConnector(apiConnector.getId());
        ApiConnector secondApiConnector = apiConnectorService.getApiConnector(apiConnector.getId());

        firstApiConnector.setTitle("first title");

        apiConnectorService.update(firstApiConnector);

        secondApiConnector.setTitle("second title");

        assertThatThrownBy(() -> apiConnectorService.update(secondApiConnector))
            .isInstanceOf(OptimisticLockingFailureException.class);

        ApiConnector storedApiConnector = apiConnectorService.getApiConnector(apiConnector.getId());

        assertThat(storedApiConnector.getTitle()).isEqualTo("first title");
    }

    private static ApiConnector createApiConnector(String name) {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setConnectorVersion(1);
        apiConnector.setDefinition(new FileEntry("definition.json", "file:///" + name + "-definition.json"));
        apiConnector.setDescription(name + " description");
        apiConnector.setIcon(name + " icon");
        apiConnector.setName(name);
        apiConnector.setSpecification(
            new FileEntry("specification.yaml", "file:///" + name + "-specification.yaml"));
        apiConnector.setTitle(name + " title");

        return apiConnector;
    }
}
