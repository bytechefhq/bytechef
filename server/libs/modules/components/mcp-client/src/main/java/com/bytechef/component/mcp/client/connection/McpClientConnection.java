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

package com.bytechef.component.mcp.client.connection;

import static com.bytechef.component.definition.Authorization.AUTHORIZATION_URL;
import static com.bytechef.component.definition.Authorization.CLIENT_ID;
import static com.bytechef.component.definition.Authorization.CLIENT_SECRET;
import static com.bytechef.component.definition.Authorization.HEADER_PREFIX;
import static com.bytechef.component.definition.Authorization.KEY;
import static com.bytechef.component.definition.Authorization.SCOPES;
import static com.bytechef.component.definition.Authorization.TOKEN;
import static com.bytechef.component.definition.Authorization.TOKEN_URL;
import static com.bytechef.component.definition.Authorization.VALUE;
import static com.bytechef.component.definition.ComponentDsl.authorization;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.mcp.client.constant.McpClientConstants.HTTP_SSE;
import static com.bytechef.component.mcp.client.constant.McpClientConstants.HTTP_STREAMABLE;
import static com.bytechef.component.mcp.client.constant.McpClientConstants.TRANSPORT_TYPE;
import static com.bytechef.component.mcp.client.constant.McpClientConstants.URL;

import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ComponentDsl.ModifiableConnectionDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class McpClientConnection {

    public static final ModifiableConnectionDefinition CONNECTION_DEFINITION = connection()
        .properties(
            string(URL)
                .label("Server URL")
                .description("The URL of the MCP server to connect to.")
                .required(true),
            string(TRANSPORT_TYPE)
                .label("Transport Type")
                .description("The transport protocol to use for connecting to the MCP server.")
                .options(
                    option("HTTP Streamable", HTTP_STREAMABLE),
                    option("SSE", HTTP_SSE))
                .defaultValue(HTTP_STREAMABLE)
                .required(true))
        .baseUri((connectionParameters, context) -> getServerOrigin(connectionParameters.getString(URL)))
        .authorizationRequired(false)
        .authorizations(
            authorization(AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE)
                .title("OAuth2 (PKCE)")
                .description(
                    "Sign in to the MCP server with PKCE. Leave the Authorization URL and Token URL empty and " +
                        "ByteChef discovers the authorization server and registers itself, with no client id or " +
                        "secret needed. Fill them in to use an OAuth app registered with the server instead.")
                .properties(
                    string(CLIENT_ID)
                        .label("Client Id")
                        .description("The client id of an OAuth app registered with the MCP server."),
                    string(CLIENT_SECRET)
                        .label("Client Secret")
                        .description("The client secret of that OAuth app; leave empty for a public client."),
                    string(AUTHORIZATION_URL)
                        .label("Authorization URL")
                        .description("The authorization endpoint of the server's OAuth app."),
                    string(TOKEN_URL)
                        .label("Token URL")
                        .description("The token endpoint of the server's OAuth app."),
                    string(HEADER_PREFIX)
                        .label("Header Prefix")
                        .defaultValue(Authorization.BEARER),
                    string(SCOPES)
                        .label("Scopes")
                        .description("Optional comma-delimited list of scopes")
                        .controlType(ControlType.TEXT_AREA))
                .protectedResourceUrl((connectionParameters, context) -> connectionParameters.getRequiredString(URL)),
            authorization(AuthorizationType.BEARER_TOKEN)
                .title("Bearer Token")
                .properties(
                    string(TOKEN)
                        .label("Token")
                        .required(true)),
            authorization(AuthorizationType.API_KEY)
                .title("API Key")
                .description(
                    "Send a key in a header you name, for servers that expect it somewhere other than a Bearer " +
                        "token, such as an x-api-key header.")
                .properties(
                    string(KEY)
                        .label("Header Name")
                        .description("The name of the header that carries the key.")
                        .defaultValue("X-API-Key")
                        .required(true),
                    string(VALUE)
                        .label("Value")
                        .description("The key to send.")
                        .required(true),
                    string(HEADER_PREFIX)
                        .label("Value Prefix")
                        .description(
                            "Text sent before the key, separated by a space, such as App. Leave empty to send " +
                                "the key alone."))
                .apply(McpClientConnection::applyApiKey),
            authorization(AuthorizationType.OAUTH2_AUTHORIZATION_CODE)
                .title("OAuth2 (manual)")
                .properties(
                    string(AUTHORIZATION_URL)
                        .label("Authorization URL")
                        .required(true),
                    string(TOKEN_URL)
                        .label("Token URL")
                        .required(true),
                    string(CLIENT_ID)
                        .label("Client Id")
                        .required(true),
                    string(CLIENT_SECRET)
                        .label("Client Secret")
                        .required(true),
                    string(HEADER_PREFIX)
                        .label("Header Prefix")
                        .defaultValue(Authorization.BEARER),
                    string(SCOPES)
                        .label("Scopes")
                        .description("Optional comma-delimited list of scopes")
                        .controlType(ControlType.TEXT_AREA)),
            authorization(AuthorizationType.OAUTH2_CLIENT_CREDENTIALS)
                .title("OAuth2 Client Credentials")
                .properties(
                    string(TOKEN_URL)
                        .label("Token URL")
                        .required(true),
                    string(CLIENT_ID)
                        .label("Client Id")
                        .required(true),
                    string(CLIENT_SECRET)
                        .label("Client Secret")
                        .required(true),
                    string(HEADER_PREFIX)
                        .label("Header Prefix")
                        .defaultValue(Authorization.BEARER),
                    string(SCOPES)
                        .label("Scopes")
                        .description("Optional comma-delimited list of scopes")
                        .controlType(ControlType.TEXT_AREA)));

    private McpClientConnection() {
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static ApplyResponse applyApiKey(Parameters connectionParameters, Context context) {
        String value = connectionParameters.getRequiredString(VALUE);
        String valuePrefix = connectionParameters.getString(HEADER_PREFIX);

        if (valuePrefix != null && !valuePrefix.isBlank()) {
            value = valuePrefix.strip() + " " + value;
        }

        return ApplyResponse.ofHeaders(Map.of(connectionParameters.getRequiredString(KEY), List.of(value)));
    }

    private static String getServerOrigin(String url) {
        if (url == null) {
            return null;
        }

        try {
            URI uri = new URI(url.strip());

            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }

            return uri.getScheme() + "://" + uri.getHost() + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
        } catch (URISyntaxException exception) {
            return null;
        }
    }
}
