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

package com.bytechef.commons.util;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Derives the idempotency keys of workflow steps. Changing how a key is derived removes the protection of runs in
 * progress: a restart derives the step keys again, and a retry derives the operation keys again.
 *
 * @author Ivica Cardic
 */
public final class IdempotencyKeys {

    private static final int KEY_BYTE_LENGTH = 16;

    private IdempotencyKeys() {
    }

    public static String newSeed() {
        UUID uuid = UUID.randomUUID();

        return uuid.toString();
    }

    public static String random() {
        String uuid = newSeed();

        return uuid.replace("-", "");
    }

    public static @Nullable String step(
        @Nullable String parentKey, @Nullable String name, int number, @Nullable Object... discriminators) {

        if (parentKey == null) {
            return null;
        }

        MessageDigest messageDigest = createMessageDigest("step");

        update(messageDigest, parentKey);
        update(messageDigest, name);
        update(messageDigest, number);

        for (Object discriminator : discriminators) {
            update(messageDigest, discriminator);
        }

        return toKey(messageDigest);
    }

    public static @Nullable String subflowSeed(@Nullable String stepKey) {
        if (stepKey == null) {
            return null;
        }

        MessageDigest messageDigest = createMessageDigest("subflow");

        update(messageDigest, stepKey);

        return toKey(messageDigest);
    }

    public static String operation(String stepKey, String operation) {
        if (operation.isBlank()) {
            throw new IllegalArgumentException("Operation must not be blank");
        }

        MessageDigest messageDigest = createMessageDigest("operation");

        update(messageDigest, stepKey);
        update(messageDigest, operation);

        return toKey(messageDigest);
    }

    private static MessageDigest createMessageDigest(String purpose) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            update(messageDigest, purpose);

            return messageDigest;
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String toKey(MessageDigest messageDigest) {
        HexFormat hexFormat = HexFormat.of();

        return hexFormat.formatHex(messageDigest.digest(), 0, KEY_BYTE_LENGTH);
    }

    // Every value carries its type and its length or element count, so no two inputs write the same bytes
    private static void update(MessageDigest messageDigest, @Nullable Object value) {
        switch (value) {
            case null -> updatePart(messageDigest, 'N', "");
            case CharSequence text -> updateText(messageDigest, text.toString());
            case Number number -> updatePart(messageDigest, 'D', toCanonicalString(number));
            case Boolean bool -> updatePart(messageDigest, 'B', bool.toString());
            case Map<?, ?> map -> updateMap(messageDigest, map);
            case Collection<?> collection -> updateList(messageDigest, collection);
            case Object[] array -> updateList(messageDigest, Arrays.asList(array));
            // Reading JSON gives only the types above or null, so this recurses into itself once at most
            default -> update(messageDigest, JsonUtils.read(JsonUtils.write(value)));
        }
    }

    private static void updateMap(MessageDigest messageDigest, Map<?, ?> map) {
        updateHeader(messageDigest, 'M', map.size());

        List<? extends Map.Entry<?, ?>> entries = map.entrySet()
            .stream()
            .sorted(Comparator.comparing(entry -> String.valueOf(entry.getKey())))
            .toList();

        for (Map.Entry<?, ?> entry : entries) {
            update(messageDigest, entry.getKey());
            update(messageDigest, entry.getValue());
        }
    }

    private static void updateList(MessageDigest messageDigest, Collection<?> collection) {
        updateHeader(messageDigest, 'L', collection.size());

        for (Object element : collection) {
            update(messageDigest, element);
        }
    }

    private static void updateText(MessageDigest messageDigest, String text) {
        CharsetEncoder charsetEncoder = StandardCharsets.UTF_8.newEncoder();

        if (charsetEncoder.canEncode(text)) {
            updatePart(messageDigest, 'S', text);
        } else {
            updateIllFormedText(messageDigest, text);
        }
    }

    // UTF-8 would write an unpaired surrogate as "?", so such text is written as its UTF-16 code units
    private static void updateIllFormedText(MessageDigest messageDigest, String text) {
        ByteBuffer byteBuffer = ByteBuffer.allocate(text.length() * Character.BYTES);

        for (char codeUnit : text.toCharArray()) {
            byteBuffer.putChar(codeUnit);
        }

        updateHeader(messageDigest, 'U', byteBuffer.capacity());

        messageDigest.update(byteBuffer.array());
    }

    private static void updatePart(MessageDigest messageDigest, char type, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);

        updateHeader(messageDigest, type, bytes.length);

        messageDigest.update(bytes);
    }

    private static void updateHeader(MessageDigest messageDigest, char type, int length) {
        String header = type + String.valueOf(length) + ':';

        messageDigest.update(header.getBytes(StandardCharsets.UTF_8));
    }

    private static String toCanonicalString(Number number) {
        String text = number.toString();

        // NaN and the infinities have no BigDecimal form
        if ((number instanceof Double || number instanceof Float) && !Double.isFinite(number.doubleValue())) {
            return text;
        }

        BigDecimal bigDecimal = new BigDecimal(text);

        bigDecimal = bigDecimal.stripTrailingZeros();

        return bigDecimal.toPlainString();
    }
}
