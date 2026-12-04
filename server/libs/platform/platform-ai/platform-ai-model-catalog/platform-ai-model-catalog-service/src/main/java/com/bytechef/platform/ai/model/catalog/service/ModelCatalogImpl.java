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

package com.bytechef.platform.ai.model.catalog.service;

import com.bytechef.platform.ai.model.catalog.CatalogModel;
import com.bytechef.platform.ai.model.catalog.CatalogProvider;
import com.bytechef.platform.ai.model.catalog.ModelCatalog;
import com.bytechef.platform.ai.model.catalog.modelsdev.ModelsDevSnapshotLoader;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public class ModelCatalogImpl implements ModelCatalog {

    private final ModelsDevSnapshotLoader modelsDevSnapshotLoader;

    private volatile @Nullable Catalog catalog;

    public ModelCatalogImpl(ModelsDevSnapshotLoader modelsDevSnapshotLoader) {
        this.modelsDevSnapshotLoader = modelsDevSnapshotLoader;
    }

    @Override
    public Optional<CatalogModel> fetchModel(String providerId, String modelId) {
        Map<String, CatalogModel> models = getProviderModels(providerId);

        return Optional.ofNullable(models.get(modelId));
    }

    @Override
    public Instant getLoadedAt() {
        Catalog currentCatalog = getCatalog();

        return currentCatalog.loadedAt();
    }

    @Override
    public List<CatalogModel> getModels(String providerId) {
        Map<String, CatalogModel> models = getProviderModels(providerId);

        return List.copyOf(models.values());
    }

    @Override
    public List<CatalogProvider> getProviders() {
        Catalog currentCatalog = getCatalog();

        Map<String, CatalogProvider> providers = currentCatalog.providers();

        return List.copyOf(providers.values());
    }

    @Override
    public synchronized void replaceCatalog(Map<String, CatalogProvider> providers, Instant loadedAt) {
        catalog = new Catalog(Map.copyOf(providers), loadedAt);
    }

    private Catalog getCatalog() {
        Catalog currentCatalog = catalog;

        if (currentCatalog == null) {
            synchronized (this) {
                currentCatalog = catalog;

                if (currentCatalog == null) {
                    currentCatalog = new Catalog(modelsDevSnapshotLoader.load(), Instant.now());

                    catalog = currentCatalog;
                }
            }
        }

        return currentCatalog;
    }

    private Map<String, CatalogModel> getProviderModels(String providerId) {
        Catalog currentCatalog = getCatalog();

        Map<String, CatalogProvider> providers = currentCatalog.providers();

        CatalogProvider provider = providers.get(providerId);

        return provider == null ? Map.of() : provider.models();
    }

    private record Catalog(Map<String, CatalogProvider> providers, Instant loadedAt) {
    }
}
