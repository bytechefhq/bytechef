/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.service;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.stt.SttProvider;
import com.bytechef.ee.platform.ai.stt.SttProvider.TranscribeRequest;
import com.bytechef.ee.platform.ai.stt.SttProvider.TranscriptResult;
import com.bytechef.ee.platform.ai.stt.exception.SttErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
@ConditionalOnExpression("${bytechef.ai.copilot.enabled:false} and ${bytechef.ai.hub.enabled:false}")
public class TranscribeServiceImpl implements TranscribeService {

    private final AiProviderFacade aiProviderFacade;
    private final ApplicationProperties applicationProperties;
    private final List<SttProvider> sttProviders;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public TranscribeServiceImpl(
        AiProviderFacade aiProviderFacade, ApplicationProperties applicationProperties,
        List<SttProvider> sttProviders) {

        this.aiProviderFacade = aiProviderFacade;
        this.applicationProperties = applicationProperties;
        this.sttProviders = sttProviders;
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public TranscriptResult transcribe(
        long workspaceId, int environmentId, InputStream audio, @Nullable String mimeType, @Nullable String locale) {

        ApplicationProperties.Ai.Stt.Provider provider = applicationProperties.getAi()
            .getStt()
            .getProvider();

        SttProvider sttProvider = sttProviders.stream()
            .filter(candidate -> candidate.getKey()
                .equalsIgnoreCase(provider.name()))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No speech-to-text provider available for " + provider));

        return sttProvider.transcribe(
            new TranscribeRequest(audio, mimeType, locale, Map.of("apiKey", resolveApiKey(provider, environmentId))));
    }

    private String resolveApiKey(ApplicationProperties.Ai.Stt.Provider provider, int environmentId) {
        if (provider == ApplicationProperties.Ai.Stt.Provider.OPENAI) {
            String apiKey = aiProviderFacade.getApiKey(Provider.OPEN_AI.getKey(), environmentId);

            if (StringUtils.isBlank(apiKey)) {
                throw new ConfigurationException(
                    "Speech-to-text is unavailable: the OpenAI API key is not configured. Activate the OpenAI " +
                        "provider on the AI Providers page or set 'bytechef.ai.provider.open-ai.api-key'.",
                    SttErrorType.API_KEY_NOT_CONFIGURED);
            }

            return apiKey;
        }

        return "";
    }
}
