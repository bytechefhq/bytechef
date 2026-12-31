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

package com.bytechef.platform.security.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.config.PlatformSecurityIntTestConfiguration;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.repository.ApiKeyRepository;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.event.UserDeletingEvent;
import com.bytechef.platform.user.repository.UserRepository;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = PlatformSecurityIntTestConfiguration.class)
@Import(ApiKeyUserDeletionListener.class)
class ApiKeyUserDeletionListenerIntTest {

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @MockitoSpyBean
    private ApiKeyService apiKeyService;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private UserRepository userRepository;

    private User otherUser;
    private User user;

    @BeforeEach
    void beforeEach() {
        otherUser = userRepository.save(newUser("other"));
        user = userRepository.save(newUser("deleted"));
    }

    @AfterEach
    void afterEach() {
        apiKeyRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void testOnUserDeletingDeletesAdminAndAutomationKeysThroughTheAuditedMethod() {
        ApiKey adminApiKey = createApiKey(user, null);
        ApiKey automationApiKey = createApiKey(user, PlatformType.AUTOMATION);
        ApiKey otherApiKey = createApiKey(otherUser, PlatformType.AUTOMATION);

        applicationEventPublisher.publishEvent(new UserDeletingEvent(user.getId()));

        assertThat(apiKeyRepository.findAll()).extracting(ApiKey::getId)
            .containsExactly(otherApiKey.getId());

        verify(apiKeyService).delete(adminApiKey.getId());
        verify(apiKeyService).delete(automationApiKey.getId());
    }

    @Test
    void testOnUserDeletingKeepsEmbeddedKeys() {
        ApiKey embeddedApiKey = createApiKey(user, PlatformType.EMBEDDED);

        applicationEventPublisher.publishEvent(new UserDeletingEvent(user.getId()));

        assertThat(apiKeyRepository.findAll()).extracting(ApiKey::getId)
            .containsExactly(embeddedApiKey.getId());
    }

    private ApiKey createApiKey(User owner, @Nullable PlatformType type) {
        ApiKey apiKey = new ApiKey();

        apiKey.setEnvironment(type == null ? null : Environment.DEVELOPMENT);
        apiKey.setName("key");
        apiKey.setType(type);
        apiKey.setUserId(owner.getId());

        return apiKeyService.create(apiKey);
    }

    private static User newUser(String login) {
        User user = new User();

        user.setActivated(true);
        user.setEmail(login + "@localhost");
        user.setLangKey("en");
        user.setLogin(login);
        user.setPassword("$2a$10$" + "a".repeat(53));
        user.setUuid(UUID.randomUUID());

        return user;
    }
}
