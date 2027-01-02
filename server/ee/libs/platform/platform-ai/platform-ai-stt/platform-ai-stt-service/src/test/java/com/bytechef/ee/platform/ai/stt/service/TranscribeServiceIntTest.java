/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.commons.data.jdbc.converter.EncryptedMapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.EncryptedStringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.stt.SttProvider;
import com.bytechef.ee.platform.ai.stt.SttProvider.TranscribeRequest;
import com.bytechef.ee.platform.ai.stt.SttProvider.TranscriptResult;
import com.bytechef.encryption.Encryption;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import com.bytechef.platform.ai.provider.facade.AiProviderFacadeImpl;
import com.bytechef.platform.ai.provider.ollama.OllamaModelClient;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.configuration.service.PropertyServiceImpl;
import com.bytechef.platform.connection.aiprovider.AiProviderConnectionSource;
import com.bytechef.platform.credential.store.service.DatabaseCredentialStore;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(
    classes = TranscribeServiceIntTest.TranscribeServiceIntTestConfiguration.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.edition=ee"
    })
class TranscribeServiceIntTest {

    private static final int DEVELOPMENT_ENVIRONMENT_ID = 0;
    private static final int PRODUCTION_ENVIRONMENT_ID = 2;

    @MockitoBean
    private AiProviderConnectionSource aiProviderConnectionSource;

    @Autowired
    private AiProviderFacade aiProviderFacade;

    @Autowired
    private ApplicationProperties applicationProperties;

    @MockitoBean
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private PropertyRepository propertyRepository;

    @MockitoBean
    private SttProvider sttProvider;

    @Autowired
    private TranscribeService transcribeService;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Stt stt = ai.getStt();

        stt.setProvider(ApplicationProperties.Ai.Stt.Provider.OPENAI);

        when(sttProvider.getKey()).thenReturn("openai");
        when(sttProvider.transcribe(any())).thenReturn(new TranscriptResult("hello world", 0L, null));
    }

    @AfterEach
    void afterEach() {
        propertyRepository.deleteAll();

        applicationProperties.setAi(new ApplicationProperties.Ai());
    }

    @Test
    void testTranscribeUsesTheApiKeySavedForTheEnvironment() {
        setConfiguredApiKey("sk-configured");

        aiProviderFacade.updateAiProvider(
            Provider.OPEN_AI.getId(), "sk-production", null, PRODUCTION_ENVIRONMENT_ID);

        TranscriptResult transcriptResult = transcribe(PRODUCTION_ENVIRONMENT_ID);

        assertThat(transcriptResult.text()).isEqualTo("hello world");

        TranscribeRequest transcribeRequest = captureRequest();

        assertThat(transcribeRequest.connectionParameters()).containsEntry("apiKey", "sk-production");
        assertThat(transcribeRequest.mimeType()).isEqualTo("audio/webm");
        assertThat(transcribeRequest.locale()).isEqualTo("en");
    }

    @Test
    void testTranscribeFallsBackToTheConfiguredApiKeyInAnotherEnvironment() {
        setConfiguredApiKey("sk-configured");

        aiProviderFacade.updateAiProvider(
            Provider.OPEN_AI.getId(), "sk-production", null, PRODUCTION_ENVIRONMENT_ID);

        transcribe(DEVELOPMENT_ENVIRONMENT_ID);

        TranscribeRequest transcribeRequest = captureRequest();

        assertThat(transcribeRequest.connectionParameters()).containsEntry("apiKey", "sk-configured");
    }

    @Test
    void testTranscribeFailsWhenTheEnvironmentHasNoApiKey() {
        aiProviderFacade.updateAiProvider(
            Provider.OPEN_AI.getId(), "sk-production", null, PRODUCTION_ENVIRONMENT_ID);

        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(() -> transcribe(DEVELOPMENT_ENVIRONMENT_ID))
            .withMessageContaining("AI Providers page")
            .withMessageContaining("bytechef.ai.provider.open-ai.api-key");

        verify(sttProvider, never()).transcribe(any());
    }

    private TranscribeRequest captureRequest() {
        ArgumentCaptor<TranscribeRequest> transcribeRequestCaptor = ArgumentCaptor.forClass(TranscribeRequest.class);

        verify(sttProvider).transcribe(transcribeRequestCaptor.capture());

        return transcribeRequestCaptor.getValue();
    }

    private void setConfiguredApiKey(String apiKey) {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Provider provider = ai.getProvider();

        ApplicationProperties.Ai.Provider.OpenAi openAi = provider.getOpenAi();

        openAi.setApiKey(apiKey);
    }

    private TranscriptResult transcribe(int environmentId) {
        return transcribeService.transcribe(
            1L, environmentId, new ByteArrayInputStream(new byte[] {
                1, 2, 3
            }), "audio/webm", "en");
    }

    @ComponentScan(basePackages = "com.bytechef.encryption")
    @Configuration
    @EnableAutoConfiguration(
        excludeName = "com.bytechef.automation.configuration.config.AutomationConfigurationJdbcRepositoryConfiguration")
    @Import({
        AiProviderFacadeImpl.class, DatabaseCredentialStore.class, JacksonConfiguration.class,
        LiquibaseConfiguration.class, OllamaModelClient.class, PostgreSQLContainerConfiguration.class,
        PropertyServiceImpl.class, TranscribeServiceImpl.class
    })
    static class TranscribeServiceIntTestConfiguration {

        @Bean
        ApplicationProperties applicationProperties() {
            return new ApplicationProperties();
        }

        @Bean
        EncryptionKey encryptionKey() {
            return () -> "tTB1/UBIbYLuCXVi4PPfzA==";
        }

        @Configuration
        @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
        static class TranscribeServiceIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

            private final Encryption encryption;
            private final ObjectMapper objectMapper;

            @SuppressFBWarnings("EI2")
            TranscribeServiceIntTestJdbcConfiguration(Encryption encryption, ObjectMapper objectMapper) {
                this.encryption = encryption;
                this.objectMapper = objectMapper;
            }

            @Override
            protected List<?> userConverters() {
                return Arrays.asList(
                    new EncryptedMapWrapperToStringConverter(encryption, objectMapper),
                    new EncryptedStringToMapWrapperConverter(encryption, objectMapper));
            }
        }
    }
}
