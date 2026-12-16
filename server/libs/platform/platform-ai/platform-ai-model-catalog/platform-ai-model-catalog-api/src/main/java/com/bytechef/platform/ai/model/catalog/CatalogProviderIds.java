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

package com.bytechef.platform.ai.model.catalog;

import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class CatalogProviderIds {

    private static final Map<String, String> PROVIDER_IDS = Map.ofEntries(
        Map.entry("amazonBedrock", "amazon-bedrock"),
        Map.entry("anthropic", "anthropic"),
        Map.entry("azureOpenAi", "azure"),
        Map.entry("deepseek", "deepseek"),
        Map.entry("gemini", "google-vertex"),
        Map.entry("grok", "xai"),
        Map.entry("groq", "groq"),
        Map.entry("mistral", "mistral"),
        Map.entry("nanoGpt", "nano-gpt"),
        Map.entry("nvidia", "nvidia"),
        Map.entry("openAi", "openai"),
        Map.entry("openRouter", "openrouter"),
        Map.entry("perplexity", "perplexity"),
        Map.entry("requesty", "requesty"),
        Map.entry("vertexGemini", "google-vertex"));

    private CatalogProviderIds() {
    }

    public static @Nullable String fetchProviderId(@Nullable String providerName) {
        return providerName == null ? null : PROVIDER_IDS.get(providerName);
    }
}
