/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.openquestion.config;

import static org.mockito.Mockito.mock;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.execution.token.ApprovalTokensImpl;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.tenant.sql.BaseDataSource;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;

/**
 * @author Ivica Cardic
 */
@ComponentScan(basePackages = "com.bytechef.platform.openquestion")
@Import(LiquibaseConfiguration.class)
@EnableAutoConfiguration
@Configuration
public class OpenQuestionIntTestConfiguration {

    private static final String SIGNING_SECRET = "approval-token-secret-key-0001!!";

    @Bean
    ApprovalTokens approvalTokens() {
        byte[] secret = SIGNING_SECRET.getBytes(StandardCharsets.UTF_8);

        return new ApprovalTokensImpl(
            Clock.systemUTC(), EncodingUtils.base64EncodeToString(secret), List.of(), Duration.ofDays(1),
            Duration.ofMinutes(1), true);
    }

    @Bean
    TenantService tenantService() {
        return mock(TenantService.class);
    }

    @Bean
    static BeanPostProcessor tenantDataSourceBeanPostProcessor() {
        return new BeanPostProcessor() {

            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof DataSource dataSource && !(bean instanceof TenantDataSource)) {
                    return new TenantDataSource(dataSource);
                }

                return bean;
            }
        };
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class OpenQuestionIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {
    }

    private static final class TenantDataSource extends BaseDataSource {

        private TenantDataSource(DataSource dataSource) {
            super(dataSource);
        }
    }
}
