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

package com.bytechef.platform.webhook.web.rest;

import com.bytechef.platform.oauth2.service.OAuth2ClientMetadataDocumentService;
import com.bytechef.platform.webhook.annotation.ConditionalOnWebhook;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Ivica Cardic
 */
@RestController
@ConditionalOnWebhook
public class ClientMetadataDocumentController {

    private final ObjectProvider<OAuth2ClientMetadataDocumentService> oAuth2ClientMetadataDocumentServiceProvider;

    public ClientMetadataDocumentController(
        ObjectProvider<OAuth2ClientMetadataDocumentService> oAuth2ClientMetadataDocumentServiceProvider) {

        this.oAuth2ClientMetadataDocumentServiceProvider = oAuth2ClientMetadataDocumentServiceProvider;
    }

    @GetMapping(value = "/client-metadata.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> getClientMetadataDocument() {
        OAuth2ClientMetadataDocumentService oAuth2ClientMetadataDocumentService =
            oAuth2ClientMetadataDocumentServiceProvider.getIfAvailable();

        if (oAuth2ClientMetadataDocumentService == null) {
            return ResponseEntity.notFound()
                .build();
        }

        Optional<Map<String, Object>> documentOptional = oAuth2ClientMetadataDocumentService.fetchDocument();

        return documentOptional
            .map(document -> ResponseEntity.ok()
                .cacheControl(
                    CacheControl.maxAge(Duration.ofHours(1))
                        .cachePublic())
                .contentType(MediaType.APPLICATION_JSON)
                .body(document))
            .orElseGet(() -> ResponseEntity.notFound()
                .build());
    }
}
