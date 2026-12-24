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

package com.bytechef.component.definition.approval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class QuestionButtonPayloadTest {

    private static final String LONGEST_TOKEN = "t".repeat(62);

    @Test
    void testSendFitsWithTheLongestToken() {
        assertEquals(64, QuestionButtonPayload.send(LONGEST_TOKEN)
            .getBytes(StandardCharsets.UTF_8).length);
        assertTrue(QuestionButtonPayload.fits(QuestionButtonPayload.send(LONGEST_TOKEN), 64));
        assertTrue(QuestionButtonPayload.fits(QuestionButtonPayload.sendForm(LONGEST_TOKEN), 64));
    }

    @Test
    void testPickDoesNotFitWithTheLongestToken() {
        assertFalse(QuestionButtonPayload.fits(QuestionButtonPayload.pick(0, 1, LONGEST_TOKEN), 64));
    }

    @Test
    void testParseKeepsTheKinds() {
        assertEquals(Optional.of(new QuestionButtonPayload.Send("abc")), QuestionButtonPayload.parse("s:abc"));
        assertEquals(Optional.of(new QuestionButtonPayload.SendForm("abc")), QuestionButtonPayload.parse("f:abc"));
        assertEquals(
            Optional.of(new QuestionButtonPayload.Pick(0, 1, "abc")), QuestionButtonPayload.parse("p0.1:abc"));
        assertEquals(Optional.of(new QuestionButtonPayload.Tick(2, 3)), QuestionButtonPayload.parse("t2.3"));
        assertEquals(Optional.of(new QuestionButtonPayload.TickSingle(2, 3)), QuestionButtonPayload.parse("r2.3"));
        assertEquals(Optional.of(new QuestionButtonPayload.AnswerForm("abc")), QuestionButtonPayload.parse("a:abc"));
        assertEquals(Optional.of(new QuestionButtonPayload.Write("abc")), QuestionButtonPayload.parse("w:abc"));
        assertEquals("p0.1:abc", QuestionButtonPayload.pick(0, 1, "abc"));
        assertEquals("t2.3", QuestionButtonPayload.tick(2, 3));
        assertEquals("r2.3", QuestionButtonPayload.tickSingle(2, 3));
        assertEquals("a:abc", QuestionButtonPayload.answerForm("abc"));
        assertEquals("w:abc", QuestionButtonPayload.write("abc"));
    }

    @Test
    void testParseRejectsMalformedPayloads() {
        assertEquals(Optional.empty(), QuestionButtonPayload.parse(null));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("s:"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("t2"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("tx.1"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("p0.1"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("p0.1:"));
    }

    @Test
    void testApprovalPayloadIsNotAQuestionPayload() {
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("abc:a"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("abc:d"));
    }

    @Test
    void testQuestionPayloadIsNotAnApprovalPayload() {
        assertEquals(Optional.empty(), ApprovalButtonPayload.parse("s:abc"));
        assertEquals(Optional.empty(), ApprovalButtonPayload.parse("t0.1"));
        assertEquals(Optional.empty(), ApprovalButtonPayload.parse("r0.1"));
        assertEquals(Optional.empty(), ApprovalButtonPayload.parse("a:abc"));
        assertEquals(Optional.empty(), ApprovalButtonPayload.parse("p0.1:abc"));
    }

    @Test
    void testParseRejectsHugeNegativeAndNonAsciiInput() {
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("t99999999999.1"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("p1.99999999999:abc"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("t-1.2"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("r1.-2"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("t\u0661.\u0662"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("t1.2\u00e9"));
        assertEquals(Optional.empty(), QuestionButtonPayload.parse("\uD83D\uDE00"));
    }

    @Test
    void testPickWithLargeIndexesAndALongToken() {
        String payload = QuestionButtonPayload.pick(999999999, 999999999, LONGEST_TOKEN);

        assertFalse(QuestionButtonPayload.fits(payload, 64));
        assertEquals(
            Optional.of(new QuestionButtonPayload.Pick(999999999, 999999999, LONGEST_TOKEN)),
            QuestionButtonPayload.parse(payload));
    }

    @Test
    void testFactoriesRefuseAShortIdShorterThanTwoCharacters() {
        assertThrows(IllegalArgumentException.class, () -> QuestionButtonPayload.send("a"));
        assertThrows(IllegalArgumentException.class, () -> QuestionButtonPayload.sendForm(""));
        assertThrows(IllegalArgumentException.class, () -> QuestionButtonPayload.pick(0, 0, "a"));
        assertThrows(IllegalArgumentException.class, () -> QuestionButtonPayload.write("a"));
        assertThrows(IllegalArgumentException.class, () -> QuestionButtonPayload.answerForm("a"));
    }

    @Test
    void testNeitherParserAcceptsTheOthersPayloadForRealLengthIds() {
        String alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_";

        for (int length = 47; length <= 62; length++) {
            for (int start = 0; start < alphabet.length(); start++) {
                StringBuilder builder = new StringBuilder();

                for (int index = 0; index < length; index++) {
                    builder.append(alphabet.charAt((start + index * 7) % alphabet.length()));
                }

                String shortId = builder.toString();

                assertEquals(Optional.empty(), ApprovalButtonPayload.parse(QuestionButtonPayload.send(shortId)));
                assertEquals(Optional.empty(), ApprovalButtonPayload.parse(QuestionButtonPayload.sendForm(shortId)));
                assertEquals(Optional.empty(), ApprovalButtonPayload.parse(QuestionButtonPayload.pick(1, 2, shortId)));
                assertEquals(Optional.empty(), ApprovalButtonPayload.parse(QuestionButtonPayload.answerForm(shortId)));
                assertEquals(Optional.empty(), ApprovalButtonPayload.parse(QuestionButtonPayload.write(shortId)));
                assertEquals(Optional.empty(),
                    QuestionButtonPayload.parse(ApprovalButtonPayload.encode(shortId, true)));
                assertEquals(
                    Optional.empty(), QuestionButtonPayload.parse(ApprovalButtonPayload.encode(shortId, false)));
            }
        }
    }

    @Test
    void testTickMark() {
        assertEquals("✓ ", QuestionButtonPayload.TICK_MARK);
    }
}
