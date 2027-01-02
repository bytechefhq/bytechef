/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppDataTableRepositoryIntTest {

    @Autowired
    private AppDataTableRepository appDataTableRepository;

    @Autowired
    private AppInstanceRepository appInstanceRepository;

    @Autowired
    private AppRepository appRepository;

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();
    }

    @Test
    void testANeedIsUniquePerKeyAndInstance() {
        AppInstance appInstance = saveAppInstance("requests-app");

        appDataTableRepository.save(newAppDataTable(appInstance.getId(), "requests"));

        AppDataTable duplicate = newAppDataTable(appInstance.getId(), "requests");

        assertThatThrownBy(() -> appDataTableRepository.save(duplicate))
            .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void testSaveAndFindByKey() {
        AppInstance appInstance = saveAppInstance("requests-app");

        AppDataTable saved = appDataTableRepository.save(newAppDataTable(appInstance.getId(), "requests"));

        Optional<AppDataTable> foundOptional = appDataTableRepository.findByAppInstanceIdAndKeyAndNeedHash(
            appInstance.getId(), "requests", saved.getNeedHash());

        AppDataTable found = foundOptional.orElseThrow();
        Map<String, AppServerSetValue> serverSetValues = found.getServerSetValues();

        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getAppInstanceId()).isEqualTo(appInstance.getId());
        assertThat(found.getKey()).isEqualTo("requests");
        assertThat(found.getDataTableId()).isEqualTo(42L);
        assertThat(found.getOperations()).containsExactlyInAnyOrder(AppDataTableOperation.READ,
            AppDataTableOperation.CREATE);
        assertThat(found.getOwnerColumn()).isEqualTo("requester");
        assertThat(found.getWritableColumns()).containsExactly("item", "reason");
        assertThat(serverSetValues).containsOnlyKeys("status", "createdAt");

        AppServerSetValue status = serverSetValues.get("status");
        AppServerSetValue createdAt = serverSetValues.get("createdAt");

        assertThat(status).isEqualTo(new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"));
        assertThat(createdAt).isEqualTo(new AppServerSetValue(AppServerSetValueType.NOW, null));

        assertThat(appDataTableRepository.findAllByAppInstanceIdOrderById(appInstance.getId())).hasSize(1);
        assertThat(appDataTableRepository.findAllByAppInstanceIdAndKeyOrderById(appInstance.getId(), "missing"))
            .isEmpty();
    }

    private static AppDataTable newAppDataTable(long appInstanceId, String key) {
        TableNeed need = new TableNeed(
            "requests",
            Map.of(
                "requester", ColumnType.STRING, "item", ColumnType.STRING, "reason", ColumnType.STRING, "status",
                ColumnType.STRING, "createdat", ColumnType.DATE_TIME),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), "requester", List.of("item", "reason"),
            Map.of(
                "status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"),
                "createdAt", new AppServerSetValue(AppServerSetValueType.NOW, null)));

        return new AppDataTable(appInstanceId, key, 42L, JsonUtils.write(need), AppNeedRules.hash(need));
    }

    private AppInstance saveAppInstance(String name) {
        App app = appRepository.save(AppRepositoryIntTest.newApp(name));

        return appInstanceRepository.save(AppInstanceRepositoryIntTest.newAppInstance(app.getId(), null, null));
    }
}
