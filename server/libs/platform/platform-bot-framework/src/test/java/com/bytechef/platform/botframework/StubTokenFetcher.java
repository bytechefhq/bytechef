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

package com.bytechef.platform.botframework;

import com.bytechef.platform.botframework.BotFrameworkTokens.TokenResponse;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
class StubTokenFetcher implements BotFrameworkTokens.TokenFetcher {

    private final List<String> forms = new CopyOnWriteArrayList<>();
    private final Queue<TokenResponse> tokenResponses = new ArrayDeque<>();
    private final List<URI> uris = new CopyOnWriteArrayList<>();
    private @Nullable IOException exception;
    private int exceptionCount = Integer.MAX_VALUE;
    private long expiresIn = 3600;

    @Override
    public synchronized TokenResponse fetch(URI uri, String form) throws IOException {
        uris.add(uri);
        forms.add(form);

        if (exception != null && exceptionCount > 0) {
            exceptionCount--;

            throw exception;
        }

        TokenResponse tokenResponse = tokenResponses.poll();

        return tokenResponse == null ? token("token-" + forms.size(), expiresIn) : tokenResponse;
    }

    void add(int statusCode, String body, @Nullable String retryAfter) {
        tokenResponses.add(new TokenResponse(statusCode, body, retryAfter));
    }

    int getFetchCount() {
        return forms.size();
    }

    List<String> getForms() {
        return forms;
    }

    List<URI> getUris() {
        return uris;
    }

    synchronized void setException(@Nullable IOException exception) {
        this.exception = exception;
    }

    synchronized void setException(IOException exception, int exceptionCount) {
        this.exception = exception;
        this.exceptionCount = exceptionCount;
    }

    synchronized void setExpiresIn(long expiresIn) {
        this.expiresIn = expiresIn;
    }

    static TokenResponse token(String accessToken, long expiresIn) {
        return new TokenResponse(
            200, "{\"access_token\": \"%s\", \"expires_in\": %d}".formatted(accessToken, expiresIn), null);
    }
}
