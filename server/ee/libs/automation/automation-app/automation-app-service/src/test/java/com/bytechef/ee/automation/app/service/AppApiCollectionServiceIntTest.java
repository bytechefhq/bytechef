/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.repository.AppApiCollectionRepository;
import com.bytechef.ee.automation.app.repository.AppInstanceRepository;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppApiCollectionServiceIntTest {

    private static final ApiCollectionNeed NEED = new ApiCollectionNeed("Orders", List.of("GET /orders"));

    @Autowired
    private AppApiCollectionRepository appApiCollectionRepository;

    @Autowired
    private AppApiCollectionService appApiCollectionService;

    @Autowired
    private AppInstanceRepository appInstanceRepository;

    @Autowired
    private AppRepository appRepository;

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();
    }

    @Test
    void testGetBindingsOrdersByKey() {
        AppInstance appInstance = saveAppInstance();

        appApiCollectionService.confirm(appInstance.getId(), "collection-30", NEED, 30L);
        appApiCollectionService.confirm(appInstance.getId(), "collection-10", NEED, 10L);
        appApiCollectionService.confirm(appInstance.getId(), "collection-20", NEED, 20L);

        assertThat(appApiCollectionService.getBindings(appInstance.getId()))
            .extracting(AppApiCollection::getApiCollectionId)
            .containsExactly(10L, 20L, 30L);
    }

    @Test
    void testDeleteBindingsRemovesOnlyTheBindingsOfTheInstance() {
        AppInstance appInstance = saveAppInstance();

        appApiCollectionService.confirm(appInstance.getId(), "collection-10", NEED, 10L);
        appApiCollectionService.confirm(appInstance.getId(), "collection-20", NEED, 20L);

        appApiCollectionService.deleteBindings(appInstance.getId());

        assertThat(appApiCollectionService.getBindings(appInstance.getId())).isEmpty();
        assertThat(appInstanceRepository.findById(appInstance.getId())).isPresent();
    }

    @Test
    void testDeletingAppCascades() {
        AppInstance appInstance = saveAppInstance();

        appApiCollectionService.confirm(appInstance.getId(), "collection-21", NEED, 21L);

        appRepository.deleteById(appInstance.getAppId());

        assertThat(appApiCollectionRepository.findAllByAppInstanceIdOrderById(appInstance.getId()))
            .isEmpty();
        assertThat(appApiCollectionRepository.findAllByApiCollectionId(21L)).isEmpty();
    }

    @Test
    void testConfirmKeepsEachNeedOfAKeyAndWithdrawRemovesOne() {
        AppInstance appInstance = saveAppInstance();
        ApiCollectionNeed widerNeed = new ApiCollectionNeed("Orders", List.of("GET /orders", "POST /orders"));

        AppApiCollection first = appApiCollectionService.confirm(appInstance.getId(), "orders", NEED, 10L);
        AppApiCollection second = appApiCollectionService.confirm(appInstance.getId(), "orders", widerNeed, 11L);
        AppApiCollection again = appApiCollectionService.confirm(appInstance.getId(), "orders", NEED, 12L);

        assertThat(again.getId()).isEqualTo(first.getId());
        assertThat(appApiCollectionService.getConfirmedRows(appInstance.getId()))
            .extracting(AppApiCollection::getApiCollectionId)
            .containsExactly(12L, 11L);
        assertThat(appApiCollectionService.getBindings(appInstance.getId()))
            .extracting(AppApiCollection::getId)
            .containsExactly(second.getId());

        assertThat(appApiCollectionService.withdraw(appInstance.getId(), "orders", second.getNeedHash())).isTrue();

        assertThat(appApiCollectionService.getConfirmedRows(appInstance.getId()))
            .extracting(AppApiCollection::getId)
            .containsExactly(first.getId());
        assertThat(appApiCollectionService.withdraw(appInstance.getId(), "orders", again.getNeedHash())).isTrue();
        assertThat(appApiCollectionService.getConfirmedRows(appInstance.getId())).isEmpty();
    }

    private AppInstance saveAppInstance() {
        App app = new App();

        app.setUuid(UUID.randomUUID()
            .toString());
        app.setName("crm-dashboard");
        app.setProjectId(1L);
        app.setOwnerUserId(1L);

        App savedApp = appRepository.save(app);

        AppInstance appInstance = new AppInstance();

        appInstance.setUuid(UUID.randomUUID()
            .toString());
        appInstance.setAppId(savedApp.getId());
        appInstance.setOwnerUserId(1L);
        appInstance.setHostingTarget(AppHostingTarget.VERCEL);

        return appInstanceRepository.save(appInstance);
    }
}
