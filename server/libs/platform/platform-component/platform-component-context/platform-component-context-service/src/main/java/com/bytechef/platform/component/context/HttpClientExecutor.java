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

package com.bytechef.platform.component.context;

import static com.bytechef.component.definition.Context.Http.ResponseType;

import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MimeTypeUtils;
import com.bytechef.commons.util.PrivateAddressGuardedHttpClient;
import com.bytechef.commons.util.UrlValidationException;
import com.bytechef.commons.util.UrlValidatorUtils;
import com.bytechef.commons.util.XmlUtils;
import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.Configuration;
import com.bytechef.component.definition.Context.Http.RequestMethod;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.exception.HttpResponseTooLargeException;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.OperationDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.util.RefreshCredentialsUtils;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.tenant.TenantContext;
import com.github.mizosoft.methanol.FormBodyPublisher;
import com.github.mizosoft.methanol.MediaType;
import com.github.mizosoft.methanol.Methanol;
import com.github.mizosoft.methanol.MoreBodyPublishers;
import com.github.mizosoft.methanol.MultipartBodyPublisher;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Type;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.Socket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.util.Assert;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 */
class HttpClientExecutor {

    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(4);
    private static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofMinutes(5);
    private static final int MAX_ERROR_BODY_LENGTH = 32_768;
    private static final int MAX_LOGGED_BODY_LENGTH = 32_768;
    private static final int MAX_PORT = 65_535;
    private static final Pattern PROXY_PATTERN = Pattern.compile(
        "(?<host>[\\w.-]+|\\[[0-9a-fA-F:.]+]):(?<port>\\d{1,5})");
    private static final String SENSITIVE_KEY_WORDS =
        "password|passwd|passphrase|secret|token|api[_-]?key|authorization|credential|cookie";
    private static final Pattern SENSITIVE_FORM_PAIR_PATTERN = Pattern.compile(
        "(?i)((?:^|(?<=[&?\\s]))[^=&\\s\"<>]*(?:" + SENSITIVE_KEY_WORDS + ")[^=&\\s\"<>]*=)[^&\\s]*");
    private static final Pattern SENSITIVE_JSON_PAIR_PATTERN = Pattern.compile(
        "(?i)(\"[^\"\\\\]*(?:" + SENSITIVE_KEY_WORDS + ")[^\"\\\\]*\"\\s*:\\s*)\"(?:[^\"\\\\]|\\\\.)*\"");
    private static final Pattern SENSITIVE_KEY_PATTERN = Pattern.compile("(?i)" + SENSITIVE_KEY_WORDS);
    private static final Pattern SENSITIVE_XML_ELEMENT_PATTERN = Pattern.compile(
        "(?i)(<([\\w:.-]*(?:" + SENSITIVE_KEY_WORDS + ")[\\w:.-]*)(?=[\\s>])[^>]*>)[^<]*(</\\2>)");

    private final Set<String> allowedPrivateHosts;
    private final ApplicationContext applicationContext;
    private final TempFileStorage tempFileStorage;

    @SuppressFBWarnings("EI")
    public HttpClientExecutor(
        ApplicationContext applicationContext, ApplicationProperties.Component.Http httpProperties,
        TempFileStorage tempFileStorage) {

        this.allowedPrivateHosts = Set.copyOf(httpProperties.getAllowedPrivateHosts());
        this.applicationContext = applicationContext;
        this.tempFileStorage = tempFileStorage;
    }

    public Response execute(
        String urlString, Map<String, List<String>> headers, Map<String, List<String>> queryParameters,
        @Nullable Body body, Configuration configuration, RequestMethod requestMethod, String componentName,
        int componentVersion, @Nullable String componentOperationName,
        @Nullable ComponentConnection componentConnection, Context context,
        ConnectionValueMasker connectionValueMasker) throws Exception {

        HttpResponse<?> httpResponse;

        try (HttpClient httpClient = createHttpClient(
            headers, queryParameters, configuration, componentName, componentVersion, componentOperationName,
            componentConnection, context, connectionValueMasker)) {

            HttpRequest httpRequest = createHttpRequestBuilder(
                urlString, requestMethod, headers, queryParameters, body, componentName, componentConnection, context)
                    .timeout(resolveRequestTimeout(configuration))
                    .build();

            context.log(log -> log.debug(
                "uri: {}, requestMethod: {}, headers: {}, queryParameters: {}, responseType: {}",
                describeUri(httpRequest.uri(), connectionValueMasker), requestMethod,
                maskSensitiveEntries(connectionValueMasker.maskHeaders(headers)),
                maskSensitiveEntries(connectionValueMasker.maskQueryParameters(queryParameters)),
                configuration.getResponseType()));

            if (body != null) {
                context.log(log -> log.trace(
                    "bodyContentType: {}, body: {}", body.getContentType(), describeBody(body, connectionValueMasker)));
            }

            try {
                httpResponse = httpClient.send(httpRequest, createResponseBodyHandler(configuration));
            } catch (InterruptedException interruptedException) {
                Thread thread = Thread.currentThread();

                thread.interrupt();

                throw interruptedException;
            }

            return handleResponse(httpResponse, configuration, context, connectionValueMasker);
        }
    }

    BodyPublisher createBodyPublisher(@Nullable Body body) {
        BodyPublisher bodyPublisher;

        if (body == null) {
            bodyPublisher = BodyPublishers.noBody();
        } else {
            if (body.getContentType() == Http.BodyContentType.BINARY &&
                body.getContent() instanceof FileEntry fileEntry) {

                bodyPublisher = getBinaryBodyPublisher(body, fileEntry);
            } else if (body.getContentType() == Http.BodyContentType.FORM_DATA) {
                bodyPublisher = getFormDataBodyPublisher(body);
            } else if (body.getContentType() == Http.BodyContentType.FORM_URL_ENCODED) {
                bodyPublisher = getFormUrlEncodedBodyPublisher(body);
            } else if (body.getContentType() == Http.BodyContentType.JSON) {
                bodyPublisher = getJsonBodyPublisher(body);
            } else if (body.getContentType() == Http.BodyContentType.XML) {
                bodyPublisher = getXmlBodyPublisher(body);
            } else {
                bodyPublisher = getStringBodyPublisher(body);
            }
        }

        return bodyPublisher;
    }

    /**
     * Renders a request body for the execution log in the form it is sent to the target service, with the values of
     * credential-like keys (see {@link #SENSITIVE_KEY_WORDS}) replaced by {@link ConnectionValueMasker#MASK}.
     * Structured bodies (JSON, XML, form URL encoded, form data) are masked by key before they are serialized; a body
     * that is already text is masked on a best-effort basis by pattern. Files are named instead of being read, because
     * their content is binary and can be large.
     *
     * @param body                  the request body
     * @param connectionValueMasker the masker whose secrets are not split by the cut
     * @return the loggable body, cut to {@link #MAX_LOGGED_BODY_LENGTH} characters
     */
    String describeBody(Body body, ConnectionValueMasker connectionValueMasker) {
        Object content = body.getContent();
        Http.BodyContentType bodyContentType = body.getContentType();
        String description;

        if (content == null) {
            description = "";
        } else if (bodyContentType == Http.BodyContentType.BINARY && content instanceof FileEntry fileEntry) {
            description = describeFileEntry(fileEntry);
        } else if (bodyContentType == Http.BodyContentType.FORM_DATA) {
            Map<String, Object> parts = new LinkedHashMap<>();

            for (Map.Entry<?, ?> parameter : maskSensitiveEntries((Map<?, ?>) content).entrySet()) {
                Object value = parameter.getValue();

                parts.put(
                    String.valueOf(parameter.getKey()),
                    value instanceof FileEntry fileEntry ? describeFileEntry(fileEntry) : value);
            }

            description = JsonUtils.write(parts);
        } else if (bodyContentType == Http.BodyContentType.FORM_URL_ENCODED) {
            FormBodyPublisher formBodyPublisher = createFormBodyPublisher(maskSensitiveEntries((Map<?, ?>) content));

            description = formBodyPublisher.encodedString();
        } else if (bodyContentType == Http.BodyContentType.JSON) {
            description = JsonUtils.write(maskSensitiveValues(content));
        } else if (bodyContentType == Http.BodyContentType.XML) {
            description = XmlUtils.write(maskSensitiveValues(content));
        } else {
            String text = content.toString();

            // Cut before masking, so the cost of the patterns does not grow with the size of the body

            description = maskSensitiveText(
                connectionValueMasker.mask(connectionValueMasker.cut(text, MAX_LOGGED_BODY_LENGTH)));

            return text.length() > MAX_LOGGED_BODY_LENGTH ? truncate(description, text.length()) : description;
        }

        if (description.length() > MAX_LOGGED_BODY_LENGTH) {
            return truncate(
                connectionValueMasker.cut(description, MAX_LOGGED_BODY_LENGTH), description.length());
        }

        return description;
    }

    HttpClient createHttpClient(
        Map<String, List<String>> headers, Map<String, List<String>> queryParameters, Configuration configuration,
        String componentName, int componentVersion, @Nullable String componentOperationName,
        @Nullable ComponentConnection componentConnection, Context context,
        ConnectionValueMasker connectionValueMasker) {

        Methanol.Builder builder = Methanol.newBuilder();

        if (configuration.isAllowUnauthorizedCerts()) {
            try {
                SSLContext sslContext = SSLContext.getInstance("TLS");

                sslContext.init(
                    null, new TrustManager[] {
                        new UnauthorizedCertsX509ExtendedTrustManager()
                    },
                    null);

                builder.sslContext(sslContext);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }

        if (!configuration.isDisableAuthorization() && (componentConnection != null) &&
            componentConnection.authorizationType() != null) {

            applyAuthorization(
                headers, queryParameters, componentName, componentConnection, context, connectionValueMasker);

            builder.interceptor(
                getInterceptor(
                    componentName, componentVersion, componentOperationName, componentConnection.version(),
                    componentConnection.authorizationType(), componentConnection.canCredentialsBeRefreshed(),
                    configuration.isIgnoreResponseCode(), connectionValueMasker, context));
        }

        HttpClient.Redirect redirect = resolveRedirect(configuration);

        builder.followRedirects(redirect);

        String proxy = configuration.getProxy();

        if (StringUtils.isNoneEmpty(proxy)) {
            builder.proxy(ProxySelector.of(toProxyAddress(proxy)));
        }

        builder.connectTimeout(resolveConnectTimeout(configuration));

        return new PrivateAddressGuardedHttpClient(builder, allowedPrivateHosts, redirect);
    }

    Duration defaultRequestTimeout() {
        return DEFAULT_REQUEST_TIMEOUT;
    }

    Duration resolveConnectTimeout(Configuration configuration) {
        Duration connectTimeout = configuration.getConnectTimeout();

        return connectTimeout == null ? DEFAULT_CONNECT_TIMEOUT : connectTimeout;
    }

    Duration resolveRequestTimeout(Configuration configuration) {
        Duration requestTimeout = configuration.getRequestTimeout();

        return requestTimeout == null ? defaultRequestTimeout() : requestTimeout;
    }

    HttpRequest createHttpRequest(
        String urlString, RequestMethod requestMethod, Map<String, List<String>> headers,
        @Nullable Map<String, List<String>> queryParameters, @Nullable Body body, String componentName,
        @Nullable ComponentConnection componentConnection, Context context) {

        return createHttpRequestBuilder(
            urlString, requestMethod, headers, queryParameters, body, componentName, componentConnection, context)
                .build();
    }

    HttpRequest.Builder createHttpRequestBuilder(
        String urlString, RequestMethod requestMethod, Map<String, List<String>> headers,
        @Nullable Map<String, List<String>> queryParameters, @Nullable Body body, String componentName,
        @Nullable ComponentConnection componentConnection, Context context) {

        HttpRequest.Builder httpRequestBuilder = HttpRequest.newBuilder()
            .method(requestMethod.name(), createBodyPublisher(body));

        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            for (String value : entry.getValue()) {
                httpRequestBuilder.header(entry.getKey(), value);
            }
        }

        httpRequestBuilder.uri(
            createURI(
                getConnectionUrl(urlString, componentName, componentConnection, context),
                queryParameters == null ? Collections.emptyMap() : queryParameters));

        return httpRequestBuilder;
    }

    Response handleResponse(
        HttpResponse<?> httpResponse, Configuration configuration, Context context,
        ConnectionValueMasker connectionValueMasker) {

        HttpHeaders httpHeaders = httpResponse.headers();
        ResponseType responseType = configuration.getResponseType();
        int statusCode = httpResponse.statusCode();
        Object httpResponseBody = httpResponse.body();

        if ((responseType == null) || isEmpty(httpResponseBody)) {
            return new ResponseImpl(httpHeaders.map(), null, statusCode);
        }

        return switch (responseType.getType()) {
            case ResponseType.Type.BINARY -> new ResponseImpl(
                httpHeaders.map(),
                readBinaryResponseBody(configuration, httpHeaders, (InputStream) httpResponseBody, statusCode, context),
                statusCode);
            case ResponseType.Type.JSON -> new ResponseImpl(
                httpHeaders.map(),
                readResponseBody(httpResponse, responseType, JsonUtils::read, context, connectionValueMasker),
                statusCode);
            case ResponseType.Type.XML -> new ResponseImpl(
                httpHeaders.map(),
                readResponseBody(httpResponse, responseType, XmlUtils::read, context, connectionValueMasker),
                statusCode);
            default -> new ResponseImpl(httpHeaders.map(), httpResponseBody.toString(), statusCode);
        };
    }

    HttpResponse.BodyHandler<?> createResponseBodyHandler(Configuration configuration) {
        HttpResponse.BodyHandler<?> bodyHandler;
        ResponseType responseType = configuration.getResponseType();

        if (responseType == null) {
            bodyHandler = HttpResponse.BodyHandlers.discarding();
        } else {
            if (responseType.getType() == Http.ResponseType.BINARY.getType()) {
                bodyHandler = HttpResponse.BodyHandlers.ofInputStream();
            } else {
                bodyHandler = HttpResponse.BodyHandlers.ofString();
            }
        }

        return bodyHandler;
    }

    private static HttpClient.Redirect resolveRedirect(Configuration configuration) {
        if (configuration.isFollowAllRedirects()) {
            return HttpClient.Redirect.ALWAYS;
        }

        return configuration.isFollowRedirect() ? HttpClient.Redirect.NORMAL : HttpClient.Redirect.NEVER;
    }

    private void addFileEntry(MultipartBodyPublisher.Builder builder, String name, FileEntry fileEntry) {
        builder.formPart(
            name, fileEntry.getName(),
            MoreBodyPublishers.ofMediaType(
                BodyPublishers.ofInputStream(getInputStreamSupplier(fileEntry)),
                MediaType.parse(fileEntry.getMimeType())));
    }

    private void applyAuthorization(
        Map<String, List<String>> headers, Map<String, List<String>> queryParameters, String componentName,
        @Nullable ComponentConnection componentConnection, Context context,
        ConnectionValueMasker connectionValueMasker) {

        if (componentConnection == null) {
            return;
        }

        ConnectionDefinitionService connectionDefinitionService = getConnectionDefinitionService();

        ApplyResponse applyResponse = connectionDefinitionService.executeAuthorizationApply(
            componentName, componentConnection.version(),
            Objects.requireNonNull(componentConnection.authorizationType()), componentConnection.getParameters(),
            context);

        if (applyResponse != null) {
            connectionValueMasker.addAuthorization(applyResponse);

            headers.putAll(applyResponse.getHeaders());
            queryParameters.putAll(applyResponse.getQueryParameters());
        }
    }

    private URI createURI(String urlString, Map<String, List<String>> queryParameters) {
        URI uri;

        if (queryParameters.isEmpty()) {
            uri = URI.create(urlString);
        } else {
            String parameter = queryParameters
                .entrySet()
                .stream()
                .flatMap(entry -> entry.getValue()
                    .stream()
                    .map(value -> URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8) + "=" +
                        URLEncoder.encode(value, StandardCharsets.UTF_8)))
                .collect(Collectors.joining("&"));

            uri = URI.create(urlString + '?' + parameter);
        }

        return uri;
    }

    private BodyPublisher getBinaryBodyPublisher(Body body, FileEntry fileEntry) {
        return MoreBodyPublishers.ofMediaType(
            BodyPublishers.ofInputStream(getInputStreamSupplier(fileEntry)),
            MediaType.parse(body.getMimeType() == null ? fileEntry.getMimeType() : body.getMimeType()));
    }

    private Supplier<InputStream> getInputStreamSupplier(FileEntry fileEntry) {
        String tenantId = TenantContext.getCurrentTenantId();

        return () -> TenantContext.callWithTenantId(
            tenantId, () -> tempFileStorage.getInputStream(((FileEntryImpl) fileEntry).getFileEntry()));
    }

    private ConnectionDefinitionService getConnectionDefinitionService() {
        return applicationContext.getBean(ConnectionDefinitionService.class);
    }

    private String getConnectionUrl(
        String urlString, String componentName, @Nullable ComponentConnection componentConnection, Context context) {

        if (urlString.contains("://") || (componentConnection == null)) {
            return urlString;
        }

        ConnectionDefinitionService connectionDefinitionService = getConnectionDefinitionService();

        return connectionDefinitionService.executeBaseUri(componentName, componentConnection, context)
            .map(baseUri -> baseUri + urlString)
            .orElseThrow(() -> new RuntimeException("Failed to get baseUri for component: " + componentName));
    }

    private BodyPublisher getFormDataBodyPublisher(Body body) {
        Map<?, ?> bodyParameters = (Map<?, ?>) body.getContent();

        MultipartBodyPublisher.Builder builder = MultipartBodyPublisher.newBuilder();

        for (Map.Entry<?, ?> parameter : bodyParameters.entrySet()) {
            if (parameter.getValue() instanceof FileEntry fileEntry) {
                addFileEntry(builder, (String) parameter.getKey(), fileEntry);
            } else {
                builder.textPart((String) parameter.getKey(), parameter.getValue());
            }
        }

        return builder.build();
    }

    private BodyPublisher getFormUrlEncodedBodyPublisher(Body body) {
        return createFormBodyPublisher((Map<?, ?>) body.getContent());
    }

    private FormBodyPublisher createFormBodyPublisher(Map<?, ?> bodyParameters) {
        FormBodyPublisher.Builder builder = FormBodyPublisher.newBuilder();

        processParameters("", bodyParameters, builder);

        return builder.build();
    }

    private static String maskSensitiveText(String text) {
        Matcher jsonPairMatcher = SENSITIVE_JSON_PAIR_PATTERN.matcher(text);

        String maskedText =
            jsonPairMatcher.replaceAll("$1\"" + Matcher.quoteReplacement(ConnectionValueMasker.MASK) + "\"");

        Matcher xmlElementMatcher = SENSITIVE_XML_ELEMENT_PATTERN.matcher(maskedText);

        maskedText = xmlElementMatcher.replaceAll("$1" + Matcher.quoteReplacement(ConnectionValueMasker.MASK) + "$3");

        Matcher formPairMatcher = SENSITIVE_FORM_PAIR_PATTERN.matcher(maskedText);

        return formPairMatcher.replaceAll("$1" + Matcher.quoteReplacement(ConnectionValueMasker.MASK));
    }

    private static Map<Object, Object> maskSensitiveEntries(Map<?, ?> map) {
        Map<Object, Object> maskedMap = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            Object entryValue = entry.getValue();
            Matcher sensitiveKeyMatcher = SENSITIVE_KEY_PATTERN.matcher(String.valueOf(entry.getKey()));

            maskedMap.put(
                entry.getKey(),
                entryValue != null && sensitiveKeyMatcher.find() ? ConnectionValueMasker.MASK
                    : maskSensitiveValues(entryValue));
        }

        return maskedMap;
    }

    private static @Nullable Object maskSensitiveValues(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            return maskSensitiveEntries(map);
        }

        if (value instanceof List<?> list) {
            List<Object> maskedList = new ArrayList<>();

            for (Object item : list) {
                maskedList.add(maskSensitiveValues(item));
            }

            return maskedList;
        }

        return value;
    }

    /**
     * Renders a request URI for the execution log with the values of credential-like query parameters and of the query
     * parameters of the connection masked. The log entry masks the secrets that the path repeats.
     */
    static String describeUri(URI uri, ConnectionValueMasker connectionValueMasker) {
        Matcher formPairMatcher = SENSITIVE_FORM_PAIR_PATTERN.matcher(
            connectionValueMasker.maskQuery(connectionValueMasker.mask(uri.toString())));

        return formPairMatcher.replaceAll("$1" + Matcher.quoteReplacement(ConnectionValueMasker.MASK));
    }

    private static String truncate(String description, int totalLength) {
        return description + "... (truncated, " + totalLength + " characters in total)";
    }

    private static String describeFileEntry(FileEntry fileEntry) {
        return "<file: " + fileEntry.getName() + ", mimeType: " + fileEntry.getMimeType() + ">";
    }

    private void processParameters(String prefix, Map<?, ?> parameters, FormBodyPublisher.Builder builder) {
        parameters.forEach((key, value) -> {
            Assert.notNull(value, "Expected value for " + key);

            String newKey = prefix.isEmpty() ? key.toString() : prefix + "[" + key + "]";

            if (value instanceof Map<?, ?> nestedMap) {
                processParameters(newKey, nestedMap, builder);
            } else if (value instanceof List<?> list) {
                for (int i = 0; i < list.size(); i++) {
                    Object item = list.get(i);

                    builder.query(newKey + "[" + i + "]", item.toString());
                }
            } else {
                builder.query(newKey, value.toString());
            }
        });
    }

    /**
     * Gets interceptor that scans valid response bodyContent for information on token refresh errors.
     *
     * @param componentName          the name of the component
     * @param componentVersion       the version of the component
     * @param componentOperationName the name of the component operation
     * @param connectionVersion      the version of the connection
     * @param authorizationType      the type of authorization
     * @param credentialsBeRefreshed whether credentials can be refreshed
     * @param ignoreResponseCode     whether an error response that does not require a credentials refresh is returned
     *                               instead of thrown
     * @param connectionValueMasker  the masker that hides the values of the connection in an error response
     * @return the Methanol interceptor
     */
    private Methanol.Interceptor getInterceptor(
        String componentName, int componentVersion, @Nullable String componentOperationName, int connectionVersion,
        AuthorizationType authorizationType, boolean credentialsBeRefreshed, boolean ignoreResponseCode,
        ConnectionValueMasker connectionValueMasker, Context context) {

        return new Methanol.Interceptor() {
            @Override
            public <T> HttpResponse<T> intercept(HttpRequest httpRequest, Chain<T> chain)
                throws IOException, InterruptedException {

                context.log(log -> log.trace("Intercepting request to analyze response"));

                HttpResponse<T> httpResponse = chain.forward(httpRequest);

                ConnectionDefinitionService connectionDefinitionService = getConnectionDefinitionService();

                OperationDefinitionService operationDefinitionService;
                if (componentOperationName == null) {
                    operationDefinitionService = connectionDefinitionService;
                } else {
                    operationDefinitionService = getOperationDefinitionService(context);
                }

                if ((httpResponse.statusCode() > 199) && (httpResponse.statusCode() < 400)) {
                    List<String> detectOn = connectionDefinitionService.getAuthorizationDetectOn(
                        componentName, connectionVersion, authorizationType);

                    if (credentialsBeRefreshed && !detectOn.isEmpty()) {
                        Object body = httpResponse.body();

                        if (body != null && RefreshCredentialsUtils.matches(body.toString(), detectOn)) {
                            HttpHeaders headers = httpResponse.headers();

                            throw connectionValueMasker.mask(
                                operationDefinitionService.executeProcessErrorResponse(
                                    componentName, componentVersion, connectionVersion, componentOperationName,
                                    httpResponse.statusCode(), body, headers.map()));
                        }
                    }

                    return httpResponse;
                }

                Object body = httpResponse.body();
                HttpHeaders headers = httpResponse.headers();

                ProviderException providerException = operationDefinitionService.executeProcessErrorResponse(
                    componentName, componentVersion, connectionVersion, componentOperationName,
                    httpResponse.statusCode(), body, headers.map());

                if (ignoreResponseCode &&
                    !requiresCredentialsRefresh(connectionDefinitionService, providerException)) {

                    return httpResponse;
                }

                throw connectionValueMasker.mask(providerException);
            }

            private boolean requiresCredentialsRefresh(
                ConnectionDefinitionService connectionDefinitionService, ProviderException providerException) {

                if (!credentialsBeRefreshed) {
                    return false;
                }

                List<Object> refreshOn = connectionDefinitionService.getAuthorizationRefreshOn(
                    componentName, connectionVersion, authorizationType);

                return RefreshCredentialsUtils.matches(refreshOn, providerException);
            }

            @Override
            public <T> CompletableFuture<HttpResponse<T>> interceptAsync(HttpRequest httpRequest, Chain<T> chain) {
                context.log(log -> log.trace("Intercepting ASYNC request to analyze response"));

                return chain.forwardAsync(httpRequest);
            }
        };
    }

    private BodyPublisher getJsonBodyPublisher(Body body) {
        return MoreBodyPublishers.ofMediaType(
            BodyPublishers.ofString(JsonUtils.write(body.getContent())), MediaType.APPLICATION_JSON);
    }

    private OperationDefinitionService getOperationDefinitionService(Context context) {
        if (context instanceof TriggerContext) {
            return applicationContext.getBean(TriggerDefinitionService.class);
        }

        if (context instanceof ClusterElementContext) {
            return applicationContext.getBean(ClusterElementDefinitionService.class);
        }

        return applicationContext.getBean(ActionDefinitionService.class);
    }

    private BodyPublisher getStringBodyPublisher(Body body) {
        Object content = body.getContent();

        return MoreBodyPublishers.ofMediaType(
            BodyPublishers.ofString(content.toString()), MediaType.parse(body.getMimeType()));
    }

    private BodyPublisher getXmlBodyPublisher(Body body) {
        return MoreBodyPublishers.ofMediaType(
            BodyPublishers.ofString(XmlUtils.write(body.getContent())), MediaType.APPLICATION_XML);
    }

    private boolean isEmpty(@Nullable Object object) {
        if (object == null) {
            return true;
        }

        if (object instanceof CharSequence) {
            return ((CharSequence) object).isEmpty();
        }

        return false;
    }

    private Object readResponseBody(
        HttpResponse<?> httpResponse, ResponseType responseType, Function<String, ?> responseBodyReader,
        Context context, ConnectionValueMasker connectionValueMasker) {

        String responseBody = String.valueOf(httpResponse.body());

        try {
            return responseBodyReader.apply(responseBody);
        } catch (RuntimeException exception) {
            HttpHeaders httpHeaders = httpResponse.headers();

            Optional<String> contentTypeOptional = httpHeaders.firstValue("content-type");

            String contentType = contentTypeOptional.orElse(null);
            int statusCode = httpResponse.statusCode();

            if ((statusCode < 200) || (statusCode > 299)) {
                context.log(log -> log.warn(
                    "Response body of status %d with content type %s can not be read as %s, returning it as text"
                        .formatted(statusCode, contentType, responseType.getType()),
                    exception));

                return responseBody;
            }

            throw new IllegalStateException(
                ("Response body of %s (status %d, content type %s) can not be read as %s, set the response " +
                    "format to Text to get the raw body. The body starts with: %s").formatted(
                        connectionValueMasker.mask(getResponseLocation(httpResponse)), statusCode, contentType,
                        responseType.getType(),
                        StringUtils.abbreviate(
                            StringUtils.normalizeSpace(
                                connectionValueMasker.mask(
                                    connectionValueMasker.cut(responseBody, MAX_LOGGED_BODY_LENGTH))),
                            200)),
                exception);
        }
    }

    private static String getResponseLocation(HttpResponse<?> httpResponse) {
        URI uri = httpResponse.uri();

        if (uri == null) {
            return "the request";
        }

        return uri.getScheme() + "://" + uri.getAuthority() + StringUtils.defaultString(uri.getPath());
    }

    private Object readBinaryResponseBody(
        Configuration configuration, HttpHeaders httpHeaders, InputStream httpResponseBody, int statusCode,
        Context context) {

        try (InputStream inputStream = httpResponseBody) {
            if (!configuration.isIgnoreResponseCode() && (statusCode < 200 || statusCode > 299)) {
                return new String(inputStream.readNBytes(MAX_ERROR_BODY_LENGTH), StandardCharsets.UTF_8);
            }

            IntConsumer progressListener = configuration.getProgressListener();
            long contentLength = httpHeaders.firstValueAsLong("content-length")
                .orElse(0);

            if (progressListener == null || contentLength <= 0) {
                return storeBinaryResponseBody(configuration, httpHeaders.map(), inputStream, context);
            }

            return storeBinaryResponseBody(
                configuration, httpHeaders.map(),
                new ProgressInputStream(inputStream, contentLength, progressListener), context);
        } catch (IOException ioException) {
            throw new UncheckedIOException("Unable to read the response body", ioException);
        }
    }

    private InetSocketAddress toProxyAddress(String proxy) {
        Matcher matcher = PROXY_PATTERN.matcher(proxy.strip());

        if (!matcher.matches()) {
            throw new UrlValidationException("The proxy must have the form host:port");
        }

        String host = matcher.group("host");
        int port = Integer.parseInt(matcher.group("port"));

        if (port > MAX_PORT) {
            throw new UrlValidationException("The proxy port must not be greater than " + MAX_PORT);
        }

        try {
            UrlValidatorUtils.validateHost(host, allowedPrivateHosts);
        } catch (UrlValidationException urlValidationException) {
            throw new UrlValidationException(
                "The proxy is refused: " + urlValidationException.getMessage(), urlValidationException);
        }

        return new InetSocketAddress(host, port);
    }

    private FileEntry storeBinaryResponseBody(
        Configuration configuration, Map<String, List<String>> headers, InputStream httpResponseBody,
        Context context) {

        String filename = configuration.getFilename();

        if (filename == null || filename.isEmpty()) {
            filename = getFilenameFromContentDisposition(headers);
        }

        if (filename == null || filename.isEmpty()) {
            if (headers.containsKey("content-type")) {
                List<String> values = headers.get("content-type");

                filename = "file." + MimeTypeUtils.getDefaultExt(values.getFirst());
            } else {
                filename = "file.txt";
            }
        }

        Long maxResponseBytes = configuration.getMaxResponseBytes();

        if (maxResponseBytes == null) {
            return new FileEntryImpl(tempFileStorage.storeFileContent(filename, httpResponseBody));
        }

        MaxResponseBytesInputStream maxResponseBytesInputStream = new MaxResponseBytesInputStream(
            httpResponseBody, maxResponseBytes);

        com.bytechef.file.storage.domain.FileEntry storedFileEntry = tempFileStorage.storeFileContent(
            filename, maxResponseBytesInputStream);

        if (!maxResponseBytesInputStream.isExceeded()) {
            return new FileEntryImpl(storedFileEntry);
        }

        HttpResponseTooLargeException httpResponseTooLargeException = new HttpResponseTooLargeException(
            maxResponseBytes);

        IOException closeException = maxResponseBytesInputStream.getCloseException();

        if (closeException != null) {
            httpResponseTooLargeException.addSuppressed(closeException);
        }

        try {
            tempFileStorage.deleteFile(storedFileEntry);
        } catch (RuntimeException deleteException) {
            httpResponseTooLargeException.addSuppressed(deleteException);

            context.log(log -> log.warn("Unable to delete the spool of an oversized HTTP response", deleteException));
        }

        throw httpResponseTooLargeException;
    }

    @Nullable
    private String getFilenameFromContentDisposition(Map<String, List<String>> headers) {
        List<String> dispositionValues = headers.get("content-disposition");

        if (dispositionValues == null || dispositionValues.isEmpty()) {
            return null;
        }

        String disposition = dispositionValues.getFirst();
        int filenameIndex = disposition.indexOf("filename=");

        if (filenameIndex < 0) {
            return null;
        }

        String filename = StringUtils.trim(disposition.substring(filenameIndex + "filename=".length()));

        if (filename.startsWith("\"") && filename.endsWith("\"")) {
            filename = filename.substring(1, filename.length() - 1);
        }

        int semicolonIndex = filename.indexOf(';');

        if (semicolonIndex > 0) {
            filename = StringUtils.trim(filename.substring(0, semicolonIndex));
        }

        return filename.isEmpty() ? null : filename;
    }

    private static final class ProgressInputStream extends FilterInputStream {

        private static final long REPORT_INTERVAL_NANOS = Duration.ofMillis(500)
            .toNanos();

        private final long contentLength;
        private long lastReportNanos;
        private int lastProgress = -1;
        private final IntConsumer progressListener;
        private long readLength;

        private ProgressInputStream(InputStream inputStream, long contentLength, IntConsumer progressListener) {
            super(inputStream);

            this.contentLength = contentLength;
            this.progressListener = progressListener;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();

            if (value != -1) {
                report(1);
            }

            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int count = super.read(buffer, offset, length);

            if (count > 0) {
                report(count);
            }

            return count;
        }

        private void report(int count) {
            readLength += count;

            int progress = (int) Math.min(100, readLength * 100 / contentLength);
            long nanos = System.nanoTime();

            boolean due = lastProgress == -1 || progress == 100 || nanos - lastReportNanos >= REPORT_INTERVAL_NANOS;

            if (due && progress != lastProgress) {
                lastProgress = progress;
                lastReportNanos = nanos;

                progressListener.accept(progress);
            }
        }
    }

    private static class ResponseImpl implements Response {

        private final Map<String, List<String>> headers;
        @Nullable
        private final Object body;
        private final int statusCode;

        private ResponseImpl(Map<String, List<String>> headers, @Nullable Object body, int statusCode) {
            this.headers = headers;
            this.body = body;
            this.statusCode = statusCode;
        }

        @Override
        @SuppressFBWarnings("EI_EXPOSE_REP")
        public Map<String, List<String>> getHeaders() {
            return headers;
        }

        @Override
        public Object getBody() {
            return ConvertUtils.convertValue(body, new TypeReference<>() {});
        }

        @Override
        public <T> T getBody(Class<T> valueType) {
            return ConvertUtils.convertValue(body, valueType);
        }

        @Override
        public <T> T getBody(com.bytechef.component.definition.TypeReference<T> valueTypeRef) {
            return ConvertUtils.convertValue(body, new TypeReference<>() {

                @Override
                public Type getType() {
                    return valueTypeRef.getType();
                }
            });
        }

        @Override
        public String getFirstHeader(String name) {
            List<String> values = headers.get(name);

            return values.getFirst();
        }

        @Override
        public List<String> getHeader(String name) {
            return headers.get(name);
        }

        @Override
        public int getStatusCode() {
            return statusCode;
        }
    }

    /**
     * Trust manager that accepts all certificates without validation.
     *
     * <p>
     * <b>Security Note:</b> This weak trust manager is an intentional opt-in feature for development and testing
     * environments where self-signed or invalid certificates are used. It is only activated when the
     * {@code allowUnauthorizedCerts} configuration option is explicitly set to {@code true} by the workflow creator.
     *
     * <p>
     * This feature exists because:
     * <ul>
     * <li>Development and testing environments often use self-signed certificates</li>
     * <li>Internal services may not have properly configured SSL/TLS certificates</li>
     * <li>Workflow creators need flexibility to integrate with various systems during development</li>
     * </ul>
     *
     * <p>
     * <b>Warning:</b> This should never be enabled in production environments as it disables certificate validation,
     * making the connection vulnerable to man-in-the-middle attacks.
     */
    @SuppressFBWarnings("WEAK_TRUST_MANAGER")
    private static class UnauthorizedCertsX509ExtendedTrustManager extends X509ExtendedTrustManager {

        @Nullable
        public X509Certificate[] getAcceptedIssuers() {
            return null;
        }

        public void checkClientTrusted(final X509Certificate[] x509Certificates, final String authType) {
        }

        public void checkServerTrusted(final X509Certificate[] x509Certificates, final String authType) {
        }

        public void checkClientTrusted(
            final X509Certificate[] x509Certificates, final String certificates, final Socket socket) {
        }

        public void checkServerTrusted(
            final X509Certificate[] x509Certificates, final String authType, final Socket socket) {
        }

        public void checkClientTrusted(
            final X509Certificate[] x509Certificates, final String authType, final SSLEngine engine) {
        }

        public void checkServerTrusted(
            final X509Certificate[] x509Certificates, final String authType, final SSLEngine engine) {
        }
    }
}
