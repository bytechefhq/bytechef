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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class BotFrameworkServiceUrlsTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "https://smba.trafficmanager.net/teams/", "https://smba.trafficmanager.net/teams/v3/conversations",
        "https://smba.trafficmanager.net/teams", "https://smba.trafficmanager.net/amer/",
        "https://smba.trafficmanager.net/emea/",
        "https://smba.trafficmanager.net/au/72f988bf-86f1-41af-91ab-2d7cd011db47/"
    })
    void testTeamsAddressIsAllowed(String serviceUrl) {
        assertThat(BotFrameworkServiceUrls.isAllowedForProactiveSend(serviceUrl)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        " ", "https://smba.trafficmanager.net", "https://smba.trafficmanager.net/", "https://smba.trafficmanager.net//",
        "https://smba.trafficmanager.net//evil.com/",
        "https://smba.trafficmanager.net/../amer/", "https://smba.trafficmanager.net:443/amer/",
        "https://smba.trafficmanager.net.evil.com/amer/",
        "https://smba.trafficmanager.net/amer/%2e%2e/", "https://smba.trafficmanager.net/amer/?to=evil",
        "http://smba.trafficmanager.net/amer/",
        "https://smba.trafficmanager.net.evil.com/", "https://smba.trafficmanager.net.evil.com/teams/",
        "http://smba.trafficmanager.net/teams/", "https://smba.trafficmanager.net@evil.com/",
        "https://smba.trafficmanager.net@evil.com/teams/", "https://user@smba.trafficmanager.net/teams/",
        "https://smba.trafficmanager.net:443/teams/", "https://smba.trafficmanager.net:8443/teams/",
        "https://SMBA.trafficmanager.net/teams/", "HTTPS://smba.trafficmanager.net/teams/",
        "https://smba.trafficmanager.net/teams/../evil/",
        "https://smba.trafficmanager.net/teams/..", "https://smba.trafficmanager.net/teams/./v3",
        "https://smba.trafficmanager.net/teams/%2e%2e/evil/", "https://smba.trafficmanager.net/teams/%2E%2E%2Fevil/",
        "https://smba.trafficmanager.net/%74eams/", "https://smba.trafficmanager.net%2Fteams/",
        "https://smba.trafficmanager.net/teams/..;/evil/", "https://smba.trafficmanager.net/teams/..\\evil/",
        "https://smba.trafficmanager.net\\@evil.com/teams/", "https://smba.trafficmanager.net/teams//evil.com/",
        "https://smba.trafficmanager.net/teams/?to=evil", "https://smba.trafficmanager.net/teams/#evil",
        "https://smba.trafficmanager.net/teams/\n", " https://smba.trafficmanager.net/teams/",
        "https://evil.com/https://smba.trafficmanager.net/teams/"
    })
    void testOtherAddressIsRefused(String serviceUrl) {
        assertThat(BotFrameworkServiceUrls.isAllowedForProactiveSend(serviceUrl)).isFalse();
    }

    @Test
    void testVeryLongAddressDoesNotThrow() {
        String serviceUrl = "https://smba.trafficmanager.net/teams/" + "a/".repeat(200_000);

        assertThat(BotFrameworkServiceUrls.isAllowedForProactiveSend(serviceUrl)).isTrue();
    }
}
