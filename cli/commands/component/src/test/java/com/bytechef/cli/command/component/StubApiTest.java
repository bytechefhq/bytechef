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

package com.bytechef.cli.command.component;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpServer;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class StubApiTest {

    @Test
    void testNoOtherListenerCanTakeTheAddressTheCommandsConnectTo() throws Exception {
        try (StubApi stub = StubApi.start(204, "")) {
            URI hostUri = URI.create(stub.host());
            InetSocketAddress connectAddress = new InetSocketAddress(
                InetAddress.getByName(hostUri.getHost()), hostUri.getPort());

            assertThrows(BindException.class, () -> {
                HttpServer otherListener = HttpServer.create(connectAddress, 0);

                otherListener.stop(0);
            });
        }
    }
}
