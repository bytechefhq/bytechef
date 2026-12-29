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

package com.bytechef.automation.ai.mcp.server;

import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.catalina.Context;
import org.apache.catalina.LifecycleException;
import org.apache.catalina.Pipeline;
import org.apache.catalina.Wrapper;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.valves.ValveBase;

/**
 * @author Ivica Cardic
 */
public final class StubMcpServer implements AutoCloseable {

    public static final String FETCH_PAGE = "fetch_page";
    public static final String SEARCH_PAGES = "search-pages";

    private static final TypeRef<Map<String, Object>> MAP_TYPE_REF = new TypeRef<>() {};

    private final List<McpSchema.CallToolRequest> callToolRequests = new CopyOnWriteArrayList<>();
    private final McpSyncServer mcpSyncServer;
    private final int port;
    private final Tomcat tomcat;

    private StubMcpServer(int port) {
        HttpServletStreamableServerTransportProvider transportProvider =
            HttpServletStreamableServerTransportProvider.builder()
                .mcpEndpoint("/mcp")
                .build();

        this.mcpSyncServer = McpServer.sync(transportProvider)
            .serverInfo("stub", "1.0.0")
            .capabilities(
                McpSchema.ServerCapabilities.builder()
                    .tools(true)
                    .build())
            .tools(createSearchPagesToolSpecification(), createFetchPageToolSpecification())
            .build();
        this.tomcat = createTomcat(port, transportProvider);

        Connector connector = tomcat.getConnector();

        this.port = connector.getLocalPort();
    }

    public static int findFreePort() {
        try (StubMcpServer stubMcpServer = start()) {
            return stubMcpServer.getPort();
        }
    }

    public static StubMcpServer start() {
        return new StubMcpServer(0);
    }

    public static StubMcpServer start(int port) {
        return new StubMcpServer(port);
    }

    public static List<McpRemoteTool> listTools(int port) {
        try (McpSyncClient mcpSyncClient = createMcpSyncClient(port)) {
            mcpSyncClient.initialize();

            McpSchema.ListToolsResult listToolsResult = mcpSyncClient.listTools();

            List<McpSchema.Tool> tools = listToolsResult.tools();

            return tools.stream()
                .map(StubMcpServer::toMcpRemoteTool)
                .toList();
        }
    }

    public static Map<String, Object> callTool(int port, String name, Map<String, Object> arguments) {
        try (McpSyncClient mcpSyncClient = createMcpSyncClient(port)) {
            mcpSyncClient.initialize();

            McpSchema.CallToolResult callToolResult = mcpSyncClient.callTool(
                new McpSchema.CallToolRequest(name, arguments));

            McpJsonMapper mcpJsonMapper = McpJsonDefaults.getMapper();

            return mcpJsonMapper.convertValue(callToolResult, MAP_TYPE_REF);
        }
    }

    public List<McpSchema.CallToolRequest> getCallToolRequests() {
        return List.copyOf(callToolRequests);
    }

    public int getPort() {
        return port;
    }

    @Override
    public void close() {
        mcpSyncServer.closeGracefully();

        try {
            tomcat.stop();
            tomcat.destroy();
        } catch (LifecycleException lifecycleException) {
            throw new IllegalStateException(lifecycleException);
        }
    }

    private McpServerFeatures.SyncToolSpecification createSearchPagesToolSpecification() {
        McpSchema.Tool tool = McpSchema.Tool.builder(
            SEARCH_PAGES,
            Map.of(
                "type", "object", "properties", Map.of("query", Map.of("type", "string")), "required",
                List.of("query")))
            .title("Search pages")
            .description("Searches the pages")
            .annotations(
                McpSchema.ToolAnnotations.builder()
                    .readOnlyHint(true)
                    .build())
            .build();

        return McpServerFeatures.SyncToolSpecification.builder()
            .tool(tool)
            .callHandler((exchange, callToolRequest) -> {
                callToolRequests.add(callToolRequest);

                Map<String, Object> arguments = callToolRequest.arguments();

                return McpSchema.CallToolResult.builder()
                    .textContent(List.of("found " + arguments.get("query")))
                    .build();
            })
            .build();
    }

    private McpServerFeatures.SyncToolSpecification createFetchPageToolSpecification() {
        McpSchema.Tool tool = McpSchema.Tool.builder(FETCH_PAGE, Map.of("type", "object"))
            .description("Fetches a page")
            .outputSchema(Map.of("type", "object", "properties", Map.of("content", Map.of("type", "string"))))
            .build();

        return McpServerFeatures.SyncToolSpecification.builder()
            .tool(tool)
            .callHandler((exchange, callToolRequest) -> {
                callToolRequests.add(callToolRequest);

                return McpSchema.CallToolResult.builder()
                    .textContent(List.of("page not found"))
                    .isError(true)
                    .build();
            })
            .build();
    }

    private static McpRemoteTool toMcpRemoteTool(McpSchema.Tool tool) {
        McpJsonMapper mcpJsonMapper = McpJsonDefaults.getMapper();

        McpSchema.ToolAnnotations toolAnnotations = tool.annotations();

        return new McpRemoteTool(
            tool.name(), tool.title(), tool.description(), tool.inputSchema(), tool.outputSchema(),
            toolAnnotations == null ? null : mcpJsonMapper.convertValue(toolAnnotations, MAP_TYPE_REF));
    }

    private static McpSyncClient createMcpSyncClient(int port) {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport.builder(
            "http://localhost:" + port)
            .endpoint("/mcp")
            .build();

        return McpClient.sync(transport)
            .requestTimeout(Duration.ofSeconds(10))
            .initializationTimeout(Duration.ofSeconds(10))
            .build();
    }

    private static Tomcat createTomcat(int port, HttpServletStreamableServerTransportProvider transportProvider) {
        try {
            Path baseDir = Files.createTempDirectory("stub-mcp-server");

            Tomcat tomcat = new Tomcat();

            tomcat.setBaseDir(baseDir.toString());
            tomcat.setPort(port);

            Context context = tomcat.addContext("", baseDir.toString());

            Pipeline pipeline = context.getPipeline();

            pipeline.addValve(new ApplicationClassLoaderValve());

            Wrapper wrapper = Tomcat.addServlet(context, "mcp", transportProvider);

            wrapper.setAsyncSupported(true);

            context.addServletMappingDecoded("/*", "mcp");

            tomcat.getConnector();
            tomcat.start();

            return tomcat;
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        } catch (LifecycleException lifecycleException) {
            throw new IllegalStateException(lifecycleException);
        }
    }

    /**
     * Handles requests with the class loader of the application instead of the one of the web application. The server
     * runs its tools on shared Reactor threads, which keep the context class loader of the request that created them.
     * They outlive this server, and the class loader of a stopped web application refuses to load anything.
     */
    private static final class ApplicationClassLoaderValve extends ValveBase {

        private ApplicationClassLoaderValve() {
            super(true);
        }

        @Override
        public void invoke(Request request, Response response) throws IOException, ServletException {
            Thread thread = Thread.currentThread();

            ClassLoader contextClassLoader = thread.getContextClassLoader();

            thread.setContextClassLoader(StubMcpServer.class.getClassLoader());

            try {
                getNext().invoke(request, response);
            } finally {
                thread.setContextClassLoader(contextClassLoader);
            }
        }
    }
}
