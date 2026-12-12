/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.audit.aspect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.apiconnector.configuration.audit.ApiConnectorAuditEvents;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacadeImpl;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorGenerationJobService;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.ee.platform.audit.config.AuditIntTestConfiguration;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.apiconnector.file.storage.ApiConnectorFileStorage;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = AuditIntTestConfiguration.class)
@ActiveProfiles("testint")
@Import({
    ApiConnectorAuditIntTest.ApiConnectorFacadeConfiguration.class, PostgreSQLContainerConfiguration.class
})
class ApiConnectorAuditIntTest {

    private static final long API_CONNECTOR_ID = 7L;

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

    @MockitoBean
    private ApiConnectorFileStorage apiConnectorFileStorage;

    @MockitoBean
    private ApiConnectorService apiConnectorService;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @BeforeEach
    void beforeEach() {
        persistenceAuditEventRepository.deleteAll();

        when(apiConnectorFileStorage.storeApiConnectorDefinition(anyString(), anyString()))
            .thenReturn(new FileEntry("definition.json", "file:///definition.json"));
        when(apiConnectorFileStorage.storeApiConnectorSpecification(anyString(), anyString()))
            .thenReturn(new FileEntry("specification.yaml", "file:///specification.yaml"));
        when(apiConnectorService.create(any())).thenAnswer(invocation -> {
            ApiConnector apiConnector = invocation.getArgument(0);

            apiConnector.setId(API_CONNECTOR_ID);

            return apiConnector;
        });
        when(apiConnectorService.update(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "admin@localhost.com", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCreateRecordsTheConnectorIdAndName() {
        apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION);

        PersistentAuditEvent persistentAuditEvent = findSingle();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(ApiConnectorAuditEvents.API_CONNECTOR_CREATED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("admin@localhost.com");
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("apiConnectorId", String.valueOf(API_CONNECTOR_ID))
            .containsEntry("name", "pet.store");
    }

    @Test
    void testUpdateRecordsTheConnectorIdAndName() {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setId(API_CONNECTOR_ID);
        apiConnector.setName("pet.store");

        when(apiConnectorService.getApiConnector(API_CONNECTOR_ID)).thenReturn(apiConnector);

        apiConnectorFacade.updateApiConnector(API_CONNECTOR_ID, "pet-shop", null, SPECIFICATION, null);

        PersistentAuditEvent persistentAuditEvent = findSingle();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(ApiConnectorAuditEvents.API_CONNECTOR_UPDATED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("apiConnectorId", String.valueOf(API_CONNECTOR_ID))
            .containsEntry("name", "pet.shop");
    }

    private PersistentAuditEvent findSingle() {
        Page<PersistentAuditEvent> page =
            persistenceAuditEventRepository.findAllFiltered(AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }

    @Configuration
    static class ApiConnectorFacadeConfiguration {

        @Bean
        ApiConnectorFacade apiConnectorFacade(
            ApiConnectorFileStorage apiConnectorFileStorage, ApiConnectorService apiConnectorService) {

            return new ApiConnectorFacadeImpl(
                null, apiConnectorFileStorage, null, mock(ApiConnectorGenerationJobService.class),
                apiConnectorService);
        }
    }
}
