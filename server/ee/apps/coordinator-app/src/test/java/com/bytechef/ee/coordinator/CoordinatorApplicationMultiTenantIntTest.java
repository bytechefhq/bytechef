/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.coordinator;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.tenant.remote.client.service.RemoteTenantServiceClient;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.testcontainers.RedisContainerConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(properties = "bytechef.tenant.mode=multi")
@EnableAutoConfiguration
@Import(RedisContainerConfiguration.class)
public class CoordinatorApplicationMultiTenantIntTest {

    @Autowired
    private TenantService tenantService;

    @Test
    void testContextLoadsWithRemoteTenantServiceBinding() {
        assertThat(tenantService).isInstanceOf(RemoteTenantServiceClient.class);
    }
}
