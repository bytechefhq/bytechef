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
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppOperationType;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppConnectionRepositoryIntTest {

    @Autowired
    private AppConnectionRepository appConnectionRepository;

    @Autowired
    private AppInstanceRepository appInstanceRepository;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM connection");
    }

    @Test
    void roundTripsANeedAndFindsByAppBindingKeyAndConnection() {
        AppInstance appInstance = saveAppInstance("crm-dashboard");
        long connectionId = insertConnection("slack");

        AppConnection appConnection = newBinding(
            appInstance, connectionId, "sales-slack",
            new ConnectionNeed(
                "slack", 1, List.of("send_message", "list_channels"), List.of("SEND_MESSAGE"), true,
                List.of("GET", "POST")));

        AppConnection saved = appConnectionRepository.save(appConnection);

        AppConnection found = appConnectionRepository.findById(saved.getId())
            .orElseThrow();

        assertThat(found.getAppInstanceId()).isEqualTo(appInstance.getId());
        assertThat(found.getConnectionId()).isEqualTo(connectionId);
        assertThat(found.getBindingKey()).isEqualTo("sales-slack");
        assertThat(found.getNeedHash()).isEqualTo(saved.getNeedHash());
        assertThat(found.isProxyEnabled()).isTrue();
        assertThat(found.getProxyAllowedMethodList()).containsExactly("GET", "POST");
        assertThat(found.getOperationNames(AppOperationType.ACTION)).containsExactly("list_channels", "send_message");
        assertThat(found.getOperationNames(AppOperationType.TOOL)).containsExactly("SEND_MESSAGE");
        assertThat(found.allows(AppOperationType.ACTION, "send_message")).isTrue();
        assertThat(found.allows(AppOperationType.TOOL, "send_message")).isFalse();
        assertThat(found.allows(AppOperationType.ACTION, "delete_channel")).isFalse();

        appConnectionRepository.save(
            newBinding(
                appInstance, connectionId, "sales-slack",
                new ConnectionNeed("slack", 1, List.of("send_message"), List.of(), false, List.of())));
        appConnectionRepository.save(
            newBinding(
                appInstance, connectionId, "alerts-slack",
                new ConnectionNeed("slack", 1, List.of(), List.of(), false, List.of())));

        assertThat(appConnectionRepository.findAllByAppInstanceIdOrderById(appInstance.getId()))
            .extracting(AppConnection::getBindingKey)
            .containsExactly("sales-slack", "sales-slack", "alerts-slack");
        assertThat(
            appConnectionRepository.findAllByAppInstanceIdAndBindingKeyOrderById(appInstance.getId(), "sales-slack"))
                .hasSize(2);
        assertThat(
            appConnectionRepository.findByAppInstanceIdAndBindingKeyAndNeedHash(
                appInstance.getId(), "sales-slack", saved.getNeedHash())).get()
                    .extracting(AppConnection::getId)
                    .isEqualTo(saved.getId());
        assertThat(appConnectionRepository.findAllByConnectionId(connectionId)).hasSize(3);
        assertThat(appConnectionRepository.findAllByConnectionId(connectionId + 1000)).isEmpty();
    }

    @Test
    void aKeyHoldsEachNeedOnce() {
        AppInstance appInstance = saveAppInstance("crm-dashboard");
        long connectionId = insertConnection("slack");
        ConnectionNeed need = new ConnectionNeed("slack", 1, List.of("send_message"), List.of(), false, List.of());

        appConnectionRepository.save(newBinding(appInstance, connectionId, "sales-slack", need));

        AppConnection duplicate = newBinding(appInstance, connectionId, "sales-slack", need);

        assertThatThrownBy(() -> appConnectionRepository.save(duplicate))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingTheAppCascadesBindings() {
        AppInstance appInstance = saveAppInstance("crm-dashboard");
        AppConnection saved = appConnectionRepository.save(
            newBinding(
                appInstance, insertConnection("slack"), "sales-slack",
                new ConnectionNeed("slack", 1, List.of("send_message"), List.of(), false, List.of())));

        appRepository.deleteById(appInstance.getAppId());

        assertThat(appConnectionRepository.findById(saved.getId())).isEmpty();
    }

    @Test
    void deletingABoundConnectionIsRefused() {
        AppInstance appInstance = saveAppInstance("crm-dashboard");
        long connectionId = insertConnection("slack");

        appConnectionRepository.save(
            newBinding(
                appInstance, connectionId, "sales-slack",
                new ConnectionNeed("slack", 1, List.of(), List.of(), false, List.of())));

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM connection WHERE id = ?", connectionId))
            .isInstanceOf(DataIntegrityViolationException.class)
            .hasMessageContaining("fk_app_connection_connection");
    }

    private long insertConnection(String componentName) {
        Long connectionId = jdbcTemplate.queryForObject(
            """
                INSERT INTO connection (
                    name, component_name, environment, connection_version, parameters, credential_status, type,
                    created_date, created_by, last_modified_date, last_modified_by, version
                ) VALUES (?, ?, 2, 1, '{}', 0, 0, now(), 'test', now(), 'test', 0)
                RETURNING id
                """,
            Long.class, componentName + " connection", componentName);

        return Objects.requireNonNull(connectionId);
    }

    private static AppConnection newBinding(
        AppInstance appInstance, long connectionId, String bindingKey, ConnectionNeed need) {

        AppConnection appConnection = new AppConnection();

        appConnection.setAppInstanceId(appInstance.getId());
        appConnection.setConnectionId(connectionId);
        appConnection.setBindingKey(bindingKey);
        appConnection.setNeed(JsonUtils.write(need), AppNeedRules.hash(need));

        return appConnection;
    }

    private AppInstance saveAppInstance(String name) {
        App app = appRepository.save(AppRepositoryIntTest.newApp(name));

        return appInstanceRepository.save(AppInstanceRepositoryIntTest.newAppInstance(app.getId(), null, null));
    }
}
