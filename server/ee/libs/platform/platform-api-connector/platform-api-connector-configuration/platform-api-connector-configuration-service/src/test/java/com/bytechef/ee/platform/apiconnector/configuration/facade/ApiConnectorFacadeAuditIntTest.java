/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.apiconnector.configuration.audit.ApiConnectorAuditEvents;
import com.bytechef.ee.platform.apiconnector.configuration.config.ApiConnectorAuditIntTestConfiguration;
import com.bytechef.ee.platform.apiconnector.configuration.config.ApiConnectorIntTestConfiguration;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.repository.ApiConnectorRepository;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.service.FileStorageService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = ApiConnectorIntTestConfiguration.class,
    properties = {
        "bytechef.audit.enabled=true", "bytechef.edition=ee"
    })
@Import({
    ApiConnectorAuditIntTestConfiguration.class, PostgreSQLContainerConfiguration.class
})
class ApiConnectorFacadeAuditIntTest {

    private static final String DEFINITIONS_DIRECTORY = "api_connectors/definitions";
    private static final String SPECIFICATIONS_DIRECTORY = "api_connectors/specifications";

    private static final String SPECIFICATION = """
        openapi: 3.0.0
        info:
          title: Pet Store
          description: Manages pets.
          version: 1.0.0
        servers:
          - url: https://api.example.com
        paths:
          /pets:
            get:
              operationId: listPets
              summary: List pets
              responses:
                '200':
                  description: The pets.
        """;

    @Autowired
    private ApiConnectorFacade apiConnectorFacade;

    @Autowired
    private ApiConnectorRepository apiConnectorRepository;

    @Autowired
    private FileStorageService fileStorageService;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @BeforeEach
    void beforeEach() {
        persistenceAuditEventRepository.deleteAll();

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "admin@localhost.com", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        apiConnectorRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();

        for (String directory : List.of(DEFINITIONS_DIRECTORY, SPECIFICATIONS_DIRECTORY)) {
            for (FileEntry fileEntry : fileStorageService.getFileEntries(directory)) {
                fileStorageService.deleteFile(directory, fileEntry);
            }
        }
    }

    @Test
    void testCreateRecordsTheConnectorIdAndName() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(ApiConnectorAuditEvents.API_CONNECTOR_CREATED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("admin@localhost.com");
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("apiConnectorId", String.valueOf(apiConnector.getId()))
            .containsEntry("name", "pet.store");
    }

    @Test
    void testUpdateRecordsTheConnectorIdAndName() {
        ApiConnector apiConnector = apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        persistenceAuditEventRepository.deleteAll();

        apiConnectorFacade.updateApiConnector(apiConnector.getId(), "pet-shop", null, SPECIFICATION, null);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(ApiConnectorAuditEvents.API_CONNECTOR_UPDATED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("apiConnectorId", String.valueOf(apiConnector.getId()))
            .containsEntry("name", "pet.shop");
    }

    private PersistentAuditEvent findSingleEvent() {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }
}
