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

import com.bytechef.platform.botframework.BotFrameworkKeys.SigningKey;
import io.jsonwebtoken.ClaimJwtException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Header;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.Locator;
import java.security.Key;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class BotFrameworkTokenVerifier {

    private static final String CHANNEL_ID = "msteams";
    private static final Duration CLOCK_SKEW = Duration.ofMinutes(5);
    private static final String ISSUER = "https://api.botframework.com";
    private static final int MAX_TOKEN_LENGTH = 16 * 1024;
    private static final String SCHEME = "Bearer ";
    private static final List<String> SERVICE_URL_CLAIMS = List.of("serviceurl", "serviceUrl");
    private static final Pattern TOKEN_PATTERN = Pattern.compile(
        "[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");

    private final BotFrameworkKeys keys;
    private final Clock clock;

    public BotFrameworkTokenVerifier(BotFrameworkKeys keys, Clock clock) {
        this.keys = keys;
        this.clock = clock;
    }

    public static BotFrameworkTokenVerifier getInstance() {
        return InstanceHolder.INSTANCE;
    }

    public Verification verify(
        @Nullable String authorizationHeader, @Nullable String activityServiceUrl, @Nullable String activityChannelId) {

        if (authorizationHeader == null || !authorizationHeader.startsWith(SCHEME)) {
            return new Invalid("The Authorization header has no Bearer token");
        }

        if (authorizationHeader.length() > SCHEME.length() + MAX_TOKEN_LENGTH) {
            return new Invalid("The token is too long");
        }

        String token = authorizationHeader.substring(SCHEME.length());
        Matcher matcher = TOKEN_PATTERN.matcher(token);

        if (!matcher.matches()) {
            return new Invalid("The token is not a signed JWT");
        }

        try {
            return verifyToken(token, activityServiceUrl, activityChannelId);
        } catch (RuntimeException exception) {
            return new Invalid("The token or its signature is not valid");
        }
    }

    private JwtParser createJwtParser(SigningKeyLocator signingKeyLocator) {
        return Jwts.parser()
            .sig()
            .clear()
            .add(Jwts.SIG.RS256)
            .and()
            .zip()
            .clear()
            .and()
            .clock(() -> Date.from(clock.instant()))
            .clockSkewSeconds(CLOCK_SKEW.toSeconds())
            .keyLocator(signingKeyLocator)
            .build();
    }

    private static @Nullable String getAudience(Claims claims) {
        if (claims.get(Claims.AUDIENCE) instanceof Collection<?> audiences && audiences.size() == 1) {
            for (Object audience : audiences) {
                if (audience instanceof String string && !string.isBlank()) {
                    return string;
                }
            }
        }

        return null;
    }

    private static @Nullable String getServiceUrl(Claims claims) {
        List<Object> serviceUrls = SERVICE_URL_CLAIMS.stream()
            .map(claims::get)
            .filter(Objects::nonNull)
            .distinct()
            .toList();

        if (serviceUrls.size() == 1 && serviceUrls.getFirst() instanceof String serviceUrl && !serviceUrl.isBlank()) {
            return serviceUrl;
        }

        return null;
    }

    private static boolean isEndorsed(@Nullable SigningKey signingKey, @Nullable String channelId) {
        if (signingKey == null || !CHANNEL_ID.equals(channelId)) {
            return false;
        }

        List<String> endorsements = signingKey.endorsements();

        return endorsements.contains(CHANNEL_ID);
    }

    private Verification verifyToken(
        String token, @Nullable String activityServiceUrl, @Nullable String activityChannelId) {

        SigningKeyLocator signingKeyLocator = new SigningKeyLocator(keys);

        JwtParser jwtParser = createJwtParser(signingKeyLocator);

        Claims claims = null;

        try {
            Jws<Claims> jws = jwtParser.parseSignedClaims(token);

            claims = jws.getPayload();
        } catch (ClaimJwtException exception) {
            if (isEndorsed(signingKeyLocator.signingKey, activityChannelId)) {
                return new Invalid("The token is expired or not valid yet");
            }
        }

        if (claims == null || !isEndorsed(signingKeyLocator.signingKey, activityChannelId)) {
            return new NotEndorsed("The activity is not from Teams or the signing key is not endorsed for Teams");
        }

        if (!ISSUER.equals(claims.getIssuer())) {
            return new Invalid("The issuer is not the Bot Framework");
        }

        if (claims.getExpiration() == null || claims.getNotBefore() == null) {
            return new Invalid("The token has no validity period");
        }

        String serviceUrl = getServiceUrl(claims);

        if (serviceUrl == null || !serviceUrl.equals(activityServiceUrl)) {
            return new Invalid("The service URL of the token is not the service URL of the activity");
        }

        String audience = getAudience(claims);

        if (audience == null) {
            return new Invalid("The token does not have exactly one audience");
        }

        return new Valid(audience, serviceUrl);
    }

    public sealed interface Verification {
    }

    public record Valid(String audience, String serviceUrl) implements Verification {
    }

    public record Invalid(String reason) implements Verification {
    }

    public record NotEndorsed(String reason) implements Verification {
    }

    private static final class InstanceHolder {

        private static final Clock CLOCK = Clock.systemUTC();
        private static final BotFrameworkTokenVerifier INSTANCE = new BotFrameworkTokenVerifier(
            new BotFrameworkKeys(CLOCK), CLOCK);
    }

    private static final class SigningKeyLocator implements Locator<Key> {

        private final BotFrameworkKeys keys;
        private @Nullable SigningKey signingKey;

        private SigningKeyLocator(BotFrameworkKeys keys) {
            this.keys = keys;
        }

        @Override
        public @Nullable Key locate(Header header) {
            if (!(header instanceof JwsHeader jwsHeader) || !"RS256".equals(jwsHeader.getAlgorithm())) {
                return null;
            }

            String keyId = jwsHeader.getKeyId();

            if (keyId == null || keyId.isBlank()) {
                return null;
            }

            signingKey = keys.getSigningKey(keyId);

            return signingKey == null ? null : signingKey.publicKey();
        }
    }
}
