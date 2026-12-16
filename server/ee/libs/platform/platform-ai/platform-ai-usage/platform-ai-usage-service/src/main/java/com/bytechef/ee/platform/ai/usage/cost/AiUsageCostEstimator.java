/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.cost;

import com.bytechef.platform.ai.model.catalog.CatalogModel;
import com.bytechef.platform.ai.model.catalog.CatalogProviderIds;
import com.bytechef.platform.ai.model.catalog.Cost;
import com.bytechef.platform.ai.model.catalog.CostTier;
import com.bytechef.platform.ai.model.catalog.ModelCatalog;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AiUsageCostEstimator {

    private static final int COST_SCALE = 10;
    private static final Pattern MODEL_DATE_SUFFIX_PATTERN = Pattern.compile("-(\\d{8}|\\d{4}-\\d{2}-\\d{2})$");
    private static final BigDecimal TOKENS_PER_PRICE = BigDecimal.valueOf(1_000_000);

    private final ModelCatalog modelCatalog;

    @SuppressFBWarnings("EI")
    public AiUsageCostEstimator(ModelCatalog modelCatalog) {
        this.modelCatalog = modelCatalog;
    }

    public @Nullable BigDecimal estimate(AiUsageEvent aiUsageEvent) {
        Long inputTokens = aiUsageEvent.inputTokens();
        Long outputTokens = aiUsageEvent.outputTokens();

        if (inputTokens == null || outputTokens == null) {
            return null;
        }

        Cost cost = fetchCost(aiUsageEvent);

        if (cost == null) {
            return null;
        }

        CostTier costTier = resolveCostTier(cost, inputTokens);

        BigDecimal inputPrice = costTier.input();
        BigDecimal outputPrice = costTier.output();

        if (inputPrice == null || outputPrice == null) {
            return null;
        }

        BigDecimal cacheReadPrice = Objects.requireNonNullElse(costTier.cacheRead(), inputPrice);
        BigDecimal cacheWritePrice = Objects.requireNonNullElse(costTier.cacheWrite(), inputPrice);

        long cacheReadTokens = orZero(aiUsageEvent.cacheReadTokens());
        long cacheWriteTokens = orZero(aiUsageEvent.cacheWriteTokens());
        long uncachedInputTokens = Math.max(inputTokens - cacheReadTokens - cacheWriteTokens, 0);

        BigDecimal price = multiply(inputPrice, uncachedInputTokens)
            .add(multiply(cacheReadPrice, cacheReadTokens))
            .add(multiply(cacheWritePrice, cacheWriteTokens))
            .add(multiply(outputPrice, outputTokens));

        return price.divide(TOKENS_PER_PRICE, COST_SCALE, RoundingMode.HALF_UP);
    }

    private @Nullable Cost fetchCost(AiUsageEvent aiUsageEvent) {
        String providerId = CatalogProviderIds.fetchProviderId(aiUsageEvent.provider());

        if (providerId == null) {
            return null;
        }

        for (String modelId : getModelIds(aiUsageEvent.model(), aiUsageEvent.responseModel())) {
            Optional<CatalogModel> catalogModelOptional = modelCatalog.fetchModel(providerId, modelId);

            if (catalogModelOptional.isPresent()) {
                CatalogModel catalogModel = catalogModelOptional.get();

                return catalogModel.cost();
            }
        }

        return null;
    }

    private static Set<String> getModelIds(@Nullable String model, @Nullable String responseModel) {
        Set<String> modelIds = new LinkedHashSet<>();

        addModelId(modelIds, model);
        addModelId(modelIds, responseModel);

        for (String modelId : Set.copyOf(modelIds)) {
            Matcher matcher = MODEL_DATE_SUFFIX_PATTERN.matcher(modelId);

            modelIds.add(matcher.replaceFirst(""));
        }

        return modelIds;
    }

    private static void addModelId(Set<String> modelIds, @Nullable String modelId) {
        if (modelId != null && !modelId.isBlank()) {
            modelIds.add(modelId);
        }
    }

    private static CostTier resolveCostTier(Cost cost, long inputTokens) {
        int resolvedContextSize = 0;
        CostTier resolvedCostTier = new CostTier(
            resolvedContextSize, cost.input(), cost.output(), cost.cacheRead(), cost.cacheWrite());

        for (CostTier costTier : cost.tiers()) {
            Integer contextSize = costTier.contextSize();

            if (contextSize != null && inputTokens > contextSize && contextSize >= resolvedContextSize) {
                resolvedContextSize = contextSize;
                resolvedCostTier = new CostTier(
                    contextSize, firstNonNull(costTier.input(), cost.input()),
                    firstNonNull(costTier.output(), cost.output()),
                    firstNonNull(costTier.cacheRead(), cost.cacheRead()),
                    firstNonNull(costTier.cacheWrite(), cost.cacheWrite()));
            }
        }

        return resolvedCostTier;
    }

    private static @Nullable BigDecimal firstNonNull(@Nullable BigDecimal first, @Nullable BigDecimal second) {
        return first == null ? second : first;
    }

    private static BigDecimal multiply(BigDecimal price, long tokens) {
        return price.multiply(BigDecimal.valueOf(tokens));
    }

    private static long orZero(@Nullable Long value) {
        return value == null ? 0 : value;
    }
}
