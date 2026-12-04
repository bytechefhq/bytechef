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

package com.bytechef.platform.ai.model.catalog.config;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.model.catalog.ModelCatalog;
import com.bytechef.platform.ai.model.catalog.modelsdev.ModelsDevRefresher;
import com.bytechef.platform.ai.model.catalog.modelsdev.ModelsDevSnapshotLoader;
import com.bytechef.platform.ai.model.catalog.service.ModelCatalogImpl;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@AutoConfiguration
public class ModelCatalogConfiguration {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

    @Bean
    ModelCatalog modelCatalog(ModelsDevSnapshotLoader modelsDevSnapshotLoader) {
        return new ModelCatalogImpl(modelsDevSnapshotLoader);
    }

    @Bean
    ModelsDevSnapshotLoader modelsDevSnapshotLoader() {
        return new ModelsDevSnapshotLoader();
    }

    @Bean
    @ConditionalOnProperty(
        prefix = "bytechef.ai.model-catalog.refresh", name = "enabled", havingValue = "true",
        matchIfMissing = true)
    ModelsDevRefresher modelsDevRefresher(
        ModelCatalog modelCatalog, ApplicationProperties applicationProperties) {

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.ModelCatalog.Refresh refresh = ai.getModelCatalog()
            .getRefresh();

        String url = refresh.getUrl();

        RestClient restClient = RestClient.builder()
            .requestFactory(modelsDevRequestFactory())
            .build();

        return new ModelsDevRefresher(
            modelCatalog,
            () -> restClient.get()
                .uri(url)
                .retrieve()
                .body(byte[].class));
    }

    private static JdkClientHttpRequestFactory modelsDevRequestFactory() {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
            HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build());

        requestFactory.setReadTimeout(READ_TIMEOUT);

        return requestFactory;
    }
}
