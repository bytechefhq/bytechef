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

package com.bytechef.platform.ai.model.catalog.modelsdev;

import com.bytechef.platform.ai.model.catalog.CatalogProvider;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class ModelsDevSnapshotLoader {

    private static final Logger log = LoggerFactory.getLogger(ModelsDevSnapshotLoader.class);

    static final String SNAPSHOT_RESOURCE = "/config/model-catalog/models-dev-api.json";

    private final String resource;

    public ModelsDevSnapshotLoader() {
        this(SNAPSHOT_RESOURCE);
    }

    ModelsDevSnapshotLoader(String resource) {
        this.resource = resource;
    }

    public Map<String, CatalogProvider> load() {
        try (InputStream inputStream = ModelsDevSnapshotLoader.class.getResourceAsStream(resource)) {
            if (inputStream == null) {
                log.warn("No bundled models.dev snapshot at {}; the catalog stays empty until the first refresh",
                    resource);

                return Map.of();
            }

            return parseAndValidate(inputStream);
        } catch (IOException ioException) {
            throw new IllegalStateException("Failed to read bundled models.dev snapshot", ioException);
        }
    }

    static Map<String, CatalogProvider> parseAndValidate(InputStream inputStream) {
        Map<String, CatalogProvider> providers = ModelsDevParser.parse(inputStream);

        int modelCount = providers.values()
            .stream()
            .mapToInt(provider -> provider.models()
                .size())
            .sum();

        if (modelCount == 0) {
            throw new IllegalStateException(
                "Bundled models.dev snapshot parsed to " + providers.size()
                    + " providers but zero models in total");
        }

        return providers;
    }
}
