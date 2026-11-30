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

package com.bytechef.platform.oauth2.service;

import com.bytechef.platform.oauth2.client.OAuth2ClientMetadataDocument;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class OAuth2ClientMetadataDocumentServiceImpl implements OAuth2ClientMetadataDocumentService {

    private final OAuth2ClientMetadataDocument oAuth2ClientMetadataDocument;

    public OAuth2ClientMetadataDocumentServiceImpl(OAuth2ClientMetadataDocument oAuth2ClientMetadataDocument) {
        this.oAuth2ClientMetadataDocument = oAuth2ClientMetadataDocument;
    }

    @Override
    public Optional<Map<String, Object>> fetchDocument() {
        return oAuth2ClientMetadataDocument.fetchDocument();
    }

    @Override
    public Optional<String> fetchSignInClientId() {
        return oAuth2ClientMetadataDocument.fetchSignInClientId();
    }
}
