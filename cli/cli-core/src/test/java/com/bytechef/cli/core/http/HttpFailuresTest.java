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

package com.bytechef.cli.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.core.error.CliException;
import java.io.IOException;
import java.io.Serial;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * @author Ivica Cardic
 */
class HttpFailuresTest {

    @ParameterizedTest
    @MethodSource("unreachableCauses")
    void testAnUnreachableHostNamesTheCause(Throwable cause) {
        ApiFailure apiFailure = new ApiFailure(cause);

        CliException cliException = HttpFailures.toCliException(0, apiFailure.getMessage(), null, apiFailure);

        assertEquals(1, cliException.exitCode());
        assertEquals("Cannot reach ByteChef: " + cause + ".", cliException.getMessage());
    }

    @ParameterizedTest
    @MethodSource("unusableReplyCauses")
    void testAReplyThatCouldNotBeReadMayHaveReachedByteChef(Throwable cause) {
        ApiFailure apiFailure = new ApiFailure(cause);

        CliException cliException = HttpFailures.toCliException(0, apiFailure.getMessage(), null, apiFailure);

        assertEquals(1, cliException.exitCode());
        assertEquals(
            "ByteChef gave no usable reply. The request may have reached ByteChef: check before retrying.",
            cliException.getMessage());
    }

    @Test
    void testStatusZeroWithoutACauseMayHaveReachedByteChef() {
        CliException cliException = HttpFailures.toCliException(0, "java.io.IOException: closed", null);

        assertEquals(
            "ByteChef gave no usable reply. The request may have reached ByteChef: check before retrying.",
            cliException.getMessage());
    }

    @Test
    void testNoUsableReplyNamesTheCommandToCheck() {
        CliException cliException = HttpFailures.noUsableReply("bytechef automation connection list");

        assertEquals(1, cliException.exitCode());
        assertEquals(
            "ByteChef gave no usable reply. The request may have reached ByteChef: run 'bytechef automation "
                + "connection list' before retrying.",
            cliException.getMessage());
    }

    @Test
    void testATimeoutIsSeenThroughTheCauseChain() {
        ApiFailure readTimeout = new ApiFailure(new IOException(new HttpTimeoutException("request timed out")));
        ApiFailure parseFailure = new ApiFailure(new IOException("Unexpected character"));

        assertTrue(HttpFailures.isTimedOut(readTimeout));
        assertFalse(HttpFailures.isUnreachable(readTimeout));
        assertFalse(HttpFailures.isTimedOut(parseFailure));
    }

    @Test
    void testACyclicCauseChainEnds() {
        IOException first = new IOException("first");
        IOException second = new IOException("second", first);

        first.initCause(second);

        assertFalse(HttpFailures.isUnreachable(first));
    }

    static Stream<Throwable> unreachableCauses() {
        return Stream.of(
            new ConnectException("Connection refused"), new UnknownHostException("bytechef.invalid"),
            new IOException(new UnresolvedAddressException()),
            new HttpConnectTimeoutException("HTTP connect timed out"));
    }

    static Stream<Throwable> unusableReplyCauses() {
        return Stream.of(
            new IOException("Unexpected character ('<' (code 60))"), new HttpTimeoutException("request timed out"),
            new IOException("Response body is empty"));
    }

    @Test
    void testUnauthorizedAndForbiddenAreReportedApart() {
        CliException unauthorizedException = HttpFailures.toCliException(401, null, null);
        CliException forbiddenException = HttpFailures.toCliException(
            403, null, "{\"detail\":\"Access is denied.\"}");

        assertEquals(2, unauthorizedException.exitCode());
        assertEquals("Authentication failed (HTTP 401).", unauthorizedException.getMessage());
        assertEquals(2, forbiddenException.exitCode());
        assertEquals("Not allowed (HTTP 403): Access is denied.", forbiddenException.getMessage());
    }

    @Test
    void testProblemDetailFollowsTheStatus() {
        CliException cliException = HttpFailures.toCliException(
            400, null, "{\"title\":\"Bad Request\",\"detail\":\"Connection id=7 is used.\"}");

        assertEquals(1, cliException.exitCode());
        assertEquals("Request failed (HTTP 400): Connection id=7 is used.", cliException.getMessage());
    }

    @Test
    void testCodeAndMessageBodyFollowsTheStatus() {
        CliException cliException = HttpFailures.toCliException(
            404, null, "{\"code\":\"APP_NOT_FOUND\",\"message\":\"App 3 does not exist.\"}");

        assertEquals(3, cliException.exitCode());
        assertEquals("Not found (HTTP 404): APP_NOT_FOUND: App 3 does not exist.", cliException.getMessage());
    }

    @Test
    void testUpgradeRequiredUsesTheServerDetail() {
        CliException cliException = HttpFailures.toCliException(
            426, null, "{\"detail\":\"Update the bytechef CLI to 1.2.0.\"}");

        assertEquals("Update the bytechef CLI to 1.2.0.", cliException.getMessage());
    }

    @Test
    void testABodyThatIsNotJsonAddsNoDetail() {
        CliException cliException = HttpFailures.toCliException(502, null, "<html>Bad Gateway</html>");

        assertEquals("Request failed (HTTP 502).", cliException.getMessage());
    }

    private static final class ApiFailure extends Exception {

        @Serial
        private static final long serialVersionUID = 1L;

        ApiFailure(Throwable cause) {
            super(cause);
        }
    }
}
