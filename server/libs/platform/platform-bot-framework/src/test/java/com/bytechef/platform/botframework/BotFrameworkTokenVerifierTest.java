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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Invalid;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.NotEndorsed;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Valid;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Verification;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.jsonwebtoken.Jwts;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class BotFrameworkTokenVerifierTest {

    private static final KeyPair KEY_PAIR = StubDocumentFetcher.generateKeyPair(2048);
    private static final KeyPair OTHER_KEY_PAIR = StubDocumentFetcher.generateKeyPair(2048);
    private static final String SERVICE_URL = "https://smba.trafficmanager.net/teams/";

    private final MutableClock clock = new MutableClock();
    private final StubDocumentFetcher documentFetcher = new StubDocumentFetcher();
    private final BotFrameworkTokenVerifier botFrameworkTokenVerifier = new BotFrameworkTokenVerifier(
        new BotFrameworkKeys(clock, documentFetcher), clock);

    @BeforeEach
    void beforeEach() {
        documentFetcher.setKeys(
            StubDocumentFetcher.jsonWebKey("key-1", KEY_PAIR, "msteams"),
            StubDocumentFetcher.jsonWebKey("skype-key", KEY_PAIR, "skype"));
    }

    @Test
    void testGetInstanceIsShared() {
        BotFrameworkTokenVerifier botFrameworkTokenVerifier = BotFrameworkTokenVerifier.getInstance();

        assertThat(botFrameworkTokenVerifier).isSameAs(BotFrameworkTokenVerifier.getInstance());
        assertThat(botFrameworkTokenVerifier.verify(null, null, null)).isInstanceOf(Invalid.class);
    }

    @Test
    void testValidTokenPasses() {
        assertThat(verify(sign(claims()))).isEqualTo(new Valid("app-1", SERVICE_URL));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "Bearer", "Bearer ", "Basic YTpi", "bearer a.b.c", "Bearer a", "Bearer a.b", "Bearer a.b.c", "Bearer a.b.c.d",
        "Bearer a.b.c.d.e", "Bearer ..", "Bearer  a.b.c", "Bearer a.b.c\n"
    })
    void testMalformedHeaderFails(String authorizationHeader) {
        assertInvalid(botFrameworkTokenVerifier.verify(authorizationHeader, SERVICE_URL, "msteams"));
        assertThat(documentFetcher.getFetchCount()).isZero();
    }

    @Test
    void testMissingHeaderFails() {
        assertInvalid(botFrameworkTokenVerifier.verify(null, SERVICE_URL, "msteams"));
    }

    @Test
    void testBadSignatureFails() {
        assertInvalid(verify(sign(header("key-1"), claims(), OTHER_KEY_PAIR.getPrivate())));
    }

    @Test
    void testBadSignatureWinsOverAMissingEndorsementAndAnExpiredToken() {
        Map<String, Object> claims = claims();

        claims.put("exp", epochSecond(Duration.ofMinutes(-60)));

        assertInvalid(verify(sign(header("skype-key"), claims, OTHER_KEY_PAIR.getPrivate())));
    }

    @Test
    void testChangedPayloadFails() {
        String token = sign(claims());
        String[] parts = token.split("\\.");
        Map<String, Object> claims = claims();

        claims.put("aud", "app-2");

        assertInvalid(verify(parts[0] + "." + encode(claims) + "." + parts[2]));
    }

    @Test
    void testUnknownKeyFails() {
        assertInvalid(verify(sign(header("key-2"), claims(), KEY_PAIR.getPrivate())));
        assertThat(documentFetcher.getFetchCount()).isEqualTo(1);
    }

    @Test
    void testMissingKeyIdFails() {
        assertInvalid(verify(sign(Map.of("alg", "RS256", "typ", "JWT"), claims(), KEY_PAIR.getPrivate())));
        assertInvalid(verify(sign(Map.of("alg", "RS256", "kid", 5), claims(), KEY_PAIR.getPrivate())));
        assertThat(documentFetcher.getFetchCount()).isZero();
    }

    @Test
    void testRotatedKeyPasses() {
        assertThat(verify(sign(claims()))).isInstanceOf(Valid.class);

        documentFetcher.setKeys(StubDocumentFetcher.jsonWebKey("key-2", OTHER_KEY_PAIR, "msteams"));
        clock.advance(Duration.ofMinutes(6));

        assertThat(verify(sign(header("key-2"), claims(), OTHER_KEY_PAIR.getPrivate()))).isInstanceOf(Valid.class);
        assertInvalid(verify(sign(claims())));
    }

    @Test
    void testUnreachableMicrosoftFails() {
        documentFetcher.setFailing(true);

        assertInvalid(verify(sign(claims())));
    }

    @Test
    void testWrongIssuerFails() {
        assertInvalid(verifyChanged("iss", "https://sts.windows.net/x/"));
        assertInvalid(verifyChanged("iss", "https://api.botframework.com/"));
        assertInvalid(verifyChanged("iss", List.of("https://api.botframework.com")));
        assertInvalid(verifyChanged("iss", null));
    }

    @Test
    void testExpiredTokenFails() {
        assertInvalid(verifyChanged("exp", epochSecond(Duration.ofMinutes(-6))));
    }

    @Test
    void testTokenWithinSkewPasses() {
        assertThat(verifyChanged("exp", epochSecond(Duration.ofMinutes(-4)))).isInstanceOf(Valid.class);
        assertThat(verifyChanged("nbf", epochSecond(Duration.ofMinutes(4)))).isInstanceOf(Valid.class);
    }

    @Test
    void testTokenFromTheFutureFails() {
        assertInvalid(verifyChanged("nbf", epochSecond(Duration.ofMinutes(6))));
    }

    @Test
    void testMissingOrMalformedTimeFails() {
        assertInvalid(verifyChanged("exp", null));
        assertInvalid(verifyChanged("nbf", null));
        assertInvalid(verifyChanged("exp", "tomorrow"));
        assertInvalid(verifyChanged("nbf", List.of()));
    }

    @Test
    void testServiceUrlMismatchFails() {
        Map<String, Object> claims = claims();

        claims.put("serviceurl", "https://a/");

        assertInvalid(botFrameworkTokenVerifier.verify("Bearer " + sign(claims), "https://b/", "msteams"));
        assertInvalid(botFrameworkTokenVerifier.verify("Bearer " + sign(claims), "https://A/", "msteams"));
        assertInvalid(botFrameworkTokenVerifier.verify("Bearer " + sign(claims), "https://a", "msteams"));
    }

    @Test
    void testMissingServiceUrlFails() {
        assertInvalid(verifyChanged("serviceurl", null));
        assertInvalid(verifyChanged("serviceurl", List.of(SERVICE_URL)));

        for (String serviceUrl : new String[] {
            null, "", " "
        }) {
            Map<String, Object> claims = claims();

            claims.put("serviceurl", serviceUrl);

            assertInvalid(botFrameworkTokenVerifier.verify("Bearer " + sign(claims), serviceUrl, "msteams"));
            assertInvalid(botFrameworkTokenVerifier.verify("Bearer " + sign(claims()), serviceUrl, "msteams"));
        }
    }

    @Test
    void testDocumentedServiceUrlClaimNamePasses() {
        Map<String, Object> claims = claims();

        claims.remove("serviceurl");
        claims.put("serviceUrl", SERVICE_URL);

        assertThat(verify(sign(claims))).isEqualTo(new Valid("app-1", SERVICE_URL));
    }

    @Test
    void testTwoDifferentServiceUrlClaimsFail() {
        assertInvalid(verifyChanged("serviceUrl", "https://b/"));
    }

    @Test
    void testAudienceMustBeOneValue() {
        assertThat(verifyChanged("aud", List.of("app-1"))).isEqualTo(new Valid("app-1", SERVICE_URL));
        assertThat(verifyChanged("aud", List.of("app-1", "app-1"))).isEqualTo(new Valid("app-1", SERVICE_URL));

        assertInvalid(verifyChanged("aud", null));
        assertInvalid(verifyChanged("aud", ""));
        assertInvalid(verifyChanged("aud", " "));
        assertInvalid(verifyChanged("aud", List.of()));
        assertInvalid(verifyChanged("aud", List.of(" ")));
        assertInvalid(verifyChanged("aud", List.of("app-1", "app-2")));
        assertInvalid(verifyChanged("aud", List.of("app-1", "")));
        assertInvalid(verifyChanged("aud", 5));
        assertInvalid(verifyChanged("aud", Map.of("app", "app-1")));
    }

    @Test
    void testNoneAlgorithmFails() {
        String unsignedToken = encode(Map.of("alg", "none", "kid", "key-1")) + "." + encode(claims()) + ".";

        assertInvalid(verify(unsignedToken));
        assertInvalid(verify(unsignedToken + "c2lnbmF0dXJl"));
        assertThat(documentFetcher.getFetchCount()).isZero();
    }

    @Test
    void testOtherAlgorithmsFail() {
        PublicKey publicKey = KEY_PAIR.getPublic();

        String secretToken = Jwts.builder()
            .header()
            .keyId("key-1")
            .and()
            .claims(claims())
            .signWith(new SecretKeySpec(publicKey.getEncoded(), "HmacSHA256"), Jwts.SIG.HS256)
            .compact();

        String longerHashToken = Jwts.builder()
            .header()
            .keyId("key-1")
            .and()
            .claims(claims())
            .signWith(KEY_PAIR.getPrivate(), Jwts.SIG.RS512)
            .compact();

        assertInvalid(verify(secretToken));
        assertInvalid(verify(longerHashToken));
        assertThat(documentFetcher.getFetchCount()).isZero();
    }

    @Test
    void testPayloadThatIsNotClaimsFails() {
        String token = sign(claims());
        String[] parts = token.split("\\.");
        String content = parts[0] + "." + encode("text".getBytes(StandardCharsets.UTF_8));

        assertInvalid(verify(content + "." + encode(createSignature(content, KEY_PAIR.getPrivate()))));
    }

    @Test
    void testTooLongTokenFailsBeforeParsing() {
        Map<String, Object> claims = claims();

        claims.put("filler", "a".repeat(20_000));

        assertInvalid(verify(sign(claims)));
        assertThat(documentFetcher.getFetchCount()).isZero();
    }

    @Test
    void testKeyNotEndorsedForTheChannelIsNotEndorsed() {
        assertThat(verify(sign(header("skype-key"), claims(), KEY_PAIR.getPrivate()))).isInstanceOf(NotEndorsed.class);
    }

    @Test
    void testEndorsementIsCheckedBeforeTheClaims() {
        Map<String, Object> claims = claims();

        claims.put("exp", epochSecond(Duration.ofMinutes(-6)));
        claims.put("iss", "https://sts.windows.net/x/");

        assertThat(verify(sign(header("skype-key"), claims, KEY_PAIR.getPrivate()))).isInstanceOf(NotEndorsed.class);
    }

    @Test
    void testOtherChannelIsNotEndorsed() {
        documentFetcher.setKeys(
            StubDocumentFetcher.jsonWebKey("key-1", KEY_PAIR, "msteams", "webchat", "directline"),
            StubDocumentFetcher.jsonWebKey("webchat-key", KEY_PAIR, "webchat"));

        String webchatToken = sign(header("webchat-key"), claims(), KEY_PAIR.getPrivate());

        assertThat(verifyChannel(webchatToken, "webchat")).isInstanceOf(NotEndorsed.class);
        assertThat(verifyChannel(webchatToken, "msteams")).isInstanceOf(NotEndorsed.class);
        assertThat(verifyChannel(sign(claims()), "webchat")).isInstanceOf(NotEndorsed.class);
        assertThat(verifyChannel(sign(claims()), "directline")).isInstanceOf(NotEndorsed.class);
        assertThat(verifyChannel(sign(claims()), "msteams")).isInstanceOf(Valid.class);
    }

    @Test
    void testUpperCaseChannelIsNotEndorsed() {
        documentFetcher.setKeys(StubDocumentFetcher.jsonWebKey("key-1", KEY_PAIR, "msteams", "MSTEAMS"));

        assertThat(verifyChannel(sign(claims()), "MSTEAMS")).isInstanceOf(NotEndorsed.class);
    }

    @Test
    void testForgedTokenOfAnotherChannelIsInvalid() {
        String forgedToken = sign(header("key-1"), claims(), OTHER_KEY_PAIR.getPrivate());

        assertInvalid(verifyChannel(forgedToken, "webchat"));
    }

    @Test
    void testMissingChannelIdIsNotEndorsed() {
        String authorizationHeader = "Bearer " + sign(claims());

        for (String channelId : new String[] {
            null, "", " ", "MSTEAMS", "msteams "
        }) {
            assertThat(botFrameworkTokenVerifier.verify(authorizationHeader, SERVICE_URL, channelId)).isInstanceOf(
                NotEndorsed.class);
        }
    }

    @Test
    void testKeysAreRefreshedAfterADay() {
        assertThat(verify(sign(claims()))).isInstanceOf(Valid.class);

        clock.advance(Duration.ofHours(23));

        assertThat(verify(sign(claims()))).isInstanceOf(Valid.class);
        assertThat(documentFetcher.getFetchCount()).isEqualTo(1);

        clock.advance(Duration.ofHours(2));

        assertThat(verify(sign(claims()))).isInstanceOf(Valid.class);
        assertThat(verify(sign(claims()))).isInstanceOf(Valid.class);
        assertThat(documentFetcher.getFetchCount()).isEqualTo(2);
    }

    @Test
    void testUnknownKidRefreshIsRateLimited() {
        assertInvalid(verify(sign(header("unknown-1"), claims(), KEY_PAIR.getPrivate())));

        clock.advance(Duration.ofSeconds(50));

        assertInvalid(verify(sign(header("unknown-2"), claims(), KEY_PAIR.getPrivate())));
        assertThat(documentFetcher.getFetchCount()).isEqualTo(1);
    }

    private static void assertInvalid(Verification verification) {
        assertThat(verification).isInstanceOf(Invalid.class);

        Invalid invalid = (Invalid) verification;

        assertThat(invalid.reason()).isNotBlank()
            .doesNotContain("app-1", "key-1", "https://", "eyJ");
    }

    private Map<String, Object> claims() {
        return new HashMap<>(
            Map.of(
                "iss", "https://api.botframework.com", "aud", "app-1", "serviceurl", SERVICE_URL, "nbf",
                epochSecond(Duration.ofMinutes(-10)), "exp", epochSecond(Duration.ofMinutes(50))));
    }

    private static byte[] createSignature(String content, PrivateKey privateKey) {
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");

            signature.initSign(privateKey);
            signature.update(content.getBytes(StandardCharsets.US_ASCII));

            return signature.sign();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String encode(Map<String, ?> values) {
        return encode(JsonUtils.writeValueAsBytes(values));
    }

    private static String encode(byte[] bytes) {
        Base64.Encoder encoder = Base64.getUrlEncoder();
        Base64.Encoder encoderWithoutPadding = encoder.withoutPadding();

        return encoderWithoutPadding.encodeToString(bytes);
    }

    private long epochSecond(Duration offset) {
        Instant instant = clock.instant();
        Instant offsetInstant = instant.plus(offset);

        return offsetInstant.getEpochSecond();
    }

    private static Map<String, ?> header(String keyId) {
        return Map.of("alg", "RS256", "typ", "JWT", "kid", keyId, "x5t", keyId);
    }

    private static String sign(Map<String, ?> claims) {
        return sign(header("key-1"), claims, KEY_PAIR.getPrivate());
    }

    private static String sign(Map<String, ?> header, Map<String, ?> claims, PrivateKey privateKey) {
        String content = encode(header) + "." + encode(claims);

        return content + "." + encode(createSignature(content, privateKey));
    }

    private Verification verify(String token) {
        return verifyChannel(token, "msteams");
    }

    private Verification verifyChannel(String token, String channelId) {
        return botFrameworkTokenVerifier.verify("Bearer " + token, SERVICE_URL, channelId);
    }

    private Verification verifyChanged(String name, Object value) {
        Map<String, Object> claims = claims();

        claims.put(name, value);

        return verify(sign(claims));
    }
}
