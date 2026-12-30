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

import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MimeTypeUtils;
import com.bytechef.commons.util.UrlValidationException;
import com.bytechef.commons.util.XmlUtils;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Property.ValueProperty;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.definition.BaseProperty;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.LogEntryBufferAware;
import com.bytechef.platform.component.definition.PropertyFactory;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallScope;
import com.bytechef.platform.component.exception.ComponentErrorType;
import com.bytechef.platform.component.log.LogFileStorageWriter;
import com.bytechef.platform.component.log.domain.LogEntry;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.util.SchemaUtils;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.apache.commons.lang3.Validate;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.helpers.FormattingTuple;
import org.slf4j.helpers.MessageFormatter;

/**
 * @author Ivica Cardic
 */
class ContextImpl implements Context, LogEntryBufferAware {

    private final ConnectionValueMasker connectionValueMasker;
    private final Converter converter;
    private final Encoder encoder;
    private final Escaper escaper;
    private final File file;
    private final Http http;
    private final Json json;
    private final LogImpl log;
    private final MimeType mimeType;
    private final OutputSchema outputSchema;
    private final boolean editorEnvironment;
    private final Xml xml;

    @SuppressFBWarnings("EI")
    ContextImpl(
        String componentName, int componentVersion, @Nullable String componentOperationName,
        @Nullable ComponentConnection componentConnection, boolean editorEnvironment,
        HttpClientExecutor httpClientExecutor, TempFileStorage tempFileStorage) {

        this(
            componentName, componentVersion, componentOperationName, componentConnection, null, 0, editorEnvironment,
            httpClientExecutor, tempFileStorage, null, false, null);
    }

    @SuppressFBWarnings("EI")
    ContextImpl(
        String componentName, int componentVersion, @Nullable String componentOperationName,
        @Nullable ComponentConnection componentConnection, @Nullable Long jobId, long taskExecutionId,
        boolean editorEnvironment, HttpClientExecutor httpClientExecutor, TempFileStorage tempFileStorage,
        @Nullable LogFileStorageWriter logFileStorageWriter, boolean bufferLogEntries,
        @Nullable Long triggerExecutionId) {

        this.connectionValueMasker = new ConnectionValueMasker(componentConnection);
        this.converter = new ConverterImpl();
        this.editorEnvironment = editorEnvironment;
        this.encoder = new EncoderImpl();
        this.escaper = new EscaperImpl();
        this.file = new FileImpl(tempFileStorage);
        this.http = new HttpImpl(
            componentName, componentVersion, componentOperationName, componentConnection, this, connectionValueMasker,
            httpClientExecutor);
        this.json = new JsonImpl();
        this.log = new LogImpl(
            componentName, componentOperationName, connectionValueMasker, logFileStorageWriter, jobId, taskExecutionId,
            bufferLogEntries, triggerExecutionId);
        this.mimeType = new MimeTypeImpl();
        this.outputSchema = new OutputSchemaImpl();
        this.xml = new XmlImpl();
    }

    @Override
    public <R> R converter(ContextFunction<Converter, R> converterFunction) {
        try {
            return converterFunction.apply(converter);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public <R> R encoder(ContextFunction<Encoder, R> encoderFunction) {
        try {
            return encoderFunction.apply(encoder);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public <R> R escaper(ContextFunction<Escaper, R> escaperFunction) {
        try {
            return escaperFunction.apply(escaper);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public <R> R file(ContextFunction<File, R> fileFunction) {
        try {
            return fileFunction.apply(file);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public <R> R http(ContextFunction<Http, R> httpFunction) {
        try {
            return httpFunction.apply(http);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public boolean isEditorEnvironment() {
        return editorEnvironment;
    }

    @Override
    public <R> R json(ContextFunction<Json, R> jsonFunction) {
        try {
            return jsonFunction.apply(json);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public void log(ContextConsumer<Log> logConsumer) {
        try {
            logConsumer.accept(log);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public void flushLogEntries() {
        log.flushLogEntries();
    }

    @Override
    public <R> R mimeType(ContextFunction<MimeType, R> mimeTypeFunction) {
        try {
            return mimeTypeFunction.apply(mimeType);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public <R> R outputSchema(ContextFunction<OutputSchema, R> outputSchemaFunction) {
        try {
            return outputSchemaFunction.apply(outputSchema);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public <R> R xml(ContextFunction<Xml, R> xmlFunction) {
        try {
            return xmlFunction.apply(xml);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    private record HttpImpl(
        String componentName, int componentVersion, @Nullable String componentOperationName,
        @Nullable ComponentConnection componentConnection, Context context,
        ConnectionValueMasker connectionValueMasker, HttpClientExecutor httpClientExecutor)

        implements Http {

        @Override
        public Executor delete(String url) {
            return new ExecutorImpl(
                url, RequestMethod.DELETE, componentName, componentVersion, componentOperationName, componentConnection,
                httpClientExecutor, context, connectionValueMasker);
        }

        @Override
        public Executor exchange(String url, RequestMethod requestMethod) {
            return new ExecutorImpl(url, requestMethod, componentName, componentVersion, componentOperationName,
                componentConnection, httpClientExecutor, context, connectionValueMasker);
        }

        @Override
        public Executor head(String url) {
            return new ExecutorImpl(
                url, RequestMethod.HEAD, componentName, componentVersion, componentOperationName, componentConnection,
                httpClientExecutor, context, connectionValueMasker);
        }

        @Override
        public Executor get(String url) {
            return new ExecutorImpl(url, RequestMethod.GET, componentName, componentVersion, componentOperationName,
                componentConnection, httpClientExecutor, context, connectionValueMasker);
        }

        @Override
        public Executor patch(String url) {
            return new ExecutorImpl(
                url, RequestMethod.PATCH, componentName, componentVersion, componentOperationName, componentConnection,
                httpClientExecutor, context, connectionValueMasker);
        }

        @Override
        public Executor post(String url) {
            return new ExecutorImpl(
                url, RequestMethod.POST, componentName, componentVersion, componentOperationName, componentConnection,
                httpClientExecutor, context, connectionValueMasker);
        }

        @Override
        public Executor put(String url) {
            return new ExecutorImpl(
                url, RequestMethod.PUT, componentName, componentVersion, componentOperationName, componentConnection,
                httpClientExecutor, context, connectionValueMasker);
        }

        private static class ExecutorImpl implements Executor {

            private @Nullable Body body;
            private final String componentName;
            private final int componentVersion;
            private final @Nullable String componentOperationName;
            private Configuration configuration = new Configuration();
            private final @Nullable ComponentConnection componentConnection;
            private final ConnectionValueMasker connectionValueMasker;
            private final Context context;
            private final HttpClientExecutor httpClientExecutor;
            private Map<String, List<String>> headers = new HashMap<>();
            private Map<String, List<String>> queryParameters = new HashMap<>();
            private final RequestMethod requestMethod;
            private final String url;

            private ExecutorImpl(
                String url, RequestMethod requestMethod, String componentName, int componentVersion,
                @Nullable String componentOperationName, @Nullable ComponentConnection componentConnection,
                HttpClientExecutor httpClientExecutor, Context context,
                ConnectionValueMasker connectionValueMasker) {

                this.componentName = componentName;
                this.componentVersion = componentVersion;
                this.componentOperationName = componentOperationName;
                this.componentConnection = componentConnection;
                this.connectionValueMasker = connectionValueMasker;
                this.context = context;
                this.httpClientExecutor = httpClientExecutor;
                this.url = url;
                this.requestMethod = requestMethod;
            }

            @Override
            public Executor configuration(Configuration.ConfigurationBuilder configurationBuilder) {
                this.configuration = configurationBuilder.build();

                return this;
            }

            @Override
            public Executor header(String name, String value) {
                headers.put(Validate.notNull(name, "name"), List.of(Validate.notNull(value, "value")));

                return this;
            }

            @Override
            public Executor headers(Map<String, List<String>> headers) {
                this.headers = new HashMap<>(Validate.notNull(headers, "headers"));

                return this;
            }

            @Override
            public Executor queryParameter(String name, String value) {
                queryParameters.put(Validate.notNull(name, "name"), List.of(Validate.notNull(value, "value")));

                return this;
            }

            @Override
            public Executor queryParameters(Map<String, List<String>> queryParameters) {
                this.queryParameters = new HashMap<>(Validate.notNull(queryParameters, "queryParameters"));

                return this;
            }

            @Override
            public Executor queryParameters(Object... keyValueArray) {
                Objects.requireNonNull(keyValueArray);

                if (keyValueArray.length % 2 != 0) {
                    throw new ConfigurationException(
                        "Query parameters key-value array must have an even number of elements",
                        ComponentErrorType.INVALID_CONTEXT_ARGUMENT);
                }

                this.queryParameters = IntStream
                    .range(0, keyValueArray.length / 2)
                    .filter(i -> keyValueArray[i * 2] != null && keyValueArray[i * 2 + 1] != null)
                    .collect(
                        HashMap::new,
                        (map, i) -> map.put(String.valueOf(keyValueArray[i * 2]),
                            List.of(keyValueArray[i * 2 + 1].toString())),
                        HashMap::putAll);

                return this;
            }

            @Override
            public Executor body(Body body) {
                this.body = body;

                return this;
            }

            @Override
            public Response execute() {
                try {
                    return httpClientExecutor.execute(
                        url, headers, queryParameters, body, configuration, requestMethod, componentName,
                        componentVersion, componentOperationName, componentConnection, context,
                        connectionValueMasker);
                } catch (Exception e) {
                    if (e instanceof ProviderException pe) {
                        throw pe;
                    }

                    UrlValidationException urlValidationException = ExceptionUtils.throwableOfType(
                        e, UrlValidationException.class);

                    if (urlValidationException != null) {
                        throw new RuntimeException(
                            ("Unable to execute HTTP request: %s. If this is an internal host, an administrator can " +
                                "add it to bytechef.component.http.allowed-private-hosts").formatted(
                                    connectionValueMasker.mask(urlValidationException.getMessage())),
                            e);
                    }

                    throw new RuntimeException("Unable to execute HTTP request", e);
                }
            }
        }
    }

    private record ConverterImpl() implements Converter {

        @Override
        public boolean canConvert(Object fromValue, Class<?> toValueType) {
            return ConvertUtils.canConvert(fromValue, toValueType);
        }

        @Override
        public <T> T value(Object fromValue, Class<T> toValueType) {
            return ConvertUtils.convertValue(fromValue, toValueType);
        }

        @Override
        public <T> T value(Object fromValue, TypeReference<T> toValueTypeRef) {
            return ConvertUtils.convertValue(fromValue, toValueTypeRef.getType());
        }

        @Override
        public Object string(String str) {
            return ConvertUtils.convertString(str);
        }
    }

    private record EncoderImpl() implements Encoder {

        @Override
        public byte[] base64Decode(String string) {
            return EncodingUtils.base64Decode(string);
        }

        @Override
        public String base64Encode(byte[] bytes) {
            return EncodingUtils.base64EncodeToString(bytes);
        }

        @Override
        public String base64Encode(String... values) {
            return EncodingUtils.base64EncodeToString(values);
        }

        @Override
        public byte[] base64UrlDecode(String value) {
            return EncodingUtils.urlDecodeBase64FromString(value);
        }

        @Override
        public String base64UrlEncode(String value) {
            return EncodingUtils.urlEncode(value);
        }

        @Override
        public String base64UrlEncode(byte[] bytes) {
            return EncodingUtils.urlEncodeBase64ToString(bytes);
        }
    }

    private record EscaperImpl() implements Escaper {

        @Override
        public String escapeHtml(String html) {
            return StringEscapeUtils.escapeHtml4(html);
        }
    }

    /**
     * File implementation for workflow context operations. Manages temporary files and file storage.
     *
     * <p>
     * <b>Security Note:</b> Path traversal is intentional for this component. This class handles file operations for
     * workflow execution contexts, including creating temporary files and accessing stored file content. File paths are
     * derived from internal storage and controlled by the platform, not from untrusted user input.
     */
    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private record FileImpl(TempFileStorage tempFileStorage) implements File {

        @Override
        public long getContentLength(FileEntry fileEntry) {
            return tempFileStorage.getContentLength(((FileEntryImpl) fileEntry).getFileEntry());
        }

        @Override
        public InputStream getInputStream(FileEntry fileEntry) {
            return tempFileStorage.getInputStream(((FileEntryImpl) fileEntry).getFileEntry());
        }

        @Override
        public OutputStream getOutputStream(FileEntry fileEntry) {
            return tempFileStorage.getOutputStream(((FileEntryImpl) fileEntry).getFileEntry());
        }

        @Override
        public OutputStream getOutputStream(FileEntry fileEntry, boolean append) {
            return tempFileStorage.getOutputStream(((FileEntryImpl) fileEntry).getFileEntry(), append);
        }

        @Override
        public String readToString(FileEntry fileEntry) {
            return tempFileStorage.readFileToString(((FileEntryImpl) fileEntry).getFileEntry());
        }

        @Override
        public FileEntry storeContent(String fileName, String data) {
            return new FileEntryImpl(tempFileStorage.storeFileContent(fileName, data));
        }

        @Override
        public java.io.File toTempFile(FileEntry fileEntry) {
            Path path = toTempFilePath(fileEntry);

            return path.toFile();
        }

        @Override
        public Path toTempFilePath(FileEntry fileEntry) {
            Path tempFilePath;

            try {
                tempFilePath = Files.createTempFile("context_", fileEntry.getName());

                Files.copy(
                    tempFileStorage.getInputStream(toFileEntry(fileEntry)), tempFilePath,
                    StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }

            return tempFilePath;
        }

        @Override
        public byte[] readAllBytes(FileEntry fileEntry) throws IOException {
            InputStream inputStream = getInputStream(fileEntry);

            return inputStream.readAllBytes();
        }

        @Override
        public FileEntry storeContent(String fileName, InputStream inputStream) {
            try {
                return new FileEntryImpl(tempFileStorage.storeFileContent(fileName, inputStream));
            } catch (Exception exception) {
                throw new RuntimeException("Unable to store file " + fileName, exception);
            }
        }

        private static com.bytechef.file.storage.domain.FileEntry toFileEntry(FileEntry fileEntry) {
            return new com.bytechef.file.storage.domain.FileEntry(
                fileEntry.getName(), fileEntry.getExtension(), fileEntry.getMimeType(), fileEntry.getUrl());
        }
    }

    private record JsonImpl() implements Json {

        @Override
        public Object read(InputStream inputStream) {
            return JsonUtils.read(inputStream);
        }

        @Override
        public <T> T read(InputStream inputStream, Class<T> valueType) {
            return JsonUtils.read(inputStream, valueType);
        }

        @Override
        public <T> T read(InputStream inputStream, TypeReference<T> typeReference) {
            return JsonUtils.read(inputStream, typeReference.getType());
        }

        @Override
        public Object read(InputStream inputStream, String path) {
            return JsonUtils.read(inputStream, path);
        }

        @Override
        public <T> T read(InputStream inputStream, String path, Class<T> valueType) {
            return JsonUtils.read(inputStream, path, valueType);
        }

        @Override
        public <T> T read(InputStream inputStream, String path, TypeReference<T> typeReference) {
            return JsonUtils.read(inputStream, path, typeReference.getType());
        }

        @Override
        public Object read(String json) {
            return JsonUtils.read(json);
        }

        @Override
        public <T> T read(String json, Class<T> valueType) {
            return JsonUtils.read(json, valueType);
        }

        @Override
        public <T> T read(String json, TypeReference<T> typeReference) {
            return JsonUtils.read(json, typeReference.getType());
        }

        @Override
        public Object read(String json, String path) {
            return JsonUtils.read(json, path);
        }

        @Override
        public <T> T read(String json, String path, Class<T> valueType) {
            return JsonUtils.read(json, path, valueType);
        }

        @Override
        public <T> T read(String json, String path, TypeReference<T> typeReference) {
            return JsonUtils.read(json, path, typeReference.getType());
        }

        @Override
        public List<?> readList(InputStream inputStream) {
            return JsonUtils.readList(inputStream);
        }

        @Override
        public <T> List<T> readList(InputStream inputStream, Class<T> elementType) {
            return JsonUtils.readList(inputStream, elementType);
        }

        @Override
        public List<?> readList(InputStream inputStream, String path) {
            return JsonUtils.readList(inputStream, path);
        }

        @Override
        public <T> List<T> readList(InputStream inputStream, String path, Class<T> elementType) {
            return JsonUtils.readList(inputStream, path, elementType);
        }

        @Override
        public List<?> readList(String json) {
            return JsonUtils.readList(json);
        }

        @Override
        public <T> List<T> readList(String json, Class<T> elementType) {
            return JsonUtils.readList(json, elementType);
        }

        @Override
        public List<?> readList(String json, String path) {
            return JsonUtils.readList(json, path);
        }

        @Override
        public <T> List<T> readList(String json, String path, Class<T> elementType) {
            return JsonUtils.readList(json, path, elementType);
        }

        @Override
        public <V> Map<String, V> readMap(InputStream inputStream, Class<V> valueType) {
            return JsonUtils.readMap(inputStream, valueType);
        }

        @Override
        public Map<String, ?> readMap(InputStream inputStream, String path) {
            return JsonUtils.readMap(inputStream, path);
        }

        @Override
        public <V> Map<String, V> readMap(InputStream inputStream, String path, Class<V> valueType) {
            return JsonUtils.readMap(inputStream, path, valueType);
        }

        @Override
        public Map<String, ?> readMap(String json) {
            return JsonUtils.readMap(json);
        }

        @Override
        public <V> Map<String, V> readMap(String json, Class<V> valueType) {
            return JsonUtils.readMap(json, valueType);
        }

        @Override
        public Map<String, ?> readMap(String json, String path) {
            return JsonUtils.readMap(json, path);
        }

        @Override
        public <V> Map<String, V> readMap(String json, String path, Class<V> valueType) {
            return JsonUtils.readMap(json, path, valueType);
        }

        @Override
        public Stream<Map<String, ?>> stream(InputStream inputStream) {
            return JsonUtils.stream(inputStream);
        }

        @Override
        public String write(Object object) {
            return JsonUtils.write(object);
        }
    }

    private static class LogImpl implements Log {

        private static final int MAX_BUFFERED_LOG_ENTRIES = 100;

        private final List<LogEntry> bufferedLogEntries = new ArrayList<>();
        private boolean buffering;
        private final String componentName;
        private final @Nullable String componentOperationName;
        private final ConnectionValueMasker connectionValueMasker;
        private final @Nullable Long jobId;
        private final @Nullable LogFileStorageWriter logFileStorageWriter;
        private final long taskExecutionId;
        private final String tenantId;
        private final @Nullable Long triggerExecutionId;

        public LogImpl(
            String componentName, @Nullable String componentOperationName,
            ConnectionValueMasker connectionValueMasker, @Nullable LogFileStorageWriter logFileStorageWriter,
            @Nullable Long jobId, long taskExecutionId, boolean buffering, @Nullable Long triggerExecutionId) {

            this.buffering = buffering;
            this.componentName = componentName;
            this.componentOperationName = componentOperationName;
            this.connectionValueMasker = connectionValueMasker;
            this.jobId = jobId;
            this.logFileStorageWriter = logFileStorageWriter;
            this.taskExecutionId = taskExecutionId;
            this.tenantId = TenantContext.getCurrentTenantId();
            this.triggerExecutionId = triggerExecutionId;
        }

        @Override
        public void debug(String message) {
            storeLogEntry(LogEntry.Level.DEBUG, message, null);
        }

        @Override
        public void debug(String format, Object... args) {
            storeLogEntry(LogEntry.Level.DEBUG, formatMessage(format, args), null);
        }

        @Override
        public void debug(String message, Exception exception) {
            storeLogEntry(LogEntry.Level.DEBUG, message, exception);
        }

        @Override
        public void error(String message) {
            storeLogEntry(LogEntry.Level.ERROR, message, null);
        }

        @Override
        public void error(String format, Object... args) {
            storeLogEntry(LogEntry.Level.ERROR, formatMessage(format, args), null);
        }

        @Override
        public void error(String message, Exception exception) {
            storeLogEntry(LogEntry.Level.ERROR, message, exception);
        }

        @Override
        public void info(String message) {
            storeLogEntry(LogEntry.Level.INFO, message, null);
        }

        @Override
        public void info(String format, Object... args) {
            storeLogEntry(LogEntry.Level.INFO, formatMessage(format, args), null);
        }

        @Override
        public void info(String message, Exception exception) {
            storeLogEntry(LogEntry.Level.INFO, message, exception);
        }

        @Override
        public void warn(String message) {
            storeLogEntry(LogEntry.Level.WARN, message, null);
        }

        @Override
        public void warn(String format, Object... args) {
            storeLogEntry(LogEntry.Level.WARN, formatMessage(format, args), null);
        }

        @Override
        public void warn(String message, Exception exception) {
            storeLogEntry(LogEntry.Level.WARN, message, exception);
        }

        @Override
        public void trace(String message) {
            storeLogEntry(LogEntry.Level.TRACE, message, null);
        }

        @Override
        public void trace(String format, Object... args) {
            storeLogEntry(LogEntry.Level.TRACE, formatMessage(format, args), null);
        }

        @Override
        public void trace(String message, Exception exception) {
            storeLogEntry(LogEntry.Level.TRACE, message, exception);
        }

        private String formatMessage(String format, Object... args) {
            FormattingTuple formattingTuple = MessageFormatter.arrayFormat(format, args);

            return formattingTuple.getMessage();
        }

        private void flushLogEntries() {
            if (logFileStorageWriter == null || !hasStorageKey()) {
                return;
            }

            List<LogEntry> logEntriesToStore;

            synchronized (bufferedLogEntries) {
                buffering = false;

                logEntriesToStore = List.copyOf(bufferedLogEntries);

                bufferedLogEntries.clear();
            }

            if (!logEntriesToStore.isEmpty()) {
                storeLogEntries(logFileStorageWriter, logEntriesToStore);
            }

            logFileStorageWriter.awaitPendingWrites(getStorageJobId(), getStorageTaskExecutionId());
        }

        private boolean hasStorageKey() {
            return jobId != null || triggerExecutionId != null;
        }

        private long getStorageJobId() {
            return jobId != null ? jobId : Objects.requireNonNull(triggerExecutionId);
        }

        private long getStorageTaskExecutionId() {
            return jobId != null ? taskExecutionId : Objects.requireNonNull(triggerExecutionId);
        }

        private void storeLogEntry(LogEntry.Level level, String message, @Nullable Exception exception) {
            if (logFileStorageWriter == null || !hasStorageKey()) {
                return;
            }

            LogEntry.Builder builder = LogEntry.builder()
                .timestamp(Instant.now())
                .level(level)
                .componentName(componentName)
                .componentOperationName(componentOperationName)
                .taskExecutionId(getStorageTaskExecutionId())
                .triggerExecutionId(triggerExecutionId)
                .message(message);

            ClusterElementCallRef clusterElementCallRef = ClusterElementCallScope.current();

            if (clusterElementCallRef != null) {
                builder.clusterElementCallId(clusterElementCallRef.id())
                    .clusterElementWorkflowNodeName(clusterElementCallRef.workflowNodeName());
            }

            if (exception != null) {
                builder.exception(exception);
            }

            LogEntry logEntry = maskConnectionValues(builder.build());

            List<LogEntry> logEntriesToStore = null;

            synchronized (bufferedLogEntries) {
                if (buffering) {
                    bufferedLogEntries.add(logEntry);

                    if (bufferedLogEntries.size() >= MAX_BUFFERED_LOG_ENTRIES || level.isAtLeast(LogEntry.Level.WARN)) {
                        logEntriesToStore = List.copyOf(bufferedLogEntries);

                        bufferedLogEntries.clear();
                    }
                } else {
                    logEntriesToStore = List.of(logEntry);
                }
            }

            if (logEntriesToStore != null) {
                storeLogEntries(logFileStorageWriter, logEntriesToStore);
            }
        }

        private LogEntry maskConnectionValues(LogEntry logEntry) {
            return new LogEntry(
                logEntry.timestamp(), logEntry.level(), logEntry.componentName(), logEntry.componentOperationName(),
                logEntry.taskExecutionId(), logEntry.triggerExecutionId(), maskText(logEntry.message()),
                logEntry.exceptionType(), maskText(logEntry.exceptionMessage()), maskText(logEntry.stackTrace()),
                logEntry.clusterElementCallId(), logEntry.clusterElementWorkflowNodeName());
        }

        private @Nullable String maskText(@Nullable String text) {
            return text == null ? null : connectionValueMasker.mask(text);
        }

        private void storeLogEntries(LogFileStorageWriter logFileStorageWriter, List<LogEntry> logEntriesToStore) {
            TenantContext.runWithTenantId(
                tenantId,
                () -> logFileStorageWriter.storeLogEntries(
                    getStorageJobId(), getStorageTaskExecutionId(), logEntriesToStore));
        }
    }

    private record OutputSchemaImpl() implements OutputSchema {

        @Override
        public @Nullable ValueProperty<?> getOutputSchema(String jsonSchema) {
            return (ValueProperty<?>) SchemaUtils.getJsonSchemaProperty(
                jsonSchema, PropertyFactory.JSON_SCHEMA_PROPERTY_FACTORY);
        }

        @Override
        public @Nullable ValueProperty<?> getOutputSchema(String propertyName, String jsonSchema) {
            return (ValueProperty<?>) SchemaUtils.getJsonSchemaProperty(
                propertyName, jsonSchema, PropertyFactory.JSON_SCHEMA_PROPERTY_FACTORY);
        }

        @Override
        public ValueProperty<?> getOutputSchema(Object value) {
            return (ValueProperty<?>) SchemaUtils.getOutputSchema(value, PropertyFactory.PROPERTY_FACTORY);
        }

        @Override
        public @Nullable Object getSampleOutput(BaseProperty definitionProperty) {
            return SchemaUtils.getSampleOutput(definitionProperty);
        }
    }

    private record MimeTypeImpl() implements MimeType {
        @Override
        public String lookupMimeType(String ext) {
            return MimeTypeUtils.lookupMimeType(ext);
        }

        @Override
        public String lookupExt(String mimeType) {
            return MimeTypeUtils.lookupExt(mimeType);
        }
    }

    private record XmlImpl() implements Xml {

        @Override
        public Map<String, ?> read(InputStream inputStream) {
            return XmlUtils.read(inputStream);
        }

        @Override
        public <T> Map<String, T> read(InputStream inputStream, Class<T> valueType) {
            return XmlUtils.read(inputStream, valueType);
        }

        @Override
        public <T> Map<String, T> read(InputStream inputStream, TypeReference<T> valueTypeReference) {
            return XmlUtils.read(inputStream, valueTypeReference.getType());
        }

        @Override
        public Map<String, ?> read(String xml) {
            return XmlUtils.read(xml);
        }

        @Override
        public <T> Map<String, T> read(String xml, Class<T> valueType) {
            return XmlUtils.read(xml, valueType);
        }

        @Override
        public <T> Map<String, T> read(String xml, TypeReference<T> valueTypeReference) {
            return XmlUtils.read(xml, valueTypeReference.getType());
        }

        @Override
        public List<?> readList(InputStream inputStream, String path) {
            return XmlUtils.readList(inputStream, path);
        }

        @Override
        public <T> List<T> readList(InputStream inputStream, String path, Class<T> elementType) {
            return XmlUtils.readList(inputStream, path, elementType);
        }

        @Override
        public <T> List<T> readList(InputStream inputStream, String path, TypeReference<T> elementTypeReference) {
            return XmlUtils.readList(inputStream, path, elementTypeReference.getType());
        }

        @Override
        public Stream<Map<String, ?>> stream(InputStream inputStream) {
            return XmlUtils.stream(inputStream);
        }

        @Override
        public String write(Object object) {
            return XmlUtils.write(object);
        }

        @Override
        public String write(Object object, String rootName) {
            return XmlUtils.write(object, rootName);
        }
    }
}
