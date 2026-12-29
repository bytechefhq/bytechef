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

package com.bytechef.component.scrapingbee.util;

import static com.bytechef.component.scrapingbee.constant.ScrapingBeeConstants.COUNTRY_CODE;
import static com.bytechef.component.scrapingbee.constant.ScrapingBeeConstants.PROXY_TYPE;
import static com.bytechef.component.scrapingbee.constant.ScrapingBeeConstants.URL;
import static com.bytechef.component.scrapingbee.util.ScrapingBeeTestUtils.toQueryParameterMap;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ScrapingBeeUtilsTest {

    @Test
    void testRequestQueryParametersWithOnlyUrl() {
        Parameters parameters = MockParametersFactory.create(Map.of(URL, "https://example.com"));

        assertEquals(
            Map.of(URL, "https://example.com"),
            toQueryParameterMap(ScrapingBeeUtils.requestQueryParameters(parameters)));
    }

    @Test
    void testRequestQueryParametersStandardProxyKeepsCountryCode() {
        Parameters parameters = MockParametersFactory.create(
            Map.of(
                "url", "https://example.com", "proxyType", ScrapingBeeUtils.PROXY_TYPE_STANDARD, "country_code", "de",
                "render_js", false));

        assertEquals(
            Map.of("url", "https://example.com", "render_js", false, "country_code", "de"),
            toQueryParameterMap(ScrapingBeeUtils.requestQueryParameters(parameters)));
    }

    @Test
    void testRequestQueryParametersWithAllOptions() {
        Map<String, Object> options = Map.ofEntries(
            Map.entry("url", "https://example.com"),
            Map.entry("render_js", true),
            Map.entry("country_code", "de"),
            Map.entry("wait", 500),
            Map.entry("wait_for", "#content"),
            Map.entry("wait_browser", "networkidle0"),
            Map.entry("block_ads", true),
            Map.entry("block_resources", false),
            Map.entry("device", "mobile"),
            Map.entry("js_scenario", "{\"instructions\": []}"),
            Map.entry("cookies", "name=value"),
            Map.entry("session_id", 42));

        assertEquals(
            options,
            toQueryParameterMap(ScrapingBeeUtils.requestQueryParameters(MockParametersFactory.create(options))));
    }

    @Test
    void testToProviderExceptionReadsTheReasonFromABinaryResponse() {
        InputStream inputStream = new ByteArrayInputStream(
            "{\"message\": \"Invalid selector\"}".getBytes(StandardCharsets.UTF_8));

        ProviderException providerException = ScrapingBeeUtils.toProviderException(500, inputStream, Map.of());

        assertEquals(500, providerException.getStatusCode());
        assertEquals("500: {\"message\": \"Invalid selector\"}", providerException.getMessage());
    }

    @Test
    void testRequestQueryParametersPremiumProxy() {
        Parameters parameters = MockParametersFactory.create(
            Map.of(URL, "https://example.com", PROXY_TYPE, ScrapingBeeUtils.PROXY_TYPE_PREMIUM, COUNTRY_CODE, "de"));

        assertEquals(
            Map.of(URL, "https://example.com", "premium_proxy", true, COUNTRY_CODE, "de"),
            toQueryParameterMap(ScrapingBeeUtils.requestQueryParameters(parameters)));
    }

    @Test
    void testRequestQueryParametersStealthProxy() {
        Parameters parameters = MockParametersFactory.create(
            Map.of(URL, "https://example.com", PROXY_TYPE, ScrapingBeeUtils.PROXY_TYPE_STEALTH));

        assertEquals(
            Map.of(URL, "https://example.com", "stealth_proxy", true),
            toQueryParameterMap(ScrapingBeeUtils.requestQueryParameters(parameters)));
    }
}
