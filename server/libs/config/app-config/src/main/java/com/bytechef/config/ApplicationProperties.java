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

package com.bytechef.config;

import static com.bytechef.platform.ai.llm.Provider.ANTHROPIC;
import static com.bytechef.platform.ai.llm.Provider.AZURE_OPEN_AI;
import static com.bytechef.platform.ai.llm.Provider.DEEPSEEK;
import static com.bytechef.platform.ai.llm.Provider.GROK;
import static com.bytechef.platform.ai.llm.Provider.GROQ;
import static com.bytechef.platform.ai.llm.Provider.MISTRAL;
import static com.bytechef.platform.ai.llm.Provider.NVIDIA;
import static com.bytechef.platform.ai.llm.Provider.OLLAMA;
import static com.bytechef.platform.ai.llm.Provider.OPEN_AI;
import static com.bytechef.platform.ai.llm.Provider.PERPLEXITY;
import static com.bytechef.platform.ai.llm.Provider.STABILITY;
import static com.bytechef.platform.ai.llm.Provider.VERTEX_GEMINI;

import com.bytechef.commons.util.UrlValidationException;
import com.bytechef.commons.util.UrlValidatorUtils;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.DeprecatedConfigurationProperty;
import org.springframework.boot.convert.DurationUnit;
import org.springframework.util.unit.DataSize;

/**
 * Application configuration properties. Contains all configurable properties for the platform, including AI, messaging,
 * storage, security, and workflow settings.
 *
 * @author Ivica Cardic
 */
@ConfigurationProperties(prefix = "bytechef", ignoreUnknownFields = false)
@SuppressFBWarnings("EI")
public class ApplicationProperties implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(ApplicationProperties.class);

    /**
     * Application edition type.
     */
    public enum Edition {
        /**
         * Community Edition
         */
        CE,
        /**
         * Enterprise Edition
         */
        EE
    }

    /**
     * AI and machine learning configuration
     */
    private Ai ai = new Ai();

    /**
     * Analytics configuration
     */
    private Analytics analytics = new Analytics();

    private Approval approval = new Approval();

    private AssetFile assetFile = new AssetFile();

    /**
     * Apps (EE) configuration
     */
    private App app = new App();

    /**
     * Default @Async executor configuration
     */
    private Async async = new Async();

    private Automation automation = new Automation();

    /**
     * Audit events configuration
     */
    private Audit audit = new Audit();

    /**
     * Cache provider configuration
     */
    private Cache cache = new Cache();

    /**
     * Cloud provider configuration
     */
    private Cloud cloud = new Cloud();

    private Cli cli = new Cli();

    /**
     * Component registry configuration
     */
    private Component component = new Component();

    /**
     * Workflow coordinator configuration
     */
    private Coordinator coordinator = new Coordinator();

    /**
     * Database datasource configuration
     */
    private Datasource datasource = new Datasource();

    /**
     * Data storage provider configuration
     */
    private DataStorage dataStorage;

    /**
     * Data table storage configuration
     */
    private DataTable dataTable = new DataTable();

    /**
     * Service discovery configuration
     */
    private DiscoveryService discoveryService = new DiscoveryService();

    /**
     * Application edition (CE or EE)
     */
    private Edition edition;

    private Embedded embedded = new Embedded();

    /**
     * Optional environment override (DEVELOPMENT, STAGING, PRODUCTION)
     */
    private Environment environment;

    /**
     * Encryption configuration
     */
    private Encryption encryption;

    /**
     * External invocation log configuration
     */
    private ExternalInvocationLog externalInvocationLog = new ExternalInvocationLog();

    /**
     * List of enabled feature flags
     */
    private List<String> featureFlags;

    /**
     * File storage provider configuration
     */
    private FileStorage fileStorage = new FileStorage();

    /**
     * Help hub configuration
     */
    private HelpHub helpHub = new HelpHub();

    /**
     * Kafka connection configuration
     */
    private Kafka kafka = new Kafka();

    /**
     * Email configuration
     */
    private Mail mail = new Mail();

    /**
     * MCP server catalog configuration
     */
    private McpServerCatalog mcpServerCatalog = new McpServerCatalog();

    /**
     * Message broker configuration
     */
    private MessageBroker messageBroker = new MessageBroker();

    /**
     * OAuth2 configuration
     */
    private Oauth2 oauth2 = new Oauth2();

    /**
     * Observability and logging configuration
     */
    private Observability observability = new Observability();

    /**
     * Public URL for the application
     */
    private String publicUrl;

    /**
     * RabbitMQ connection configuration
     */
    private Rabbitmq rabbitmq = new Rabbitmq();

    /**
     * Redis connection configuration
     */
    private Redis redis = new Redis();

    private Remote remote = new Remote();

    /**
     * Static resources configuration
     */
    private Resources resources = new Resources();

    /**
     * Script execution configuration: the guest polyglot sandbox and the task runner allowlist.
     */
    private Script script = new Script();

    /**
     * Security configuration
     */
    private Security security;

    /**
     * HTTP session configuration
     */
    private Session session = new Session();

    /**
     * User sign-up configuration
     */
    private SignUp signUp = new SignUp();

    /**
     * Scheduler configuration
     */
    private Scheduler scheduler = new Scheduler();

    /**
     * Multi-tenancy configuration
     */
    private Tenant tenant = new Tenant();

    /**
     * Database upgrade (Liquibase) configuration
     */
    private Upgrade upgrade = new Upgrade();

    /**
     * User guiding configuration
     */
    private UserGuiding userGuiding = new UserGuiding();

    /**
     * Webhook node configuration for serving the public webhook endpoints
     */
    private Webhook webhook = new Webhook();

    /**
     * Outbound webhook delivery configuration
     */
    private WebhookDelivery webhookDelivery = new WebhookDelivery();

    /**
     * Webhook URL for external integrations
     */
    private String webhookUrl;
    private Worker worker = new Worker();

    /**
     * Workflow engine configuration
     */
    private Workflow workflow = new Workflow();

    /**
     * Workflow templates configuration
     */
    private WorkflowTemplates workflowTemplates = new WorkflowTemplates();

    @Override
    public void afterPropertiesSet() {
        if (!automation.isEnabled() && !(embedded.isEnabled() && edition == Edition.EE)) {
            throw new IllegalStateException(
                "At least one of Automation and Embedded must be available. Set bytechef.automation.enabled to true, " +
                    "or use the Enterprise Edition with bytechef.embedded.enabled set to true.");
        }

        if (!automation.isEnabled()) {
            log.info("Automation is disabled by bytechef.automation.enabled, its triggers do not start workflows");
        }

        if (!embedded.isEnabled()) {
            log.info("Embedded is disabled by bytechef.embedded.enabled, its triggers do not start workflows");
        }

        Ai.AgentUtils agentUtils = ai.getAgentUtils();
        Component.Http http = component.getHttp();
        Oauth2.Discovery discovery = oauth2.getDiscovery();

        validateAllowedPrivateHosts("bytechef.ai.agent-utils", agentUtils.getAllowedPrivateHosts());
        validateAllowedPrivateHosts("bytechef.component.http", http.getAllowedPrivateHosts());
        validateAllowedPrivateHosts("bytechef.oauth2.discovery", discovery.getAllowedPrivateHosts());
        validateAllowedPrivateHosts("bytechef.webhook-delivery", webhookDelivery.getAllowedPrivateHosts());
    }

    public Ai getAi() {
        return ai;
    }

    public Analytics getAnalytics() {
        return analytics;
    }

    public App getApp() {
        return app;
    }

    public Approval getApproval() {
        return approval;
    }

    public AssetFile getAssetFile() {
        return assetFile;
    }

    public Async getAsync() {
        return async;
    }

    public Audit getAudit() {
        return audit;
    }

    public Automation getAutomation() {
        return automation;
    }

    public Cache getCache() {
        return cache;
    }

    public Cli getCli() {
        return cli;
    }

    public Cloud getCloud() {
        return cloud;
    }

    public Component getComponent() {
        return component;
    }

    public Coordinator getCoordinator() {
        return coordinator;
    }

    public Datasource getDatasource() {
        return datasource;
    }

    public DataStorage getDataStorage() {
        return dataStorage;
    }

    public DataTable getDataTable() {
        return dataTable;
    }

    public DiscoveryService getDiscoveryService() {
        return discoveryService;
    }

    public Edition getEdition() {
        return edition;
    }

    public Embedded getEmbedded() {
        return embedded;
    }

    public Environment getEnvironment() {
        return environment;
    }

    public Encryption getEncryption() {
        return encryption;
    }

    public ExternalInvocationLog getExternalInvocationLog() {
        return externalInvocationLog;
    }

    public List<String> getFeatureFlags() {
        return featureFlags;
    }

    public FileStorage getFileStorage() {
        return fileStorage;
    }

    public HelpHub getHelpHub() {
        return helpHub;
    }

    public Kafka getKafka() {
        return kafka;
    }

    public Mail getMail() {
        return mail;
    }

    public McpServerCatalog getMcpServerCatalog() {
        return mcpServerCatalog;
    }

    public MessageBroker getMessageBroker() {
        return messageBroker;
    }

    public Oauth2 getOauth2() {
        return oauth2;
    }

    public Observability getObservability() {
        return observability;
    }

    public String getPublicUrl() {
        return publicUrl;
    }

    public Rabbitmq getRabbitmq() {
        return rabbitmq;
    }

    public Redis getRedis() {
        return redis;
    }

    public Remote getRemote() {
        return remote;
    }

    public Resources getResources() {
        return resources;
    }

    public Script getScript() {
        return script;
    }

    public Security getSecurity() {
        return security;
    }

    public Session getSession() {
        return session;
    }

    public Scheduler getScheduler() {
        return scheduler;
    }

    public SignUp getSignUp() {
        return signUp;
    }

    public Tenant getTenant() {
        return tenant;
    }

    public Upgrade getUpgrade() {
        return upgrade;
    }

    public UserGuiding getUserGuiding() {
        return userGuiding;
    }

    public Webhook getWebhook() {
        return webhook;
    }

    public WebhookDelivery getWebhookDelivery() {
        return webhookDelivery;
    }

    public String getWebhookUrl() {
        return webhookUrl;
    }

    public Worker getWorker() {
        return worker;
    }

    public Workflow getWorkflow() {
        return workflow;
    }

    public WorkflowTemplates getWorkflowTemplates() {
        return workflowTemplates;
    }

    public void setAi(Ai ai) {
        this.ai = ai;
    }

    public void setAnalytics(Analytics analytics) {
        this.analytics = analytics;
    }

    public void setApp(App app) {
        this.app = app;
    }

    public void setApproval(Approval approval) {
        this.approval = approval;
    }

    public void setAssetFile(AssetFile assetFile) {
        this.assetFile = assetFile;
    }

    public void setAsync(Async async) {
        this.async = async;
    }

    public void setAudit(Audit audit) {
        this.audit = audit;
    }

    public void setAutomation(Automation automation) {
        this.automation = automation;
    }

    public void setCache(Cache cache) {
        this.cache = cache;
    }

    public void setCli(Cli cli) {
        this.cli = cli;
    }

    public void setCloud(Cloud cloud) {
        this.cloud = cloud;
    }

    public void setComponent(Component component) {
        this.component = component;
    }

    public void setCoordinator(Coordinator coordinator) {
        this.coordinator = coordinator;
    }

    public void setDatasource(Datasource datasource) {
        this.datasource = datasource;
    }

    public void setDataStorage(DataStorage dataStorage) {
        this.dataStorage = dataStorage;
    }

    public void setDataTable(DataTable dataTable) {
        this.dataTable = dataTable;
    }

    public void setDiscoveryService(DiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    public void setEdition(Edition edition) {
        this.edition = edition;
    }

    public void setEmbedded(Embedded embedded) {
        this.embedded = embedded;
    }

    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    public void setEncryption(Encryption encryption) {
        this.encryption = encryption;
    }

    public void setExternalInvocationLog(ExternalInvocationLog externalInvocationLog) {
        this.externalInvocationLog = externalInvocationLog;
    }

    public void setFeatureFlags(List<String> featureFlags) {
        this.featureFlags = featureFlags;
    }

    public void setFileStorage(FileStorage fileStorage) {
        this.fileStorage = fileStorage;
    }

    public void setHelpHub(HelpHub helpHub) {
        this.helpHub = helpHub;
    }

    public void setKafka(Kafka kafka) {
        this.kafka = kafka;
    }

    public void setMail(Mail mail) {
        this.mail = mail;
    }

    public void setMcpServerCatalog(McpServerCatalog mcpServerCatalog) {
        this.mcpServerCatalog = mcpServerCatalog;
    }

    public void setMessageBroker(MessageBroker messageBroker) {
        this.messageBroker = messageBroker;
    }

    public void setOauth2(Oauth2 oauth2) {
        this.oauth2 = oauth2;
    }

    public void setObservability(Observability observability) {
        this.observability = observability;
    }

    public void setPublicUrl(String publicUrl) {
        this.publicUrl = publicUrl;
    }

    public void setRabbitmq(Rabbitmq rabbitmq) {
        this.rabbitmq = rabbitmq;
    }

    public void setRedis(Redis redis) {
        this.redis = redis;
    }

    public void setRemote(Remote remote) {
        this.remote = remote;
    }

    public void setResources(Resources resources) {
        this.resources = resources;
    }

    public void setScript(Script script) {
        this.script = script;
    }

    public void setSecurity(Security security) {
        this.security = security;
    }

    public void setSession(Session session) {
        this.session = session;
    }

    public void setScheduler(Scheduler scheduler) {
        this.scheduler = scheduler;
    }

    public void setSignUp(SignUp signUp) {
        this.signUp = signUp;
    }

    public void setTenant(Tenant tenant) {
        this.tenant = tenant;
    }

    public void setUpgrade(Upgrade upgrade) {
        this.upgrade = upgrade;
    }

    public void setUserGuiding(UserGuiding userGuiding) {
        this.userGuiding = userGuiding;
    }

    public void setWebhook(Webhook webhook) {
        this.webhook = webhook;
    }

    public void setWebhookDelivery(WebhookDelivery webhookDelivery) {
        this.webhookDelivery = webhookDelivery;
    }

    public void setWebhookUrl(String webhookUrl) {
        this.webhookUrl = webhookUrl;
    }

    public void setWorker(Worker worker) {
        this.worker = worker;
    }

    public void setWorkflow(Workflow workflow) {
        this.workflow = workflow;
    }

    public void setWorkflowTemplates(WorkflowTemplates workflowTemplates) {
        this.workflowTemplates = workflowTemplates;
    }

    private static void validateAllowedPrivateHosts(String prefix, List<String> allowedPrivateHosts) {
        try {
            UrlValidatorUtils.validateAllowedHosts(allowedPrivateHosts);
        } catch (UrlValidationException urlValidationException) {
            throw new IllegalStateException(
                prefix + ".allowed-private-hosts is not valid. " + urlValidationException.getMessage(),
                urlValidationException);
        }
    }

    /**
     * Observability and logging configuration for monitoring and diagnostics.
     */
    public static class Observability {

        /**
         * Logging observability configuration
         */
        private Logging logging = new Logging();

        /**
         * Metrics observability configuration
         */
        private Metrics metrics = new Metrics();

        /**
         * Tracing observability configuration
         */
        private Tracing tracing = new Tracing();

        public Logging getLogging() {
            return logging;
        }

        public Metrics getMetrics() {
            return metrics;
        }

        public Tracing getTracing() {
            return tracing;
        }

        public void setLogging(Logging logging) {
            this.logging = logging;
        }

        public void setMetrics(Metrics metrics) {
            this.metrics = metrics;
        }

        public void setTracing(Tracing tracing) {
            this.tracing = tracing;
        }

        public static class Logging {

            /**
             * AWS Signature Version 4 signing of the OTLP logging export requests
             */
            private Aws aws = new Aws();

            /**
             * Whether observability logging features are enabled
             */
            private boolean enabled;

            /**
             * OTLP endpoint for logging export
             */
            private String endpoint;

            public Aws getAws() {
                return aws;
            }

            public String getEndpoint() {
                return endpoint;
            }

            public boolean isEnabled() {
                return enabled;
            }

            public void setAws(Aws aws) {
                this.aws = aws;
            }

            public void setEndpoint(String endpoint) {
                this.endpoint = endpoint;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public static class Aws {

                /**
                 * Whether OTLP logging export requests are signed with AWS Signature Version 4, required by the
                 * CloudWatch OTLP endpoint (https://logs.{region}.amazonaws.com/v1/logs)
                 */
                private boolean enabled;

                /**
                 * Name of the existing CloudWatch log group the logs are written to, sent as the x-aws-log-group
                 * request header
                 */
                private String logGroup;

                /**
                 * Name of the existing CloudWatch log stream the logs are written to, sent as the x-aws-log-stream
                 * request header
                 */
                private String logStream;

                /**
                 * AWS region used in the signature scope; derived from the endpoint host when not set
                 */
                private String region;

                /**
                 * AWS service name used in the signature scope
                 */
                private String service;

                public String getLogGroup() {
                    return logGroup;
                }

                public String getLogStream() {
                    return logStream;
                }

                public String getRegion() {
                    return region;
                }

                public String getService() {
                    return service;
                }

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }

                public void setLogGroup(String logGroup) {
                    this.logGroup = logGroup;
                }

                public void setLogStream(String logStream) {
                    this.logStream = logStream;
                }

                public void setRegion(String region) {
                    this.region = region;
                }

                public void setService(String service) {
                    this.service = service;
                }
            }
        }

        public static class Metrics {

            /**
             * Whether observability features are enabled
             */
            private boolean enabled;

            /**
             * OTLP endpoint for metrics export
             */
            private String endpoint;

            public String getEndpoint() {
                return endpoint;
            }

            public void setEndpoint(String endpoint) {
                this.endpoint = endpoint;
            }

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        public static class Tracing {
            /**
             * Whether observability features are enabled
             */
            private boolean enabled;
            /**
             * OTLP endpoint for tracing export
             */
            private String endpoint;

            public String getEndpoint() {
                return endpoint;
            }

            public void setEndpoint(String endpoint) {
                this.endpoint = endpoint;
            }

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }
    }

    /**
     * Apps (EE) configuration: the app-facing execution, HTTP proxy and workflow run surfaces. Defaults live in
     * application-bytechef.yml.
     */
    public static class App {

        private BytechefHosting bytechefHosting = new BytechefHosting();

        private Chat chat = new Chat();

        private DataTable dataTable = new DataTable();

        /**
         * Following deployments that a hosting provider builds
         */
        private Deployment deployment = new Deployment();

        /**
         * Action and tool execution limits
         */
        private Execution execution = new Execution();

        /**
         * HTTP proxy limits
         */
        private Proxy proxy = new Proxy();

        /**
         * Limits of an app running a bound workflow
         */
        private WorkflowRun workflow = new WorkflowRun();

        public BytechefHosting getBytechefHosting() {
            return bytechefHosting;
        }

        public Chat getChat() {
            return chat;
        }

        public DataTable getDataTable() {
            return dataTable;
        }

        public Deployment getDeployment() {
            return deployment;
        }

        public Execution getExecution() {
            return execution;
        }

        public Proxy getProxy() {
            return proxy;
        }

        public WorkflowRun getWorkflow() {
            return workflow;
        }

        public void setBytechefHosting(BytechefHosting bytechefHosting) {
            this.bytechefHosting = bytechefHosting;
        }

        public void setChat(Chat chat) {
            this.chat = chat;
        }

        public void setDataTable(DataTable dataTable) {
            this.dataTable = dataTable;
        }

        public void setDeployment(Deployment deployment) {
            this.deployment = deployment;
        }

        public void setExecution(Execution execution) {
            this.execution = execution;
        }

        public void setProxy(Proxy proxy) {
            this.proxy = proxy;
        }

        public void setWorkflow(WorkflowRun workflow) {
            this.workflow = workflow;
        }

        public static class BytechefHosting {

            private int callsPerMinute;

            private long maxRequestBytes;

            public int getCallsPerMinute() {
                return callsPerMinute;
            }

            public long getMaxRequestBytes() {
                return maxRequestBytes;
            }

            public void setCallsPerMinute(int callsPerMinute) {
                this.callsPerMinute = callsPerMinute;
            }

            public void setMaxRequestBytes(long maxRequestBytes) {
                this.maxRequestBytes = maxRequestBytes;
            }
        }

        public static class Chat {

            private Duration answerTimeLimit;

            private int eventConcurrencyLimit;

            private int maxAnswerLength;

            private int maxFilesPerMessage;

            private int maxMessageLength;

            private int maxOpenStreams;

            private long maxPictureSizeBytes;

            private int maxRunningAnswers;

            private long maxTextSizeBytes;

            private long maxTotalFileSizeBytes;

            private int messagesPerDay;

            private int messagesPerDayOfApp;

            private int messagesPerMinute;

            private String retentionCron;

            private int retentionDays;

            private Duration saveInterval;

            private String sweepCron;

            public Duration getAnswerTimeLimit() {
                return answerTimeLimit;
            }

            public int getEventConcurrencyLimit() {
                return eventConcurrencyLimit;
            }

            public int getMaxAnswerLength() {
                return maxAnswerLength;
            }

            public int getMaxFilesPerMessage() {
                return maxFilesPerMessage;
            }

            public int getMaxMessageLength() {
                return maxMessageLength;
            }

            public int getMaxOpenStreams() {
                return maxOpenStreams;
            }

            public long getMaxPictureSizeBytes() {
                return maxPictureSizeBytes;
            }

            public int getMaxRunningAnswers() {
                return maxRunningAnswers;
            }

            public long getMaxTextSizeBytes() {
                return maxTextSizeBytes;
            }

            public long getMaxTotalFileSizeBytes() {
                return maxTotalFileSizeBytes;
            }

            public int getMessagesPerDay() {
                return messagesPerDay;
            }

            public int getMessagesPerDayOfApp() {
                return messagesPerDayOfApp;
            }

            public int getMessagesPerMinute() {
                return messagesPerMinute;
            }

            public String getRetentionCron() {
                return retentionCron;
            }

            public int getRetentionDays() {
                return retentionDays;
            }

            public Duration getSaveInterval() {
                return saveInterval;
            }

            public String getSweepCron() {
                return sweepCron;
            }

            public void setAnswerTimeLimit(Duration answerTimeLimit) {
                this.answerTimeLimit = answerTimeLimit;
            }

            public void setEventConcurrencyLimit(int eventConcurrencyLimit) {
                this.eventConcurrencyLimit = eventConcurrencyLimit;
            }

            public void setMaxAnswerLength(int maxAnswerLength) {
                this.maxAnswerLength = maxAnswerLength;
            }

            public void setMaxFilesPerMessage(int maxFilesPerMessage) {
                this.maxFilesPerMessage = maxFilesPerMessage;
            }

            public void setMaxMessageLength(int maxMessageLength) {
                this.maxMessageLength = maxMessageLength;
            }

            public void setMaxOpenStreams(int maxOpenStreams) {
                this.maxOpenStreams = maxOpenStreams;
            }

            public void setMaxPictureSizeBytes(long maxPictureSizeBytes) {
                this.maxPictureSizeBytes = maxPictureSizeBytes;
            }

            public void setMaxRunningAnswers(int maxRunningAnswers) {
                this.maxRunningAnswers = maxRunningAnswers;
            }

            public void setMaxTextSizeBytes(long maxTextSizeBytes) {
                this.maxTextSizeBytes = maxTextSizeBytes;
            }

            public void setMaxTotalFileSizeBytes(long maxTotalFileSizeBytes) {
                this.maxTotalFileSizeBytes = maxTotalFileSizeBytes;
            }

            public void setMessagesPerDay(int messagesPerDay) {
                this.messagesPerDay = messagesPerDay;
            }

            public void setMessagesPerDayOfApp(int messagesPerDayOfApp) {
                this.messagesPerDayOfApp = messagesPerDayOfApp;
            }

            public void setMessagesPerMinute(int messagesPerMinute) {
                this.messagesPerMinute = messagesPerMinute;
            }

            public void setRetentionCron(String retentionCron) {
                this.retentionCron = retentionCron;
            }

            public void setRetentionDays(int retentionDays) {
                this.retentionDays = retentionDays;
            }

            public void setSaveInterval(Duration saveInterval) {
                this.saveInterval = saveInterval;
            }

            public void setSweepCron(String sweepCron) {
                this.sweepCron = sweepCron;
            }
        }

        public static class DataTable {

            private Duration summaryTimeout;

            public Duration getSummaryTimeout() {
                return summaryTimeout;
            }

            public void setSummaryTimeout(Duration summaryTimeout) {
                this.summaryTimeout = summaryTimeout;
            }
        }

        /**
         * Following deployments that a hosting provider builds.
         */
        public static class Deployment {

            /**
             * Cron expression of the sweep that asks the providers for the status of unfinished deployments
             */
            private String pollCron;

            /**
             * How long a provider deployment may stay unfinished before the sweep marks it failed
             */
            private Duration timeout;

            public String getPollCron() {
                return pollCron;
            }

            public Duration getTimeout() {
                return timeout;
            }

            public void setPollCron(String pollCron) {
                this.pollCron = pollCron;
            }

            public void setTimeout(Duration timeout) {
                this.timeout = timeout;
            }
        }

        /**
         * Limits of an app calling an action or a tool.
         */
        public static class Execution {

            /**
             * Concurrent action, tool and proxy calls requested by apps. They run on their own executor so a burst from
             * apps cannot take permits from the editor's Test button or the API Platform sync path
             */
            private int concurrencyLimit;

            /**
             * Maximum time an action or tool execution requested by an app may run
             */
            private Duration timeout;

            public int getConcurrencyLimit() {
                return concurrencyLimit;
            }

            public Duration getTimeout() {
                return timeout;
            }

            public void setConcurrencyLimit(int concurrencyLimit) {
                this.concurrencyLimit = concurrencyLimit;
            }

            public void setTimeout(Duration timeout) {
                this.timeout = timeout;
            }
        }

        /**
         * Limits of an app calling a bound connection's API through the proxy.
         */
        public static class Proxy {

            /**
             * Maximum size, in bytes, of a proxied request body
             */
            private long maxRequestBytes;

            /**
             * Maximum size, in bytes, of a proxied response body
             */
            private long maxResponseBytes;

            /**
             * Maximum time a proxied request may run
             */
            private Duration timeout;

            public long getMaxRequestBytes() {
                return maxRequestBytes;
            }

            public long getMaxResponseBytes() {
                return maxResponseBytes;
            }

            public Duration getTimeout() {
                return timeout;
            }

            public void setMaxRequestBytes(long maxRequestBytes) {
                this.maxRequestBytes = maxRequestBytes;
            }

            public void setMaxResponseBytes(long maxResponseBytes) {
                this.maxResponseBytes = maxResponseBytes;
            }

            public void setTimeout(Duration timeout) {
                this.timeout = timeout;
            }
        }

        /**
         * Limits of an app running a bound workflow.
         */
        public static class WorkflowRun {

            /**
             * How long a workflow run requested by an app is waited for when the request names no wait
             */
            private Duration defaultWait;

            /**
             * The longest wait an app may request for a workflow run
             */
            private Duration maxWait;

            /**
             * How many days an app's workflow run records are kept before the retention job deletes them
             */
            private long runRetentionDays;

            /**
             * Cron expression of the daily app workflow run retention sweep
             */
            private String runRetentionCron;

            public Duration getDefaultWait() {
                return defaultWait;
            }

            public Duration getMaxWait() {
                return maxWait;
            }

            public long getRunRetentionDays() {
                return runRetentionDays;
            }

            public String getRunRetentionCron() {
                return runRetentionCron;
            }

            public void setDefaultWait(Duration defaultWait) {
                this.defaultWait = defaultWait;
            }

            public void setMaxWait(Duration maxWait) {
                this.maxWait = maxWait;
            }

            public void setRunRetentionDays(long runRetentionDays) {
                this.runRetentionDays = runRetentionDays;
            }

            public void setRunRetentionCron(String runRetentionCron) {
                this.runRetentionCron = runRetentionCron;
            }
        }
    }

    /**
     * Ai properties.
     */
    public static class Ai {

        private AgentUtils agentUtils = new AgentUtils();
        private AutoMemory autoMemory = new AutoMemory();
        private Brave brave = new Brave();
        private Copilot copilot = new Copilot();
        private Firecrawl firecrawl = new Firecrawl();
        private Hub hub = new Hub();
        private KnowledgeBase knowledgeBase = new KnowledgeBase();
        private Mcp mcp = new Mcp();
        private Memory memory = new Memory();
        private ModelCatalog modelCatalog = new ModelCatalog();
        private Provider provider = new Provider();
        private Stt stt = new Stt();
        private Vectorstore vectorstore = new Vectorstore();

        public AgentUtils getAgentUtils() {
            return agentUtils;
        }

        public AutoMemory getAutoMemory() {
            return autoMemory;
        }

        public Brave getBrave() {
            return brave;
        }

        public Copilot getCopilot() {
            return copilot;
        }

        public Firecrawl getFirecrawl() {
            return firecrawl;
        }

        public Hub getHub() {
            return hub;
        }

        public KnowledgeBase getKnowledgeBase() {
            return knowledgeBase;
        }

        public Mcp getMcp() {
            return mcp;
        }

        public Memory getMemory() {
            return memory;
        }

        public ModelCatalog getModelCatalog() {
            return modelCatalog;
        }

        public Provider getProvider() {
            return provider;
        }

        public Stt getStt() {
            return stt;
        }

        public Vectorstore getVectorstore() {
            return vectorstore;
        }

        public void setAgentUtils(AgentUtils agentUtils) {
            this.agentUtils = agentUtils;
        }

        public void setAutoMemory(AutoMemory autoMemory) {
            this.autoMemory = autoMemory;
        }

        public void setBrave(Brave brave) {
            this.brave = brave;
        }

        public void setCopilot(Copilot copilot) {
            this.copilot = copilot;
        }

        public void setFirecrawl(Firecrawl firecrawl) {
            this.firecrawl = firecrawl;
        }

        public void setHub(Hub hub) {
            this.hub = hub;
        }

        public void setKnowledgeBase(KnowledgeBase knowledgeBase) {
            this.knowledgeBase = knowledgeBase;
        }

        public void setMcp(Mcp mcp) {
            this.mcp = mcp;
        }

        public void setMemory(Memory memory) {
            this.memory = memory;
        }

        public void setModelCatalog(ModelCatalog modelCatalog) {
            this.modelCatalog = modelCatalog;
        }

        public void setProvider(Provider provider) {
            this.provider = provider;
        }

        public void setStt(Stt stt) {
            this.stt = stt;
        }

        public void setVectorstore(Vectorstore vectorstore) {
            this.vectorstore = vectorstore;
        }

        /**
         * AI Agent Utils tools configuration. Isolates the file and shell tools of each agent in its own workspace.
         */
        public static class AgentUtils {

            /**
             * Hosts the web fetch and A2A agent tools and the API connector documentation fetch may reach even though
             * they resolve to a private or loopback address, given as names, wildcards or ranges.
             */
            private List<String> allowedPrivateHosts = List.of();

            private FileSystem fileSystem = new FileSystem();
            private Shell shell = new Shell();
            private Workspace workspace = new Workspace();

            public List<String> getAllowedPrivateHosts() {
                return allowedPrivateHosts;
            }

            public FileSystem getFileSystem() {
                return fileSystem;
            }

            public Shell getShell() {
                return shell;
            }

            public Workspace getWorkspace() {
                return workspace;
            }

            public void setAllowedPrivateHosts(List<String> allowedPrivateHosts) {
                this.allowedPrivateHosts = allowedPrivateHosts;
            }

            public void setFileSystem(FileSystem fileSystem) {
                this.fileSystem = fileSystem;
            }

            public void setShell(Shell shell) {
                this.shell = shell;
            }

            public void setWorkspace(Workspace workspace) {
                this.workspace = workspace;
            }

            public static class FileSystem {

                private boolean enabled;

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }
            }

            /**
             * Shell Tools configuration. The tool is only offered when explicitly enabled; its commands run in a Docker
             * container unless running them on the server is allowed.
             */
            public static class Shell {

                /**
                 * Whether a Shell Tools element may run commands directly on the server instead of in a Docker
                 * container
                 */
                private boolean allowLocal;

                private Docker docker = new Docker();
                private boolean enabled;

                public Docker getDocker() {
                    return docker;
                }

                public boolean isAllowLocal() {
                    return allowLocal;
                }

                public boolean isEnabled() {
                    return enabled;
                }

                public void setAllowLocal(boolean allowLocal) {
                    this.allowLocal = allowLocal;
                }

                public void setDocker(Docker docker) {
                    this.docker = docker;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }

                /**
                 * Docker sandbox for shell commands. Each agent workspace gets its own container.
                 */
                public static class Docker {

                    /**
                     * Docker-compatible CLI used to manage the containers, e.g. docker or podman
                     */
                    private String command;

                    /**
                     * How long a container may stay unused before it is removed
                     */
                    private Duration idleTimeout;

                    /**
                     * Container image; it must provide /bin/bash and sleep
                     */
                    private String image;

                    public String getCommand() {
                        return command;
                    }

                    public Duration getIdleTimeout() {
                        return idleTimeout;
                    }

                    public String getImage() {
                        return image;
                    }

                    public void setCommand(String command) {
                        this.command = command;
                    }

                    public void setIdleTimeout(Duration idleTimeout) {
                        this.idleTimeout = idleTimeout;
                    }

                    public void setImage(String image) {
                        this.image = image;
                    }
                }
            }

            /**
             * Agent workspace configuration.
             */
            public static class Workspace {

                /**
                 * Base directory under which each tenant's agents get their own workspace directory
                 */
                private String basedir;
                private DataSize maxSize;
                private Duration cleanupInterval;
                private Duration idleRetention;
                private Duration testRetention;

                public String getBasedir() {
                    return basedir;
                }

                public DataSize getMaxSize() {
                    return maxSize;
                }

                public Duration getCleanupInterval() {
                    return cleanupInterval;
                }

                public Duration getIdleRetention() {
                    return idleRetention;
                }

                public Duration getTestRetention() {
                    return testRetention;
                }

                public void setBasedir(String basedir) {
                    this.basedir = basedir;
                }

                public void setMaxSize(DataSize maxSize) {
                    this.maxSize = maxSize;
                }

                public void setCleanupInterval(Duration cleanupInterval) {
                    this.cleanupInterval = cleanupInterval;
                }

                public void setIdleRetention(Duration idleRetention) {
                    this.idleRetention = idleRetention;
                }

                public void setTestRetention(Duration testRetention) {
                    this.testRetention = testRetention;
                }
            }
        }

        public static class AutoMemory {

            public enum Provider {
                AWS,
                FILESYSTEM,
                JDBC
            }

            private Provider provider;

            public Provider getProvider() {
                return provider;
            }

            public void setProvider(Provider provider) {
                this.provider = provider;
            }
        }

        /**
         * AI memory configuration. Cross-cutting concern shared by copilot, agents, and hub surfaces — not owned by any
         * single product surface. Stores conversation history for chat-style interactions.
         */
        public static class Memory {

            /**
             * Memory storage provider type.
             */
            public enum Provider {
                /**
                 * AWS-based memory storage
                 */
                AWS,
                /**
                 * In-memory storage (non-persistent)
                 */
                IN_MEMORY,
                /**
                 * JDBC-based memory storage
                 */
                JDBC,
                /**
                 * Redis-based memory storage
                 */
                REDIS
            }

            private Aws aws = new Aws();

            /**
             * Memory storage provider
             */
            private Provider provider;

            private Redis redis = new Redis();

            /**
             * Maximum number of archived (compacted-away) events kept in a session document by Chat Memory v2 when the
             * provider is REDIS or AWS.
             */
            private Integer sessionMaxArchivedEvents;

            public Aws getAws() {
                return aws;
            }

            public Provider getProvider() {
                return provider;
            }

            public Redis getRedis() {
                return redis;
            }

            public Integer getSessionMaxArchivedEvents() {
                return sessionMaxArchivedEvents;
            }

            public void setAws(Aws aws) {
                this.aws = aws;
            }

            public void setProvider(Provider provider) {
                this.provider = provider;
            }

            public void setRedis(Redis redis) {
                this.redis = redis;
            }

            public void setSessionMaxArchivedEvents(Integer sessionMaxArchivedEvents) {
                this.sessionMaxArchivedEvents = sessionMaxArchivedEvents;
            }

            /**
             * AWS S3-backed chat memory provider configuration. Active when {@code provider} is {@code AWS}.
             */
            public static class Aws {

                /**
                 * Prefix used to derive the per-tenant S3 bucket name of the chat memory repository.
                 */
                private String bucketPrefix;

                /**
                 * AWS region
                 */
                private String region;

                /**
                 * AWS access key ID
                 */
                private String accessKeyId;

                /**
                 * AWS secret access key
                 */
                private String secretAccessKey;

                /**
                 * Key prefix prepended to every stored object key.
                 */
                private String keyPrefix;

                /**
                 * Prefix used to derive the per-tenant S3 bucket name of Chat Memory v2.
                 */
                private String sessionBucketPrefix;

                public String getBucketPrefix() {
                    return bucketPrefix;
                }

                public String getRegion() {
                    return region;
                }

                public String getAccessKeyId() {
                    return accessKeyId;
                }

                public String getSecretAccessKey() {
                    return secretAccessKey;
                }

                public String getKeyPrefix() {
                    return keyPrefix;
                }

                public String getSessionBucketPrefix() {
                    return sessionBucketPrefix;
                }

                public void setBucketPrefix(String bucketPrefix) {
                    this.bucketPrefix = bucketPrefix;
                }

                public void setRegion(String region) {
                    this.region = region;
                }

                public void setAccessKeyId(String accessKeyId) {
                    this.accessKeyId = accessKeyId;
                }

                public void setSecretAccessKey(String secretAccessKey) {
                    this.secretAccessKey = secretAccessKey;
                }

                public void setKeyPrefix(String keyPrefix) {
                    this.keyPrefix = keyPrefix;
                }

                public void setSessionBucketPrefix(String sessionBucketPrefix) {
                    this.sessionBucketPrefix = sessionBucketPrefix;
                }
            }

            /**
             * Redis-backed chat memory provider configuration. Active when {@code provider} is {@code REDIS}.
             */
            public static class Redis {

                /**
                 * Redis server hostname
                 */
                private String host;

                /**
                 * Key prefix of Chat Memory v2; its keys start with {@code <prefix><tenantId>:}.
                 */
                private String sessionKeyPrefix;

                /**
                 * Redis server password, required when {@code username} is set
                 */
                private String password;

                /**
                 * Redis server port
                 */
                private Integer port;

                /**
                 * Redis ACL username
                 */
                private String username;

                public String getHost() {
                    return host;
                }

                public String getSessionKeyPrefix() {
                    return sessionKeyPrefix;
                }

                public String getPassword() {
                    return password;
                }

                public Integer getPort() {
                    return port;
                }

                public String getUsername() {
                    return username;
                }

                public void setHost(String host) {
                    this.host = host;
                }

                public void setSessionKeyPrefix(String sessionKeyPrefix) {
                    this.sessionKeyPrefix = sessionKeyPrefix;
                }

                public void setPassword(String password) {
                    this.password = password;
                }

                public void setPort(Integer port) {
                    this.port = port;
                }

                public void setUsername(String username) {
                    this.username = username;
                }
            }
        }

        public static class Hub {

            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        public static class Copilot {

            /**
             * Whether Copilot is enabled
             */
            private boolean enabled;

            /**
             * Copilot embedding configuration
             */
            private Embedding embedding = new Embedding();

            /**
             * Explicit chat-model provider to prefer for Copilot — accepts the short provider name (e.g. openAi) or the
             * full catalog key (e.g. ai.provider.openAi), case-insensitively; unrecognized values fall back to
             * auto-detection. In CE it overrides auto-detection from the configured provider API keys/endpoints. In EE
             * it is used as the environment default provider when set, provided that provider is enabled and has a
             * configured chat model; otherwise resolution falls back to the first enabled chat provider. A per-turn
             * model picked in the Copilot toolbar always overrides this.
             */
            private String provider;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public Embedding getEmbedding() {
                return embedding;
            }

            public void setEmbedding(Embedding embedding) {
                this.embedding = embedding;
            }

            public String getProvider() {
                return provider;
            }

            public void setProvider(String provider) {
                this.provider = provider;
            }

            /**
             * Copilot embedding configuration.
             */
            public static class Embedding {

                public enum Provider {
                    OLLAMA, OPENAI
                }

                /**
                 * The embedding provider key (e.g. openAi).
                 */
                private Provider provider;

                private String apiKey;

                public Provider getProvider() {
                    return provider;
                }

                public String getApiKey() {
                    return apiKey;
                }

                public void setProvider(Provider provider) {
                    this.provider = provider;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }
        }

        public static class Stt {

            public enum Provider {
                OPENAI
            }

            private Provider provider;

            private OpenAi openAi = new OpenAi();

            public Provider getProvider() {
                return provider;
            }

            public void setProvider(Provider provider) {
                this.provider = provider;
            }

            public OpenAi getOpenAi() {
                return openAi;
            }

            public void setOpenAi(OpenAi openAi) {
                this.openAi = openAi;
            }

            public static class OpenAi {

                private String baseUrl;

                private Options options = new Options();

                public String getBaseUrl() {
                    return baseUrl;
                }

                public void setBaseUrl(String baseUrl) {
                    this.baseUrl = baseUrl;
                }

                public Options getOptions() {
                    return options;
                }

                public void setOptions(Options options) {
                    this.options = options;
                }

                public static class Options {

                    private String model;

                    public String getModel() {
                        return model;
                    }

                    public void setModel(String model) {
                        this.model = model;
                    }
                }
            }
        }

        /**
         * Brave Search API configuration.
         */
        public static class Brave {

            /**
             * Brave Search API key
             */
            private String apiKey;

            /**
             * Whether Brave Search is enabled
             */
            private boolean enabled;

            public String getApiKey() {
                return apiKey;
            }

            public void setApiKey(String apiKey) {
                this.apiKey = apiKey;
            }

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        /**
         * Firecrawl web scraping service configuration.
         */
        public static class Firecrawl {

            /**
             * Firecrawl API key
             */
            private String apiKey;

            /**
             * Firecrawl API base URL
             */
            private String baseUrl;

            /**
             * Whether Firecrawl is enabled
             */
            private boolean enabled;

            public String getApiKey() {
                return apiKey;
            }

            public void setApiKey(String apiKey) {
                this.apiKey = apiKey;
            }

            public String getBaseUrl() {
                return baseUrl;
            }

            public void setBaseUrl(String baseUrl) {
                this.baseUrl = baseUrl;
            }

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        /**
         * Knowledge base configuration.
         */
        public static class KnowledgeBase {

            /**
             * Whether knowledge base AI features are enabled
             */
            private boolean enabled;

            /**
             * Maximum total size in bytes of all knowledge base documents in a tenant. 0 means unlimited. Default 1 GB.
             */
            private long maxSizeBytes;

            /**
             * OCR configuration
             */
            private Ocr ocr = new Ocr();

            /**
             * Event subscription configuration
             */
            private Subscriptions subscriptions = new Subscriptions();

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public long getMaxSizeBytes() {
                return maxSizeBytes;
            }

            public void setMaxSizeBytes(long maxSizeBytes) {
                this.maxSizeBytes = maxSizeBytes;
            }

            public Ocr getOcr() {
                return ocr;
            }

            public void setOcr(Ocr ocr) {
                this.ocr = ocr;
            }

            public Subscriptions getSubscriptions() {
                return subscriptions;
            }

            public void setSubscriptions(Subscriptions subscriptions) {
                this.subscriptions = subscriptions;
            }

            /**
             * OCR configuration for knowledge base document processing.
             */
            public static class Ocr {

                /**
                 * OCR provider type.
                 */
                public enum Provider {
                    /**
                     * No OCR provider
                     */
                    NONE,
                    /**
                     * Azure OCR provider
                     */
                    AZURE,
                    /**
                     * Mistral OCR provider
                     */
                    MISTRAL
                }

                /**
                 * OCR provider
                 */
                private Provider provider;

                /**
                 * Mistral OCR configuration
                 */
                private Mistral mistral = new Mistral();

                public Provider getProvider() {
                    return provider;
                }

                public void setProvider(Provider provider) {
                    this.provider = provider;
                }

                public Mistral getMistral() {
                    return mistral;
                }

                public void setMistral(Mistral mistral) {
                    this.mistral = mistral;
                }

                /**
                 * Mistral OCR configuration.
                 */
                public static class Mistral {

                    /**
                     * Mistral API key
                     */
                    private String apiKey;

                    public String getApiKey() {
                        return apiKey;
                    }

                    public void setApiKey(String apiKey) {
                        this.apiKey = apiKey;
                    }
                }
            }

            /**
             * Event subscription configuration for knowledge base events.
             */
            public static class Subscriptions {

                /**
                 * Number of subscribers for document process events
                 */
                private int documentProcessEvents;

                /**
                 * Number of subscribers for document chunk update events
                 */
                private int documentChunkUpdateEvents;

                public int getDocumentProcessEvents() {
                    return documentProcessEvents;
                }

                public void setDocumentProcessEvents(int documentProcessEvents) {
                    this.documentProcessEvents = documentProcessEvents;
                }

                public int getDocumentChunkUpdateEvents() {
                    return documentChunkUpdateEvents;
                }

                public void setDocumentChunkUpdateEvents(int documentChunkUpdateEvents) {
                    this.documentChunkUpdateEvents = documentChunkUpdateEvents;
                }
            }
        }

        /**
         * MCP (Model Context Protocol) server configuration.
         */
        public static class Mcp {

            private Server server = new Server();

            public Server getServer() {
                return server;
            }

            public void setServer(Server server) {
                this.server = server;
            }

            /**
             * MCP server settings.
             */
            public static class Server {

                /**
                 * Whether the MCP server is enabled
                 */
                private boolean enabled;

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }
            }
        }

        public static class ModelCatalog {

            private Refresh refresh = new Refresh();

            public Refresh getRefresh() {
                return refresh;
            }

            public void setRefresh(Refresh refresh) {
                this.refresh = refresh;
            }

            public static class Refresh {

                private boolean enabled;
                private Duration interval;
                private String url;

                public Duration getInterval() {
                    return interval;
                }

                public String getUrl() {
                    return url;
                }

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }

                public void setInterval(Duration interval) {
                    this.interval = interval;
                }

                public void setUrl(String url) {
                    this.url = url;
                }
            }
        }

        /**
         * AI provider API key configuration for various AI services.
         */
        public static class Provider {

//            /** Amazon Bedrock Anthropic Claude 2 configuration */
//            private AmazonBedrockAnthropic2 amazonBedrockAnthropic2 = new AmazonBedrockAnthropic2();
//
//            /** Amazon Bedrock Anthropic Claude 3 configuration */
//            private AmazonBedrockAnthropic3 amazonBedrockAnthropic3 = new AmazonBedrockAnthropic3();
//
//            /** Amazon Bedrock Cohere configuration */
//            private AmazonBedrockCohere amazonBedrockCohere = new AmazonBedrockCohere();
//
//            /** Amazon Bedrock Jurassic-2 configuration */
//            private AmazonBedrockJurassic2 amazonBedrockJurassic2 = new AmazonBedrockJurassic2();
//
//            /** Amazon Bedrock Llama configuration */
//            private AmazonBedrockLlama amazonBedrockLlama = new AmazonBedrockLlama();
//
//            /** Amazon Bedrock Titan configuration */
//            private AmazonBedrockTitan amazonBedrockTitan = new AmazonBedrockTitan();

            /**
             * Anthropic Claude configuration
             */
            private Anthropic anthropic = new Anthropic();

            /**
             * Azure OpenAI configuration
             */
            private AzureOpenAi azureOpenAi = new AzureOpenAi();

            /**
             * Chat model configuration grouped by provider
             */
            private Chat chat = new Chat();

            /**
             * DeepSeek configuration
             */
            private DeepSeek deepSeek = new DeepSeek();

            /**
             * Embedding model configuration grouped by provider
             */
            private Embedding embedding = new Embedding();

            /**
             * xAI Grok configuration
             */
            private Grok grok = new Grok();

            /**
             * Groq configuration
             */
            private Groq groq = new Groq();

            /**
             * Image model configuration grouped by provider
             */
            private Image image = new Image();

            /**
             * Mistral AI configuration
             */
            private Mistral mistral = new Mistral();

            /**
             * NVIDIA AI configuration
             */
            private Nvidia nvidia = new Nvidia();

            /**
             * Ollama configuration
             */
            private Ollama ollama = new Ollama();

            /**
             * OpenAI configuration
             */
            private OpenAi openAi = new OpenAi();

            /**
             * Perplexity AI configuration
             */
            private Perplexity perplexity = new Perplexity();

            /**
             * Stability AI configuration
             */
            private Stability stability = new Stability();

            /**
             * Google Vertex AI Gemini configuration
             */
            private VertexGemini vertexGemini = new VertexGemini();

            private final Map<String, Supplier<String>> apiKeySuppliers = Map.ofEntries(
                Map.entry(ANTHROPIC.getName(), () -> anthropic.getApiKey()),
                Map.entry(AZURE_OPEN_AI.getName(), () -> azureOpenAi.getApiKey()),
                Map.entry(DEEPSEEK.getName(), () -> deepSeek.getApiKey()),
                Map.entry(GROK.getName(), () -> grok.getApiKey()),
                Map.entry(GROQ.getName(), () -> groq.getApiKey()),
                Map.entry(MISTRAL.getName(), () -> mistral.getApiKey()),
                Map.entry(NVIDIA.getName(), () -> nvidia.getApiKey()),
                Map.entry(OLLAMA.getName(), () -> ollama.getApiKey()),
                Map.entry(OPEN_AI.getName(), () -> openAi.getApiKey()),
                Map.entry(PERPLEXITY.getName(), () -> perplexity.getApiKey()),
                Map.entry(STABILITY.getName(), () -> stability.getApiKey()),
                Map.entry(VERTEX_GEMINI.getName(), () -> vertexGemini.getApiKey()));

//            public AmazonBedrockAnthropic2 getAmazonBedrockAnthropic2() {
//                return amazonBedrockAnthropic2;
//            }
//
//            public AmazonBedrockAnthropic3 getAmazonBedrockAnthropic3() {
//                return amazonBedrockAnthropic3;
//            }
//
//            public AmazonBedrockCohere getAmazonBedrockCohere() {
//                return amazonBedrockCohere;
//            }
//
//            public AmazonBedrockJurassic2 getAmazonBedrockJurassic2() {
//                return amazonBedrockJurassic2;
//            }
//
//            public AmazonBedrockLlama getAmazonBedrockLlama() {
//                return amazonBedrockLlama;
//            }
//
//            public AmazonBedrockTitan getAmazonBedrockTitan() {
//                return amazonBedrockTitan;
//            }

            public Anthropic getAnthropic() {
                return anthropic;
            }

            public AzureOpenAi getAzureOpenAi() {
                return azureOpenAi;
            }

            public Chat getChat() {
                return chat;
            }

            public DeepSeek getDeepSeek() {
                return deepSeek;
            }

            public Embedding getEmbedding() {
                return embedding;
            }

            public Grok getGrok() {
                return grok;
            }

            public Groq getGroq() {
                return groq;
            }

            public Image getImage() {
                return image;
            }

            public Nvidia getNvidia() {
                return nvidia;
            }

            public Mistral getMistral() {
                return mistral;
            }

            public Ollama getOllama() {
                return ollama;
            }

            public OpenAi getOpenAi() {
                return openAi;
            }

            public Perplexity getPerplexity() {
                return perplexity;
            }

            public Stability getStability() {
                return stability;
            }

            public String getApiKey(String providerName) {
                Supplier<String> apiKeySupplier = apiKeySuppliers.get(providerName);

                if (apiKeySupplier == null) {
                    return null;
                }

                String apiKey = apiKeySupplier.get();

                return apiKey == null || apiKey.isBlank() ? null : apiKey;
            }

            public VertexGemini getVertexGemini() {
                return vertexGemini;
            }

//            public void setAmazonBedrockAnthropic2(AmazonBedrockAnthropic2 amazonBedrockAnthropic2) {
//                this.amazonBedrockAnthropic2 = amazonBedrockAnthropic2;
//            }
//
//            public void setAmazonBedrockAnthropic3(AmazonBedrockAnthropic3 amazonBedrockAnthropic3) {
//                this.amazonBedrockAnthropic3 = amazonBedrockAnthropic3;
//            }
//
//            public void setAmazonBedrockCohere(AmazonBedrockCohere amazonBedrockCohere) {
//                this.amazonBedrockCohere = amazonBedrockCohere;
//            }
//
//            public void setAmazonBedrockJurassic2(AmazonBedrockJurassic2 amazonBedrockJurassic2) {
//                this.amazonBedrockJurassic2 = amazonBedrockJurassic2;
//            }
//
//            public void setAmazonBedrockLlama(AmazonBedrockLlama amazonBedrockLlama) {
//                this.amazonBedrockLlama = amazonBedrockLlama;
//            }
//
//            public void setAmazonBedrockTitan(AmazonBedrockTitan amazonBedrockTitan) {
//                this.amazonBedrockTitan = amazonBedrockTitan;
//            }

            public void setAnthropic(Anthropic anthropic) {
                this.anthropic = anthropic;
            }

            public void setAzureOpenAi(AzureOpenAi azureOpenAi) {
                this.azureOpenAi = azureOpenAi;
            }

            public void setChat(Chat chat) {
                this.chat = chat;
            }

            public void setDeepSeek(DeepSeek deepSeek) {
                this.deepSeek = deepSeek;
            }

            public void setEmbedding(Embedding embedding) {
                this.embedding = embedding;
            }

            public void setGrok(Grok grok) {
                this.grok = grok;
            }

            public void setGroq(Groq groq) {
                this.groq = groq;
            }

            public void setImage(Image image) {
                this.image = image;
            }

            public void setNvidia(Nvidia nvidia) {
                this.nvidia = nvidia;
            }

            public void setMistral(Mistral mistral) {
                this.mistral = mistral;
            }

            public void setOllama(Ollama ollama) {
                this.ollama = ollama;
            }

            public void setOpenAi(OpenAi openAi) {
                this.openAi = openAi;
            }

            public void setPerplexity(Perplexity perplexity) {
                this.perplexity = perplexity;
            }

            public void setStability(Stability stability) {
                this.stability = stability;
            }

            public void setVertexGemini(VertexGemini vertexGemini) {
                this.vertexGemini = vertexGemini;
            }

            /**
             * Amazon Bedrock Anthropic Claude 2 API configuration.
             */
            public static class AmazonBedrockAnthropic2 {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Amazon Bedrock Anthropic Claude 3 API configuration.
             */
            public static class AmazonBedrockAnthropic3 {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Amazon Bedrock Cohere API configuration.
             */
            public static class AmazonBedrockCohere {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Amazon Bedrock Jurassic-2 API configuration.
             */
            public static class AmazonBedrockJurassic2 {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Amazon Bedrock Llama API configuration.
             */
            public static class AmazonBedrockLlama {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Amazon Bedrock Titan API configuration.
             */
            public static class AmazonBedrockTitan {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Anthropic Claude API configuration.
             */
            public static class Anthropic {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Azure OpenAI API configuration.
             */
            public static class AzureOpenAi {
                /**
                 * API key
                 */
                private String apiKey;

                /**
                 * Per-deployment Azure OpenAI resource endpoint (e.g. https://my-resource.openai.azure.com).
                 */
                private String endpoint;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }

                public String getEndpoint() {
                    return endpoint;
                }

                public void setEndpoint(String endpoint) {
                    this.endpoint = endpoint;
                }
            }

            /**
             * DeepSeek API configuration.
             */
            public static class DeepSeek {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * xAI Grok API configuration.
             */
            public static class Grok {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Groq API configuration.
             */
            public static class Groq {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * NVIDIA AI API configuration.
             */
            public static class Nvidia {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Mistral AI API configuration.
             */
            public static class Mistral {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Ollama API configuration.
             */
            public static class Ollama {
                /**
                 * API key
                 */
                private String apiKey;

                /**
                 * Base URL of the Ollama server (e.g. http://localhost:11434). Serves as the fallback for both chat and
                 * embedding models when no per-environment URL is configured in the AI Providers catalog. When blank,
                 * the Ollama client defaults to http://localhost:11434.
                 */
                private String url;

                public String getApiKey() {
                    return apiKey;
                }

                public String getUrl() {
                    return url;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }

                public void setUrl(String url) {
                    this.url = url;
                }
            }

            /**
             * OpenAI API configuration.
             */
            public static class OpenAi {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Perplexity AI API configuration.
             */
            public static class Perplexity {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Stability AI API configuration.
             */
            public static class Stability {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Google Vertex AI Gemini API configuration.
             */
            public static class VertexGemini {
                /**
                 * API key
                 */
                private String apiKey;

                public String getApiKey() {
                    return apiKey;
                }

                public void setApiKey(String apiKey) {
                    this.apiKey = apiKey;
                }
            }

            /**
             * Chat model configuration grouped by provider.
             */
            public static class Chat {

                /**
                 * Anthropic chat model configuration
                 */
                private Anthropic anthropic = new Anthropic();

                /**
                 * Azure OpenAI chat model configuration
                 */
                private AzureOpenAi azureOpenAi = new AzureOpenAi();

                /**
                 * DeepSeek chat model configuration
                 */
                private DeepSeek deepSeek = new DeepSeek();

                /**
                 * xAI Grok chat model configuration
                 */
                private Grok grok = new Grok();

                /**
                 * Groq chat model configuration
                 */
                private Groq groq = new Groq();

                /**
                 * Mistral AI chat model configuration
                 */
                private Mistral mistral = new Mistral();

                /**
                 * NVIDIA AI chat model configuration
                 */
                private Nvidia nvidia = new Nvidia();

                /**
                 * Ollama chat model configuration
                 */
                private Ollama ollama = new Ollama();

                /**
                 * OpenAI chat model configuration
                 */
                private OpenAi openAi = new OpenAi();

                /**
                 * Perplexity AI chat model configuration
                 */
                private Perplexity perplexity = new Perplexity();

                /**
                 * Google Vertex AI Gemini chat model configuration
                 */
                private VertexGemini vertexGemini = new VertexGemini();

                private final Map<String, Supplier<String>> modelSuppliers = Map.ofEntries(
                    Map.entry("anthropic", () -> anthropic.getOptions()
                        .getModel()),
                    Map.entry("azureOpenAi", () -> azureOpenAi.getOptions()
                        .getModel()),
                    Map.entry("deepseek", () -> deepSeek.getOptions()
                        .getModel()),
                    Map.entry("grok", () -> grok.getOptions()
                        .getModel()),
                    Map.entry("groq", () -> groq.getOptions()
                        .getModel()),
                    Map.entry("mistral", () -> mistral.getOptions()
                        .getModel()),
                    Map.entry("nvidia", () -> nvidia.getOptions()
                        .getModel()),
                    Map.entry("ollama", () -> ollama.getOptions()
                        .getModel()),
                    Map.entry("openAi", () -> openAi.getOptions()
                        .getModel()),
                    Map.entry("perplexity", () -> perplexity.getOptions()
                        .getModel()),
                    Map.entry("vertexGemini", () -> vertexGemini.getOptions()
                        .getModel()));

                private final Map<String, Supplier<String>> reasoningEffortSuppliers = Map.ofEntries(
                    Map.entry("anthropic", () -> anthropic.getOptions()
                        .getReasoningEffort()),
                    Map.entry("azureOpenAi", () -> azureOpenAi.getOptions()
                        .getReasoningEffort()),
                    Map.entry("grok", () -> grok.getOptions()
                        .getReasoningEffort()),
                    Map.entry("groq", () -> groq.getOptions()
                        .getReasoningEffort()),
                    Map.entry("nvidia", () -> nvidia.getOptions()
                        .getReasoningEffort()),
                    Map.entry("ollama", () -> ollama.getOptions()
                        .getReasoningEffort()),
                    Map.entry("openAi", () -> openAi.getOptions()
                        .resolveReasoningEffort()),
                    Map.entry("perplexity", () -> perplexity.getOptions()
                        .getReasoningEffort()),
                    Map.entry("vertexGemini", () -> vertexGemini.getOptions()
                        .getReasoningEffort()));

                private final Map<String, Supplier<Double>> temperatureSuppliers = Map.of(
                    "anthropic", () -> anthropic.getOptions()
                        .getTemperature(),
                    "openAi", () -> openAi.getOptions()
                        .getTemperature());

                public String getReasoningEffort(String providerName) {
                    Supplier<String> reasoningEffortSupplier = reasoningEffortSuppliers.get(providerName);

                    return reasoningEffortSupplier == null ? null : reasoningEffortSupplier.get();
                }

                public Double getTemperature(String providerName) {
                    Supplier<Double> temperatureSupplier = temperatureSuppliers.get(providerName);

                    return temperatureSupplier == null ? null : temperatureSupplier.get();
                }

                public String getModel(String providerName) {
                    Supplier<String> modelSupplier = modelSuppliers.get(providerName);

                    return modelSupplier == null ? null : modelSupplier.get();
                }

                public Anthropic getAnthropic() {
                    return anthropic;
                }

                public void setAnthropic(Anthropic anthropic) {
                    this.anthropic = anthropic;
                }

                public AzureOpenAi getAzureOpenAi() {
                    return azureOpenAi;
                }

                public void setAzureOpenAi(AzureOpenAi azureOpenAi) {
                    this.azureOpenAi = azureOpenAi;
                }

                public DeepSeek getDeepSeek() {
                    return deepSeek;
                }

                public void setDeepSeek(DeepSeek deepSeek) {
                    this.deepSeek = deepSeek;
                }

                public Grok getGrok() {
                    return grok;
                }

                public void setGrok(Grok grok) {
                    this.grok = grok;
                }

                public Groq getGroq() {
                    return groq;
                }

                public void setGroq(Groq groq) {
                    this.groq = groq;
                }

                public Mistral getMistral() {
                    return mistral;
                }

                public void setMistral(Mistral mistral) {
                    this.mistral = mistral;
                }

                public Nvidia getNvidia() {
                    return nvidia;
                }

                public void setNvidia(Nvidia nvidia) {
                    this.nvidia = nvidia;
                }

                public Ollama getOllama() {
                    return ollama;
                }

                public void setOllama(Ollama ollama) {
                    this.ollama = ollama;
                }

                public OpenAi getOpenAi() {
                    return openAi;
                }

                public void setOpenAi(OpenAi openAi) {
                    this.openAi = openAi;
                }

                public Perplexity getPerplexity() {
                    return perplexity;
                }

                public void setPerplexity(Perplexity perplexity) {
                    this.perplexity = perplexity;
                }

                public VertexGemini getVertexGemini() {
                    return vertexGemini;
                }

                public void setVertexGemini(VertexGemini vertexGemini) {
                    this.vertexGemini = vertexGemini;
                }

                /**
                 * Anthropic chat model configuration.
                 */
                public static class Anthropic {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * Anthropic chat model options.
                     */
                    public static class Options {

                        /**
                         * AI model name (e.g., claude-3-opus-20240229)
                         */
                        private String model;

                        /**
                         * Reasoning effort for the AI Hub and Copilot chats (OFF, LOW, MEDIUM, HIGH, EXTRA, MAX); unset
                         * turns extended thinking off where the model allows it
                         */
                        private String reasoningEffort;

                        /**
                         * Temperature for response randomness (0.0-1.0)
                         */
                        private Double temperature;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }

                        public String getReasoningEffort() {
                            return reasoningEffort;
                        }

                        public void setReasoningEffort(String reasoningEffort) {
                            this.reasoningEffort = reasoningEffort;
                        }

                        public Double getTemperature() {
                            return temperature;
                        }

                        public void setTemperature(Double temperature) {
                            this.temperature = temperature;
                        }
                    }
                }

                /**
                 * Azure OpenAI chat model configuration.
                 */
                public static class AzureOpenAi {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * Azure OpenAI chat model options.
                     */
                    public static class Options {

                        /**
                         * Chat model name (e.g., gpt-4o)
                         */
                        private String model;

                        /**
                         * Reasoning effort for the AI Hub and Copilot chats (LOW, MEDIUM, HIGH, EXTRA)
                         */
                        private String reasoningEffort;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }

                        public String getReasoningEffort() {
                            return reasoningEffort;
                        }

                        public void setReasoningEffort(String reasoningEffort) {
                            this.reasoningEffort = reasoningEffort;
                        }
                    }
                }

                /**
                 * DeepSeek chat model configuration.
                 */
                public static class DeepSeek {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * DeepSeek chat model options.
                     */
                    public static class Options {

                        /**
                         * Chat model name (e.g., deepseek-chat)
                         */
                        private String model;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }
                    }
                }

                /**
                 * xAI Grok chat model configuration.
                 */
                public static class Grok {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * xAI Grok chat model options.
                     */
                    public static class Options {

                        /**
                         * Chat model name (e.g., grok-4.7)
                         */
                        private String model;

                        /**
                         * Reasoning effort for the AI Hub and Copilot chats (LOW, MEDIUM, HIGH)
                         */
                        private String reasoningEffort;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }

                        public String getReasoningEffort() {
                            return reasoningEffort;
                        }

                        public void setReasoningEffort(String reasoningEffort) {
                            this.reasoningEffort = reasoningEffort;
                        }
                    }
                }

                /**
                 * Groq chat model configuration.
                 */
                public static class Groq {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * Groq chat model options.
                     */
                    public static class Options {

                        /**
                         * Chat model name (e.g., llama-3.3-70b-versatile)
                         */
                        private String model;

                        /**
                         * Reasoning effort for the AI Hub and Copilot chats (LOW, MEDIUM, HIGH)
                         */
                        private String reasoningEffort;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }

                        public String getReasoningEffort() {
                            return reasoningEffort;
                        }

                        public void setReasoningEffort(String reasoningEffort) {
                            this.reasoningEffort = reasoningEffort;
                        }
                    }
                }

                /**
                 * Mistral AI chat model configuration.
                 */
                public static class Mistral {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * Mistral AI chat model options.
                     */
                    public static class Options {

                        /**
                         * Chat model name (e.g., mistral-large-latest)
                         */
                        private String model;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }
                    }
                }

                /**
                 * NVIDIA AI chat model configuration.
                 */
                public static class Nvidia {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * NVIDIA AI chat model options.
                     */
                    public static class Options {

                        /**
                         * Chat model name (e.g., meta/llama-3.1-70b-instruct)
                         */
                        private String model;

                        /**
                         * Reasoning effort for the AI Hub and Copilot chats (LOW, MEDIUM, HIGH)
                         */
                        private String reasoningEffort;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }

                        public String getReasoningEffort() {
                            return reasoningEffort;
                        }

                        public void setReasoningEffort(String reasoningEffort) {
                            this.reasoningEffort = reasoningEffort;
                        }
                    }
                }

                /**
                 * Ollama chat model configuration.
                 */
                public static class Ollama {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * Ollama chat model options.
                     */
                    public static class Options {

                        /**
                         * Chat model name (e.g., llama3.1)
                         */
                        private String model;

                        /**
                         * Reasoning effort for the AI Hub and Copilot chats (OFF, LOW, MEDIUM, HIGH); unset turns
                         * thinking off
                         */
                        private String reasoningEffort;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }

                        public String getReasoningEffort() {
                            return reasoningEffort;
                        }

                        public void setReasoningEffort(String reasoningEffort) {
                            this.reasoningEffort = reasoningEffort;
                        }
                    }
                }

                /**
                 * OpenAI chat model configuration.
                 */
                public static class OpenAi {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * OpenAI chat model options.
                     */
                    public static class Options {

                        public enum Setting {
                            NONE,
                            LOW,
                            MEDIUM,
                            HIGH
                        }

                        /**
                         * Chat model name (e.g., gpt-4, gpt-3.5-turbo)
                         */
                        private String model;

                        /**
                         * Reasoning effort for the AI Hub and Copilot chats (LOW, MEDIUM, HIGH, EXTRA)
                         */
                        private String reasoningEffort;

                        /**
                         * Temperature for response randomness (0.0-2.0)
                         */
                        private Double temperature;

                        private Setting reasoningEffect;

                        private Setting verbosity;

                        public String getModel() {
                            return model;
                        }

                        public Double getTemperature() {
                            return temperature;
                        }

                        @Deprecated
                        @DeprecatedConfigurationProperty(
                            replacement = "bytechef.ai.provider.chat.open-ai.options.reasoning-effort")
                        public Setting getReasoningEffect() {
                            return reasoningEffect;
                        }

                        public Setting getVerbosity() {
                            return verbosity;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }

                        public String getReasoningEffort() {
                            return reasoningEffort;
                        }

                        public void setReasoningEffort(String reasoningEffort) {
                            this.reasoningEffort = reasoningEffort;
                        }

                        public void setTemperature(Double temperature) {
                            this.temperature = temperature;
                        }

                        public void setReasoningEffect(Setting setting) {
                            this.reasoningEffect = setting;
                        }

                        public String resolveReasoningEffort() {
                            if (reasoningEffort != null && !reasoningEffort.isBlank()) {
                                return reasoningEffort;
                            }

                            if (reasoningEffect == null) {
                                return null;
                            }

                            return reasoningEffect == Setting.NONE ? "OFF" : reasoningEffect.name();
                        }

                        public void setVerbosity(Setting setting) {
                            this.verbosity = setting;
                        }
                    }
                }

                /**
                 * Perplexity AI chat model configuration.
                 */
                public static class Perplexity {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * Perplexity AI chat model options.
                     */
                    public static class Options {

                        /**
                         * Chat model name (e.g., sonar)
                         */
                        private String model;

                        /**
                         * Reasoning effort for the AI Hub and Copilot chats (LOW, MEDIUM, HIGH)
                         */
                        private String reasoningEffort;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }

                        public String getReasoningEffort() {
                            return reasoningEffort;
                        }

                        public void setReasoningEffort(String reasoningEffort) {
                            this.reasoningEffort = reasoningEffort;
                        }
                    }
                }

                /**
                 * Google Vertex AI Gemini chat model configuration.
                 */
                public static class VertexGemini {

                    /**
                     * Chat model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * Google Vertex AI Gemini chat model options.
                     */
                    public static class Options {

                        /**
                         * Chat model name (e.g., gemini-1.5-pro)
                         */
                        private String model;

                        /**
                         * Reasoning effort for the AI Hub and Copilot chats (LOW, MEDIUM, HIGH)
                         */
                        private String reasoningEffort;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }

                        public String getReasoningEffort() {
                            return reasoningEffort;
                        }

                        public void setReasoningEffort(String reasoningEffort) {
                            this.reasoningEffort = reasoningEffort;
                        }
                    }
                }
            }

            /**
             * Embedding model configuration grouped by provider.
             */
            public static class Embedding {

                /**
                 * Mistral embedding model configuration
                 */
                private Mistral mistral = new Mistral();

                /**
                 * Ollama embedding model configuration
                 */
                private Ollama ollama = new Ollama();

                /**
                 * OpenAI embedding model configuration
                 */
                private OpenAi openAi = new OpenAi();

                private final Map<String, Supplier<String>> modelSuppliers = Map.of(
                    "mistral", () -> mistral.getOptions()
                        .getModel(),
                    "ollama", () -> ollama.getOptions()
                        .getModel(),
                    "openAi", () -> openAi.getOptions()
                        .getModel());

                public String getModel(String providerName) {
                    Supplier<String> modelSupplier = modelSuppliers.get(providerName);

                    return modelSupplier == null ? null : modelSupplier.get();
                }

                public Mistral getMistral() {
                    return mistral;
                }

                public void setMistral(Mistral mistral) {
                    this.mistral = mistral;
                }

                public Ollama getOllama() {
                    return ollama;
                }

                public void setOllama(Ollama ollama) {
                    this.ollama = ollama;
                }

                public OpenAi getOpenAi() {
                    return openAi;
                }

                public void setOpenAi(OpenAi openAi) {
                    this.openAi = openAi;
                }

                /**
                 * Mistral embedding model configuration.
                 */
                public static class Mistral {

                    /**
                     * Embedding model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * Mistral embedding model options.
                     */
                    public static class Options {

                        /**
                         * Embedding model name (e.g., mistral-embed)
                         */
                        private String model;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }
                    }
                }

                /**
                 * Ollama embedding model configuration.
                 */
                public static class Ollama {

                    /**
                     * Embedding model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * Ollama embedding model options.
                     */
                    public static class Options {

                        /**
                         * Embedding model name (e.g., qwen3-embedding:8b)
                         */
                        private String model;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }
                    }
                }

                /**
                 * OpenAI embedding model configuration.
                 */
                public static class OpenAi {

                    /**
                     * Embedding model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * OpenAI embedding model options.
                     */
                    public static class Options {

                        /**
                         * Embedding model name (e.g., text-embedding-ada-002)
                         */
                        private String model;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }
                    }
                }
            }

            /**
             * Image model configuration grouped by provider.
             */
            public static class Image {

                /**
                 * OpenAI image model configuration
                 */
                private OpenAi openAi = new OpenAi();

                public OpenAi getOpenAi() {
                    return openAi;
                }

                public void setOpenAi(OpenAi openAi) {
                    this.openAi = openAi;
                }

                /**
                 * OpenAI image model configuration.
                 */
                public static class OpenAi {

                    /**
                     * Image model options
                     */
                    private Options options = new Options();

                    public Options getOptions() {
                        return options;
                    }

                    public void setOptions(Options options) {
                        this.options = options;
                    }

                    /**
                     * OpenAI image model options.
                     */
                    public static class Options {

                        /**
                         * Image model name (e.g., dall-e-3)
                         */
                        private String model;

                        public String getModel() {
                            return model;
                        }

                        public void setModel(String model) {
                            this.model = model;
                        }
                    }
                }
            }
        }

        /**
         * Vector store configuration for AI embeddings storage.
         */
        public static class Vectorstore {

            /**
             * Vector store provider type.
             */
            public enum Provider {
                /**
                 * PostgreSQL with pgvector extension
                 */
                PGVECTOR
            }

            /**
             * Vector store provider
             */
            private Provider provider;

            /**
             * PgVector configuration
             */
            private PgVector pgVector = new PgVector();

            public Provider getProvider() {
                return provider;
            }

            public void setProvider(Provider provider) {
                this.provider = provider;
            }

            public PgVector getPgVector() {
                return pgVector;
            }

            public void setPgVector(PgVector pgVector) {
                this.pgVector = pgVector;
            }

            /**
             * PostgreSQL pgvector extension configuration for vector storage.
             */
            public static class PgVector {

                /**
                 * Width of the embedding vectors; must match the embedding model's output dimensions
                 */
                private int dimensions;

                /**
                 * Database password
                 */
                private String password;

                /**
                 * JDBC URL for PostgreSQL database
                 */
                private String url;

                /**
                 * Database username
                 */
                private String username;

                public int getDimensions() {
                    return dimensions;
                }

                public void setDimensions(int dimensions) {
                    this.dimensions = dimensions;
                }

                public String getPassword() {
                    return password;
                }

                public void setPassword(String password) {
                    this.password = password;
                }

                public String getUrl() {
                    return url;
                }

                public void setUrl(String url) {
                    this.url = url;
                }

                public String getUsername() {
                    return username;
                }

                public void setUsername(String username) {
                    this.username = username;
                }
            }
        }
    }

    /**
     * Analytics configuration for usage tracking and metrics.
     */
    public static class Analytics {

        /**
         * Whether analytics features are enabled
         */
        private boolean enabled;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    public static class Approval {

        private SignedToken signedToken = new SignedToken();

        public SignedToken getSignedToken() {
            return signedToken;
        }

        public void setSignedToken(SignedToken signedToken) {
            this.signedToken = signedToken;
        }

        public static class SignedToken {

            private Duration clockSkew;

            private Duration defaultTtl;

            private List<String> previousSecrets = new ArrayList<>();

            private boolean required;

            private String secret;

            public Duration getClockSkew() {
                return clockSkew;
            }

            public Duration getDefaultTtl() {
                return defaultTtl;
            }

            public List<String> getPreviousSecrets() {
                return previousSecrets;
            }

            public String getSecret() {
                return secret;
            }

            public boolean isRequired() {
                return required;
            }

            public void setClockSkew(Duration clockSkew) {
                this.clockSkew = clockSkew;
            }

            public void setDefaultTtl(Duration defaultTtl) {
                this.defaultTtl = defaultTtl;
            }

            public void setPreviousSecrets(List<String> previousSecrets) {
                this.previousSecrets = previousSecrets;
            }

            public void setRequired(boolean required) {
                this.required = required;
            }

            public void setSecret(String secret) {
                this.secret = secret;
            }
        }
    }

    public static class AssetFile {

        private boolean enabled;

        private long maxFileSizeBytes;

        private long maxTextEditBytes;

        private int maxVersionsPerFile;

        private long perWorkspaceTotalBytes;

        private Sharing sharing = new Sharing();

        public long getMaxFileSizeBytes() {
            return maxFileSizeBytes;
        }

        public long getMaxTextEditBytes() {
            return maxTextEditBytes;
        }

        public int getMaxVersionsPerFile() {
            return maxVersionsPerFile;
        }

        public long getPerWorkspaceTotalBytes() {
            return perWorkspaceTotalBytes;
        }

        public Sharing getSharing() {
            return sharing;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public void setMaxFileSizeBytes(long maxFileSizeBytes) {
            this.maxFileSizeBytes = maxFileSizeBytes;
        }

        public void setMaxTextEditBytes(long maxTextEditBytes) {
            this.maxTextEditBytes = maxTextEditBytes;
        }

        public void setMaxVersionsPerFile(int maxVersionsPerFile) {
            this.maxVersionsPerFile = maxVersionsPerFile;
        }

        public void setPerWorkspaceTotalBytes(long perWorkspaceTotalBytes) {
            this.perWorkspaceTotalBytes = perWorkspaceTotalBytes;
        }

        public void setSharing(Sharing sharing) {
            this.sharing = sharing;
        }

        public static class Sharing {

            private boolean publicLinkEnabled;

            public boolean isPublicLinkEnabled() {
                return publicLinkEnabled;
            }

            public void setPublicLinkEnabled(boolean publicLinkEnabled) {
                this.publicLinkEnabled = publicLinkEnabled;
            }
        }
    }

    /**
     * Configuration of the default {@code @Async} executor, which carries mail, notifications and other background
     * work. Workflow task and trigger execution are bounded separately by the worker task properties.
     */
    public static class Async {

        /**
         * Upper bound on concurrent tasks on the default @Async executor. There is no queue: a submitter waits for a
         * permit
         */
        private int concurrencyLimit;

        public int getConcurrencyLimit() {
            return concurrencyLimit;
        }

        public void setConcurrencyLimit(int concurrencyLimit) {
            this.concurrencyLimit = concurrencyLimit;
        }
    }

    public static class Automation {

        private ApprovalTask approvalTask = new ApprovalTask();

        /**
         * Whether Automation is available. Not set means enabled.
         */
        private Boolean enabled;

        private ProjectImport projectImport = new ProjectImport();

        public ApprovalTask getApprovalTask() {
            return approvalTask;
        }

        public boolean isEnabled() {
            return !Boolean.FALSE.equals(enabled);
        }

        public ProjectImport getProjectImport() {
            return projectImport;
        }

        public void setApprovalTask(ApprovalTask approvalTask) {
            this.approvalTask = approvalTask;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public void setProjectImport(ProjectImport projectImport) {
            this.projectImport = projectImport;
        }

        public static class ApprovalTask {

            private Reconciliation reconciliation = new Reconciliation();

            public Reconciliation getReconciliation() {
                return reconciliation;
            }

            public void setReconciliation(Reconciliation reconciliation) {
                this.reconciliation = reconciliation;
            }

            public static class Reconciliation {

                private boolean enabled;

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }
            }
        }

        public static class ProjectImport {

            private int maxEntryCount;

            private DataSize maxEntrySize;

            private DataSize maxTotalSize;

            public int getMaxEntryCount() {
                return maxEntryCount;
            }

            public DataSize getMaxEntrySize() {
                return maxEntrySize;
            }

            public DataSize getMaxTotalSize() {
                return maxTotalSize;
            }

            public void setMaxEntryCount(int maxEntryCount) {
                this.maxEntryCount = maxEntryCount;
            }

            public void setMaxEntrySize(DataSize maxEntrySize) {
                this.maxEntrySize = maxEntrySize;
            }

            public void setMaxTotalSize(DataSize maxTotalSize) {
                this.maxTotalSize = maxTotalSize;
            }
        }
    }

    /**
     * Audit events configuration (EE). Registered here because the {@code bytechef} prefix is bound strictly: a
     * {@code bytechef.audit.*} key set in a property source without a matching field fails application startup.
     */
    public static class Audit {

        /**
         * Minimum interval between two CREDENTIAL_USED events for the same credential (per tenant, credential type,
         * principal, environment, API key and connected user) on each server instance; zero or a negative value records
         * every request
         */
        private Duration credentialUsageInterval;

        /**
         * Whether audit events are recorded; when disabled no audit event is written, while events recorded earlier
         * stay readable and are still purged by the retention job
         */
        private boolean enabled;

        /**
         * Whether principals are masked (e.g. {@code a***@example.com}) when audit events are read through the API
         */
        private boolean maskPrincipals;

        /**
         * Whether passed permission checks on methods that change something and have no event type of their own are
         * recorded as PERMISSION_CHECK events with the result ALLOWED; @Audited methods are recorded under their own
         * event type regardless of this setting, and passed checks on read methods never are
         */
        private boolean recordAllowedPermissionChecks;

        /**
         * Cron expression of the audit retention job, evaluated in the JVM default time zone
         */
        private String retentionCron;

        /**
         * Number of days audit events are kept. Zero or a negative value disables the purge
         */
        private long retentionDays;

        public Duration getCredentialUsageInterval() {
            return credentialUsageInterval;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public boolean isMaskPrincipals() {
            return maskPrincipals;
        }

        public boolean isRecordAllowedPermissionChecks() {
            return recordAllowedPermissionChecks;
        }

        public String getRetentionCron() {
            return retentionCron;
        }

        public long getRetentionDays() {
            return retentionDays;
        }

        public void setCredentialUsageInterval(Duration credentialUsageInterval) {
            this.credentialUsageInterval = credentialUsageInterval;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public void setMaskPrincipals(boolean maskPrincipals) {
            this.maskPrincipals = maskPrincipals;
        }

        public void setRecordAllowedPermissionChecks(boolean recordAllowedPermissionChecks) {
            this.recordAllowedPermissionChecks = recordAllowedPermissionChecks;
        }

        public void setRetentionCron(String retentionCron) {
            this.retentionCron = retentionCron;
        }

        public void setRetentionDays(long retentionDays) {
            this.retentionDays = retentionDays;
        }
    }

    /**
     * Cache provider configuration.
     */
    public static class Cache {

        /**
         * Available cache providers.
         */
        public enum Provider {
            /**
             * Caffeine in-memory cache
             */
            CAFFEINE,
            /**
             * EE only: caches declared as shared are kept in Redis; all other caches stay on Caffeine on each node
             */
            REDIS
        }

        /**
         * Cache provider
         */
        private Provider provider;

        public Provider getProvider() {
            return provider;
        }

        public void setProvider(Provider provider) {
            this.provider = provider;
        }
    }

    /**
     * Command line interface configuration.
     */
    public static class Cli {

        /**
         * Oldest bytechef CLI version the server accepts; older CLIs are refused with an upgrade message
         */
        private String minimumVersion;

        public String getMinimumVersion() {
            return minimumVersion;
        }

        public void setMinimumVersion(String minimumVersion) {
            this.minimumVersion = minimumVersion;
        }
    }

    /**
     * Cloud provider configuration for cloud-specific integrations.
     */
    public static class Cloud {

        /**
         * Supported cloud providers.
         */
        public enum Provider {
            /**
             * Amazon Web Services
             */
            AWS,
            /**
             * No cloud provider
             */
            NONE
        }

        /**
         * AWS configuration
         */
        private Aws aws;

        /**
         * Cloud provider
         */
        private Provider provider;

        public Aws getAws() {
            return aws;
        }

        public Provider getProvider() {
            return provider;
        }

        public void setAws(Aws aws) {
            this.aws = aws;
        }

        public void setProvider(Provider provider) {
            this.provider = provider;
        }

        /**
         * Amazon Web Services configuration.
         */
        public static class Aws {

            /**
             * AWS access key ID
             */
            private String accessKeyId;

            /**
             * AWS region
             */
            private String region;

            /**
             * AWS secret access key
             */
            private String secretAccessKey;

            /**
             * AWS account ID
             */
            private String accountId;

            public String getAccountId() {
                return accountId;
            }

            public void setAccountId(String accountId) {
                this.accountId = accountId;
            }

            public String getAccessKeyId() {
                return accessKeyId;
            }

            public String getRegion() {
                return region;
            }

            public String getSecretAccessKey() {
                return secretAccessKey;
            }

            public void setAccessKeyId(String accessKeyId) {
                this.accessKeyId = accessKeyId;
            }

            public void setRegion(String region) {
                this.region = region;
            }

            public void setSecretAccessKey(String secretAccessKey) {
                this.secretAccessKey = secretAccessKey;
            }
        }
    }

    /**
     * Component registry configuration for managing available components.
     */
    public static class Component {

        /**
         * Bash component configuration
         */
        private Bash bash = new Bash();

        /**
         * Claude Code component configuration
         */
        private ClaudeCode claudeCode = new ClaudeCode();

        /**
         * Custom component configuration
         */
        private CustomComponent customComponent = new CustomComponent();

        /**
         * Filesystem component configuration
         */
        private Filesystem filesystem = new Filesystem();

        /**
         * Configuration of the HTTP client that components call through their context
         */
        private Http http = new Http();

        /**
         * Component registry configuration
         */
        private Registry registry = new Registry();

        public Bash getBash() {
            return bash;
        }

        public ClaudeCode getClaudeCode() {
            return claudeCode;
        }

        public CustomComponent getCustomComponent() {
            return customComponent;
        }

        public Filesystem getFilesystem() {
            return filesystem;
        }

        public Http getHttp() {
            return http;
        }

        public Registry getRegistry() {
            return registry;
        }

        public void setBash(Bash bash) {
            this.bash = bash;
        }

        public void setClaudeCode(ClaudeCode claudeCode) {
            this.claudeCode = claudeCode;
        }

        public void setCustomComponent(CustomComponent customComponent) {
            this.customComponent = customComponent;
        }

        public void setFilesystem(Filesystem filesystem) {
            this.filesystem = filesystem;
        }

        public void setHttp(Http http) {
            this.http = http;
        }

        public void setRegistry(Registry registry) {
            this.registry = registry;
        }

        /**
         * Bash component settings.
         */
        public static class Bash {

            /**
             * Whether the Bash component is registered
             */
            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        /**
         * Claude Code component settings.
         */
        public static class ClaudeCode {

            /**
             * Whether the Claude Code component is registered
             */
            private boolean enabled;

            /**
             * Persistent working directories of the Claude Code runs
             */
            private Workspace workspace = new Workspace();

            public Workspace getWorkspace() {
                return workspace;
            }

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public void setWorkspace(Workspace workspace) {
                this.workspace = workspace;
            }

            /**
             * Claude Code workspace configuration.
             */
            public static class Workspace {

                /**
                 * Base directory under which each workflow gets its own Claude Code working directory
                 */
                private String basedir;
                private Duration cleanupInterval;
                private Duration idleRetention;
                private DataSize maxSize;
                private Duration testRetention;

                public String getBasedir() {
                    return basedir;
                }

                public Duration getCleanupInterval() {
                    return cleanupInterval;
                }

                public Duration getIdleRetention() {
                    return idleRetention;
                }

                public DataSize getMaxSize() {
                    return maxSize;
                }

                public Duration getTestRetention() {
                    return testRetention;
                }

                public void setBasedir(String basedir) {
                    this.basedir = basedir;
                }

                public void setCleanupInterval(Duration cleanupInterval) {
                    this.cleanupInterval = cleanupInterval;
                }

                public void setIdleRetention(Duration idleRetention) {
                    this.idleRetention = idleRetention;
                }

                public void setMaxSize(DataSize maxSize) {
                    this.maxSize = maxSize;
                }

                public void setTestRetention(Duration testRetention) {
                    this.testRetention = testRetention;
                }
            }
        }

        /**
         * Custom component settings.
         */
        public static class CustomComponent {

            private Java java = new Java();

            public Java getJava() {
                return java;
            }

            public void setJava(Java java) {
                this.java = java;
            }

            /**
             * Java custom component settings.
             */
            public static class Java {

                /**
                 * Whether Java (jar) custom components are enabled. When disabled, Java custom component upload
                 * requests are rejected and stored Java custom components are not loaded, while other languages keep
                 * working.
                 */
                private boolean enabled;

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }
            }
        }

        /**
         * Filesystem component settings.
         */
        public static class Filesystem {

            /**
             * Whether the Filesystem component is registered
             */
            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        /**
         * Settings of the HTTP client that components call through their context.
         */
        public static class Http {

            /**
             * Hosts that component HTTP requests may reach even though they resolve to a private or loopback address,
             * given as names, wildcards or ranges. When empty, every private address is refused.
             */
            private List<String> allowedPrivateHosts = List.of();

            public List<String> getAllowedPrivateHosts() {
                return allowedPrivateHosts;
            }

            public void setAllowedPrivateHosts(List<String> allowedPrivateHosts) {
                this.allowedPrivateHosts = allowedPrivateHosts == null ? List.of() : List.copyOf(allowedPrivateHosts);
            }
        }

        /**
         * Component registry settings.
         */
        public static class Registry {

            /**
             * List of component names to exclude from registration
             */
            private List<String> exclude;

            public List<String> getExclude() {
                return exclude;
            }

            public void setExclude(List<String> exclude) {
                this.exclude = exclude;
            }
        }
    }

    /**
     * Workflow coordinator configuration for orchestrating workflow execution.
     */
    public static class Coordinator {

        /**
         * Whether coordinator is enabled
         */
        private boolean enabled;

        /**
         * Task coordination configuration
         */
        private Task task = new Task();

        /**
         * Trigger coordination configuration
         */
        private Trigger trigger = new Trigger();

        public boolean isEnabled() {
            return enabled;
        }

        public Task getTask() {
            return task;
        }

        public Trigger getTrigger() {
            return trigger;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public void setTask(Task task) {
            this.task = task;
        }

        public void setTrigger(Trigger trigger) {
            this.trigger = trigger;
        }

        /**
         * Task coordination configuration for workflow tasks.
         */
        public static class Task {

            /**
             * Event subscription configuration
             */
            private Subscriptions subscriptions = new Subscriptions();

            public Subscriptions getSubscriptions() {
                return subscriptions;
            }

            public void setSubscriptions(Subscriptions subscriptions) {
                this.subscriptions = subscriptions;
            }

            /**
             * Event subscription configuration for task events.
             */
            public static class Subscriptions {

                /**
                 * Number of subscribers for application events
                 */
                private int applicationEvents;

                /**
                 * Number of subscribers for resume job events
                 */
                private int resumeJobEvents;

                /**
                 * Number of subscribers for start job events
                 */
                private int startJobEvents;

                /**
                 * Number of subscribers for stop job events
                 */
                private int stopJobEvents;

                /**
                 * Number of subscribers for task execution complete events
                 */
                private int taskExecutionCompleteEvents;

                /**
                 * Number of subscribers for task execution error events
                 */
                private int taskExecutionErrorEvents;

                public int getApplicationEvents() {
                    return applicationEvents;
                }

                public int getResumeJobEvents() {
                    return resumeJobEvents;
                }

                public int getStartJobEvents() {
                    return startJobEvents;
                }

                public int getStopJobEvents() {
                    return stopJobEvents;
                }

                public int getTaskExecutionCompleteEvents() {
                    return taskExecutionCompleteEvents;
                }

                public int getTaskExecutionErrorEvents() {
                    return taskExecutionErrorEvents;
                }

                public void setApplicationEvents(int applicationEvents) {
                    this.applicationEvents = applicationEvents;
                }

                public void setResumeJobEvents(int resumeJobEvents) {
                    this.resumeJobEvents = resumeJobEvents;
                }

                public void setStartJobEvents(int startJobEvents) {
                    this.startJobEvents = startJobEvents;
                }

                public void setStopJobEvents(int stopJobEvents) {
                    this.stopJobEvents = stopJobEvents;
                }

                public void setTaskExecutionCompleteEvents(int taskExecutionCompleteEvents) {
                    this.taskExecutionCompleteEvents = taskExecutionCompleteEvents;
                }

                public void setTaskExecutionErrorEvents(int taskExecutionErrorEvents) {
                    this.taskExecutionErrorEvents = taskExecutionErrorEvents;
                }
            }
        }

        /**
         * Trigger coordination configuration for workflow triggers.
         */
        public static class Trigger {

            /**
             * Polling configuration for trigger checks
             */
            private Polling polling = new Polling();

            /**
             * Event subscription configuration
             */
            private Subscriptions subscriptions = new Subscriptions();

            public Polling getPolling() {
                return polling;
            }

            public void setPolling(Polling polling) {
                this.polling = polling;
            }

            public Subscriptions getSubscriptions() {
                return subscriptions;
            }

            public void setSubscriptions(Subscriptions subscriptions) {
                this.subscriptions = subscriptions;
            }

            /**
             * Polling configuration for periodic trigger checks.
             */
            public static class Polling {

                /**
                 * Check period in seconds
                 */
                private int checkPeriod;

                public int getCheckPeriod() {
                    return checkPeriod;
                }

                public void setCheckPeriod(int checkPeriod) {
                    this.checkPeriod = checkPeriod;
                }
            }

            /**
             * Event subscription configuration for trigger events.
             */
            public static class Subscriptions {

                /**
                 * Number of subscribers for application events
                 */
                private int applicationEvents;

                /**
                 * Number of subscribers for trigger execution complete events
                 */
                private int triggerExecutionCompleteEvents;

                /**
                 * Number of subscribers for trigger execution error events
                 */
                private int triggerExecutionErrorEvents;

                /**
                 * Number of subscribers for trigger listener events
                 */
                private int triggerListenerEvents;

                /**
                 * Number of subscribers for trigger poll events
                 */
                private int triggerPollEvents;

                /**
                 * Number of subscribers for trigger webhook events
                 */
                private int triggerWebhookEvents;

                public int getApplicationEvents() {
                    return applicationEvents;
                }

                public int getTriggerExecutionCompleteEvents() {
                    return triggerExecutionCompleteEvents;
                }

                public int getTriggerExecutionErrorEvents() {
                    return triggerExecutionErrorEvents;
                }

                public int getTriggerListenerEvents() {
                    return triggerListenerEvents;
                }

                public int getTriggerPollEvents() {
                    return triggerPollEvents;
                }

                public int getTriggerWebhookEvents() {
                    return triggerWebhookEvents;
                }

                public void setApplicationEvents(int applicationEvents) {
                    this.applicationEvents = applicationEvents;
                }

                public void setTriggerExecutionCompleteEvents(int triggerExecutionCompleteEvents) {
                    this.triggerExecutionCompleteEvents = triggerExecutionCompleteEvents;
                }

                public void setTriggerExecutionErrorEvents(int triggerExecutionErrorEvents) {
                    this.triggerExecutionErrorEvents = triggerExecutionErrorEvents;
                }

                public void setTriggerListenerEvents(int triggerListenerEvents) {
                    this.triggerListenerEvents = triggerListenerEvents;
                }

                public void setTriggerPollEvents(int triggerPollEvents) {
                    this.triggerPollEvents = triggerPollEvents;
                }

                public void setTriggerWebhookEvents(int triggerWebhookEvents) {
                    this.triggerWebhookEvents = triggerWebhookEvents;
                }
            }
        }
    }

    /**
     * Database datasource configuration for the main application database.
     */
    public static class Datasource {

        /**
         * Maximum JDBC connections in the pool, shared by Quartz's job-store threads, workflow task execution and
         * request threads
         */
        private int maximumPoolSize;

        /**
         * Database password
         */
        private String password;

        /**
         * JDBC URL for database connection
         */
        private String url;

        /**
         * Database username
         */
        private String username;

        public int getMaximumPoolSize() {
            return maximumPoolSize;
        }

        public String getPassword() {
            return password;
        }

        public String getUrl() {
            return url;
        }

        public String getUsername() {
            return username;
        }

        public void setMaximumPoolSize(int maximumPoolSize) {
            this.maximumPoolSize = maximumPoolSize;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public void setUsername(String username) {
            this.username = username;
        }
    }

    /**
     * Data storage provider configuration for structured data persistence.
     */
    public static class DataStorage {

        /**
         * Available data storage providers.
         */
        public enum Provider {
            /**
             * AWS-based storage
             */
            AWS,
            /**
             * Filesystem-based storage
             */
            FILESYSTEM,
            /**
             * JDBC database storage
             */
            JDBC
        }

        /**
         * Data storage provider
         */
        private Provider provider;

        public Provider getProvider() {
            return provider;
        }

        public void setProvider(Provider provider) {
            this.provider = provider;
        }
    }

    /**
     * Data table storage configuration.
     */
    public static class DataTable {

        private File file = new File();

        /**
         * Maximum total size in bytes of all data tables in a tenant. 0 means unlimited. Default 50 MB.
         */
        private long maxSizeBytes;

        public File getFile() {
            return file;
        }

        public long getMaxSizeBytes() {
            return maxSizeBytes;
        }

        public void setFile(File file) {
            this.file = file;
        }

        public void setMaxSizeBytes(long maxSizeBytes) {
            this.maxSizeBytes = maxSizeBytes;
        }

        public static class File {

            private String cleanupCron;

            private long maxSizeBytes;

            private long maxTotalSizeBytes;

            private int removalConcurrencyLimit;

            public String getCleanupCron() {
                return cleanupCron;
            }

            public long getMaxSizeBytes() {
                return maxSizeBytes;
            }

            public long getMaxTotalSizeBytes() {
                return maxTotalSizeBytes;
            }

            public int getRemovalConcurrencyLimit() {
                return removalConcurrencyLimit;
            }

            public void setCleanupCron(String cleanupCron) {
                this.cleanupCron = cleanupCron;
            }

            public void setMaxSizeBytes(long maxSizeBytes) {
                this.maxSizeBytes = maxSizeBytes;
            }

            public void setMaxTotalSizeBytes(long maxTotalSizeBytes) {
                this.maxTotalSizeBytes = maxTotalSizeBytes;
            }

            public void setRemovalConcurrencyLimit(int removalConcurrencyLimit) {
                this.removalConcurrencyLimit = removalConcurrencyLimit;
            }
        }
    }

    /**
     * Service discovery configuration for microservices architecture.
     */
    public static class DiscoveryService {

        /**
         * Available service discovery providers.
         */
        public enum Provider {
            /**
             * Redis-based service discovery
             */
            REDIS
        }

        /**
         * Service discovery provider
         */
        private Provider provider;

        public Provider getProvider() {
            return provider;
        }

        public void setProvider(Provider provider) {
            this.provider = provider;
        }
    }

    public static class Embedded {

        private List<String> allowedParentOrigins = List.of();

        /**
         * Firing of App Events
         */
        private AppEvent appEvent = new AppEvent();
        private Pages pages = new Pages();

        /**
         * Workflows an AI agent builds for a connected user
         */
        private ConnectedUserWorkflow connectedUserWorkflow = new ConnectedUserWorkflow();

        /**
         * Whether Embedded is available. Not set means enabled.
         */
        private Boolean enabled;

        /**
         * Delivery of connected user trigger subscription events to the developer's webhook endpoint
         */
        private TriggerSubscription triggerSubscription = new TriggerSubscription();

        public List<String> getAllowedParentOrigins() {
            return allowedParentOrigins;
        }

        public AppEvent getAppEvent() {
            return appEvent;
        }

        public ConnectedUserWorkflow getConnectedUserWorkflow() {
            return connectedUserWorkflow;
        }

        public Pages getPages() {
            return pages;
        }

        public TriggerSubscription getTriggerSubscription() {
            return triggerSubscription;
        }

        public boolean isEnabled() {
            return !Boolean.FALSE.equals(enabled);
        }

        public void setAllowedParentOrigins(List<String> allowedParentOrigins) {
            this.allowedParentOrigins = allowedParentOrigins;
        }

        public void setAppEvent(AppEvent appEvent) {
            this.appEvent = appEvent;
        }

        public void setConnectedUserWorkflow(ConnectedUserWorkflow connectedUserWorkflow) {
            this.connectedUserWorkflow = connectedUserWorkflow;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public void setPages(Pages pages) {
            this.pages = pages;
        }

        public void setTriggerSubscription(TriggerSubscription triggerSubscription) {
            this.triggerSubscription = triggerSubscription;
        }

        public static class AppEvent {

            /**
             * How long a fired App Event's Idempotency-Key is remembered after its last use
             */
            @DurationUnit(ChronoUnit.HOURS)
            private Duration idempotencyKeyRetention;

            public Duration getIdempotencyKeyRetention() {
                return idempotencyKeyRetention;
            }

            public void setIdempotencyKeyRetention(Duration idempotencyKeyRetention) {
                this.idempotencyKeyRetention = idempotencyKeyRetention;
            }
        }

        public static class ConnectedUserWorkflow {

            /**
             * How long a confirmation token from a workflow summary or the enable and delete tools stays valid
             */
            private Duration confirmationTtl;

            /**
             * Active agent-built workflows a connected user may have
             */
            private int maxActiveWorkflowsPerUser;

            /**
             * Agent-built workflows that may be generated at the same time
             */
            private int maxConcurrentGenerations;

            /**
             * Workflow builds and changes a connected user may start per UTC day, failed ones included, 0 for no limit
             */
            private int maxGenerationsPerUserPerDay;

            public Duration getConfirmationTtl() {
                return confirmationTtl;
            }

            public int getMaxActiveWorkflowsPerUser() {
                return maxActiveWorkflowsPerUser;
            }

            public int getMaxConcurrentGenerations() {
                return maxConcurrentGenerations;
            }

            public int getMaxGenerationsPerUserPerDay() {
                return maxGenerationsPerUserPerDay;
            }

            public void setConfirmationTtl(Duration confirmationTtl) {
                this.confirmationTtl = confirmationTtl;
            }

            public void setMaxActiveWorkflowsPerUser(int maxActiveWorkflowsPerUser) {
                this.maxActiveWorkflowsPerUser = maxActiveWorkflowsPerUser;
            }

            public void setMaxConcurrentGenerations(int maxConcurrentGenerations) {
                this.maxConcurrentGenerations = maxConcurrentGenerations;
            }

            public void setMaxGenerationsPerUserPerDay(int maxGenerationsPerUserPerDay) {
                this.maxGenerationsPerUserPerDay = maxGenerationsPerUserPerDay;
            }
        }

        public static class Pages {

            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        public static class TriggerSubscription {

            private Delivery delivery = new Delivery();

            /**
             * Trigger subscriptions a connected user may have, 0 for no limit
             */
            private int maxPerConnectedUser;

            /**
             * How long a request that registers the trigger of a subscription holds its registration lease
             */
            private Duration registrationLease;

            public Delivery getDelivery() {
                return delivery;
            }

            public int getMaxPerConnectedUser() {
                return maxPerConnectedUser;
            }

            public Duration getRegistrationLease() {
                return registrationLease;
            }

            public void setDelivery(Delivery delivery) {
                this.delivery = delivery;
            }

            public void setMaxPerConnectedUser(int maxPerConnectedUser) {
                this.maxPerConnectedUser = maxPerConnectedUser;
            }

            public void setRegistrationLease(Duration registrationLease) {
                this.registrationLease = registrationLease;
            }

            public static class Delivery {

                private Retry retry = new Retry();

                public Retry getRetry() {
                    return retry;
                }

                public void setRetry(Retry retry) {
                    this.retry = retry;
                }

                public static class Retry {

                    /**
                     * Delay before the first retry of a failed event delivery
                     */
                    private Duration initialInterval;

                    /**
                     * Retries of a failed event delivery after the first attempt
                     */
                    private int maxRetries;

                    /**
                     * Factor the delay grows by after each retry
                     */
                    private double multiplier;

                    public Duration getInitialInterval() {
                        return initialInterval;
                    }

                    public int getMaxRetries() {
                        return maxRetries;
                    }

                    public double getMultiplier() {
                        return multiplier;
                    }

                    public void setInitialInterval(Duration initialInterval) {
                        this.initialInterval = initialInterval;
                    }

                    public void setMaxRetries(int maxRetries) {
                        this.maxRetries = maxRetries;
                    }

                    public void setMultiplier(double multiplier) {
                        this.multiplier = multiplier;
                    }
                }
            }
        }
    }

    /**
     * File storage configuration for storing files and attachments.
     */
    public static class FileStorage {

        /**
         * Available file storage providers.
         */
        public enum Provider {
            /**
             * AWS S3 storage
             */
            AWS,
            /**
             * Local filesystem storage
             */
            FILESYSTEM,
            /**
             * JDBC database storage
             */
            JDBC
        }

        /**
         * AWS S3 configuration
         */
        private Aws aws = new Aws();

        /**
         * Filesystem storage configuration
         */
        private Filesystem filesystem = new Filesystem();

        /**
         * File storage provider
         */
        private Provider provider;

        public Aws getAws() {
            return aws;
        }

        public Filesystem getFilesystem() {
            return filesystem;
        }

        public Provider getProvider() {
            return provider;
        }

        public void setAws(Aws aws) {
            this.aws = aws;
        }

        public void setFilesystem(Filesystem filesystem) {
            this.filesystem = filesystem;
        }

        public void setProvider(Provider provider) {
            this.provider = provider;
        }

        /**
         * AWS S3 configuration for file storage.
         */
        public static class Aws {

            /**
             * S3 bucket name
             */
            private String bucket;

            public String getBucket() {
                return bucket;
            }

            public void setBucket(String bucket) {
                this.bucket = bucket;
            }
        }

        /**
         * Local filesystem configuration for file storage.
         */
        public static class Filesystem {

            /**
             * Base directory for file storage
             */
            private String basedir;

            public String getBasedir() {
                return basedir;
            }

            public void setBasedir(String basedir) {
                this.basedir = basedir;
            }
        }
    }

    /**
     * Encryption configuration for sensitive data protection.
     */
    public static class Encryption {

        /**
         * Available encryption key providers.
         */
        public enum Provider {
            /**
             * Filesystem-based key storage
             */
            FILESYSTEM,
            /**
             * Property-based key storage
             */
            PROPERTY;
        }

        /**
         * Encryption provider
         */
        private Provider provider;

        /**
         * Property-based encryption configuration
         */
        private Property property = new Property();

        public Provider getProvider() {
            return provider;
        }

        public Property getProperty() {
            return property;
        }

        public void setProvider(Provider provider) {
            this.provider = provider;
        }

        public void setProperty(Property property) {
            this.property = property;
        }

        /**
         * Property-based encryption key configuration.
         */
        public static class Property {

            /**
             * Encryption key
             */
            private String key;

            public String getKey() {
                return key;
            }

            public void setKey(String key) {
                this.key = key;
            }
        }
    }

    /**
     * External invocation log configuration.
     */
    public static class ExternalInvocationLog {

        /**
         * Number of days external invocation log records are kept
         */
        private long retentionDays;

        public long getRetentionDays() {
            return retentionDays;
        }

        public void setRetentionDays(long retentionDays) {
            this.retentionDays = retentionDays;
        }
    }

    /**
     * Help hub configuration for in-application help features.
     */
    public static class HelpHub {

        /**
         * Whether help hub is enabled
         */
        private boolean enabled;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    /**
     * Kafka connection configuration.
     */
    public static class Kafka {

        /**
         * Comma-separated list of Kafka bootstrap servers (host:port)
         */
        private String bootstrapServers;

        /**
         * Kafka consumer configuration
         */
        private Consumer consumer = new Consumer();

        public String getBootstrapServers() {
            return bootstrapServers;
        }

        public Consumer getConsumer() {
            return consumer;
        }

        public void setBootstrapServers(String bootstrapServers) {
            this.bootstrapServers = bootstrapServers;
        }

        public void setConsumer(Consumer consumer) {
            this.consumer = consumer;
        }

        /**
         * Kafka consumer configuration.
         */
        public static class Consumer {

            /**
             * Consumer group identifier
             */
            private String groupId;

            public String getGroupId() {
                return groupId;
            }

            public void setGroupId(String groupId) {
                this.groupId = groupId;
            }
        }
    }

    /**
     * Email configuration for sending notifications and alerts.
     */
    public static class Mail {

        /**
         * Whether SMTP authentication is required
         */
        private boolean auth;

        /**
         * Whether to enable debug logging for mail
         */
        private boolean debug;

        /**
         * Minimum time between two job failed emails of the same notification and workflow. Zero sends an email for
         * every failure.
         */
        private Duration failureNotificationThrottleWindow;

        /**
         * Email address to use as sender
         */
        private String from;

        /**
         * SMTP server hostname
         */
        private String host;

        /**
         * Base URL for email links
         */
        private String baseUrl;

        /**
         * SMTP server password
         */
        private String password;

        /**
         * Email protocol (e.g., smtp, smtps)
         */
        private String protocol;

        /**
         * SMTP server port
         */
        private int port;

        /**
         * STARTTLS configuration
         */
        private Starttls starttls = new Starttls();

        /**
         * SSL configuration
         */
        private Ssl ssl = new Ssl();

        /**
         * SMTP server username
         */
        private String username;

        public boolean isAuth() {
            return auth;
        }

        public void setAuth(boolean auth) {
            this.auth = auth;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public boolean isDebug() {
            return debug;
        }

        public void setDebug(boolean debug) {
            this.debug = debug;
        }

        public Duration getFailureNotificationThrottleWindow() {
            return failureNotificationThrottleWindow;
        }

        public void setFailureNotificationThrottleWindow(Duration failureNotificationThrottleWindow) {
            this.failureNotificationThrottleWindow = failureNotificationThrottleWindow;
        }

        public String getFrom() {
            return from;
        }

        public void setFrom(String from) {
            this.from = from;
        }

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public String getProtocol() {
            return protocol;
        }

        public void setProtocol(String protocol) {
            this.protocol = protocol;
        }

        public Ssl getSsl() {
            return ssl;
        }

        public void setSsl(Ssl ssl) {
            this.ssl = ssl;
        }

        public Starttls getStarttls() {
            return starttls;
        }

        public void setStarttls(Starttls starttls) {
            this.starttls = starttls;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        /**
         * SSL configuration for email.
         */
        public static class Ssl {

            /**
             * Whether SSL is enabled
             */
            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        /**
         * STARTTLS configuration for email.
         */
        public static class Starttls {

            /**
             * Whether STARTTLS is enabled
             */
            private boolean enable;

            /**
             * Whether STARTTLS is required
             */
            private boolean required;

            public boolean isEnable() {
                return enable;
            }

            public void setEnable(boolean enable) {
                this.enable = enable;
            }

            public boolean isRequired() {
                return required;
            }

            public void setRequired(boolean required) {
                this.required = required;
            }
        }
    }

    /**
     * MCP server catalog configuration for the known MCP servers offered by the MCP Client connection.
     */
    public static class McpServerCatalog {

        /**
         * Whether the catalog of known MCP servers is loaded from the GitHub proxy
         */
        private boolean enabled;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    /**
     * Message broker configuration for asynchronous messaging.
     */
    public static class MessageBroker {

        /**
         * Available message broker providers.
         */
        public enum Provider {
            /**
             * AMQP (e.g., RabbitMQ)
             */
            AMQP,
            /**
             * AWS SQS
             */
            AWS,
            /**
             * JMS
             */
            JMS,
            /**
             * Apache Kafka
             */
            KAFKA,
            /**
             * In-memory message broker
             */
            MEMORY,
            /**
             * Redis-based message broker
             */
            REDIS
        }

        /**
         * AWS message broker configuration
         */
        private Aws aws = new Aws();

        /**
         * Message broker provider
         */
        private Provider provider;

        public Aws getAws() {
            return aws;
        }

        public void setAws(Aws aws) {
            this.aws = aws;
        }

        public Provider getProvider() {
            return provider;
        }

        public void setProvider(Provider provider) {
            this.provider = provider;
        }

        /**
         * AWS message broker configuration.
         */
        public static class Aws {

            /**
             * Available transports for CONTROL routes.
             */
            public enum ControlProvider {
                /**
                 * Redis pub/sub broadcast, required when running more than one node
                 */
                REDIS,
                /**
                 * One shared SQS queue, correct for a single node only
                 */
                SQS
            }

            /**
             * Transport for CONTROL routes, which must reach every node
             */
            private ControlProvider controlProvider;

            public ControlProvider getControlProvider() {
                return controlProvider;
            }

            public void setControlProvider(ControlProvider controlProvider) {
                this.controlProvider = controlProvider;
            }
        }
    }

    /**
     * OAuth2 configuration for third-party authentication.
     */
    public static class Oauth2 {

        /**
         * Built-in OAuth2 authorization server configuration.
         */
        private AuthorizationServer authorizationServer = new AuthorizationServer();

        private ClientMetadataDocument clientMetadataDocument = new ClientMetadataDocument();

        /**
         * Predefined OAuth2 applications mapped by component name
         */
        private Map<String, OAuth2App> predefinedApps = new HashMap<>();

        /**
         * OAuth2 redirect URI
         */
        private String redirectUri;

        private Discovery discovery = new Discovery();

        private ResourceServer resourceServer = new ResourceServer();

        public AuthorizationServer getAuthorizationServer() {
            return authorizationServer;
        }

        public ClientMetadataDocument getClientMetadataDocument() {
            return clientMetadataDocument;
        }

        public Discovery getDiscovery() {
            return discovery;
        }

        public Map<String, OAuth2App> getPredefinedApps() {
            return predefinedApps;
        }

        public String getRedirectUri() {
            return redirectUri;
        }

        public ResourceServer getResourceServer() {
            return resourceServer;
        }

        public void setAuthorizationServer(AuthorizationServer authorizationServer) {
            this.authorizationServer = authorizationServer;
        }

        public void setClientMetadataDocument(ClientMetadataDocument clientMetadataDocument) {
            this.clientMetadataDocument = clientMetadataDocument;
        }

        public void setDiscovery(Discovery discovery) {
            this.discovery = discovery;
        }

        public void setResourceServer(ResourceServer resourceServer) {
            this.resourceServer = resourceServer;
        }

        public void setPredefinedApps(Map<String, OAuth2App> predefinedApps) {
            this.predefinedApps = predefinedApps;
        }

        public void setRedirectUri(String redirectUri) {
            this.redirectUri = redirectUri;
        }

        /**
         * Built-in OAuth2 authorization server configuration. When disabled, the authorization server endpoints are not
         * exposed.
         */
        public static class AuthorizationServer {

            /**
             * Whether the built-in OAuth2 authorization server is enabled.
             */
            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        /**
         * The OAuth client metadata document that MCP Client connections use as their client id with authorization
         * servers that support client ID metadata documents and have no registration endpoint.
         */
        public static class ClientMetadataDocument {

            /**
             * When MCP Client sign-in may use the document: auto when the public URL and the redirect URI resolve to
             * public addresses, enabled whenever both are https, disabled never.
             */
            private Mode mode;

            public Mode getMode() {
                return mode;
            }

            public void setMode(Mode mode) {
                this.mode = mode;
            }

            public enum Mode {
                AUTO, DISABLED, ENABLED
            }
        }

        public static class Discovery {

            /**
             * Hosts that MCP Client OAuth2 discovery, registration, token and refresh requests may use even when they
             * resolve to a private or loopback address or use http, given as names, wildcards or ranges
             */
            private List<String> allowedPrivateHosts = List.of();

            /**
             * Former name of allowedPrivateHosts, still accepted; its hosts are added to that list
             */
            private List<String> allowedHosts = List.of();

            public List<String> getAllowedPrivateHosts() {
                return Stream.concat(allowedPrivateHosts.stream(), allowedHosts.stream())
                    .distinct()
                    .toList();
            }

            @Deprecated
            public void setAllowedHosts(List<String> allowedHosts) {
                this.allowedHosts = allowedHosts == null ? List.of() : List.copyOf(allowedHosts);
            }

            public void setAllowedPrivateHosts(List<String> allowedPrivateHosts) {
                this.allowedPrivateHosts = allowedPrivateHosts == null ? List.of() : List.copyOf(allowedPrivateHosts);
            }
        }

        public static class ResourceServer {

            private List<Issuer> issuers = new ArrayList<>();

            public List<Issuer> getIssuers() {
                return issuers;
            }

            public void setIssuers(List<Issuer> issuers) {
                this.issuers = issuers;
            }

            public Optional<Issuer> findIssuer(String uri) {
                return issuers.stream()
                    .filter(issuer -> uri.equals(issuer.getUri()))
                    .findFirst();
            }

            public static class Issuer {

                private String uri;

                private String tenantClaim;

                private String authoritiesClaim;

                private List<String> authorities = new ArrayList<>();

                private boolean self;

                private String audience;

                public String getUri() {
                    return uri;
                }

                public String getTenantClaim() {
                    return tenantClaim;
                }

                public String getAuthoritiesClaim() {
                    return authoritiesClaim;
                }

                public List<String> getAuthorities() {
                    return authorities;
                }

                public boolean isSelf() {
                    return self;
                }

                public String getAudience() {
                    return audience;
                }

                public void setUri(String uri) {
                    this.uri = uri;
                }

                public void setTenantClaim(String tenantClaim) {
                    this.tenantClaim = tenantClaim;
                }

                public void setAuthoritiesClaim(String authoritiesClaim) {
                    this.authoritiesClaim = authoritiesClaim;
                }

                public void setAuthorities(List<String> authorities) {
                    this.authorities = authorities;
                }

                public void setSelf(boolean self) {
                    this.self = self;
                }

                public void setAudience(String audience) {
                    this.audience = audience;
                }
            }
        }

        /**
         * OAuth2 application credentials.
         */
        public static class OAuth2App {

            /**
             * OAuth2 client ID
             */
            private String clientId;

            /**
             * OAuth2 client secret
             */
            private String clientSecret;

            public String getClientId() {
                return clientId;
            }

            public void setClientId(String clientId) {
                this.clientId = clientId;
            }

            public String getClientSecret() {
                return clientSecret;
            }

            public void setClientSecret(String clientSecret) {
                this.clientSecret = clientSecret;
            }
        }
    }

    /**
     * RabbitMQ connection configuration.
     */
    public static class Rabbitmq {

        /**
         * RabbitMQ server hostname
         */
        private String host;

        /**
         * RabbitMQ server password
         */
        private String password;

        /**
         * RabbitMQ server port
         */
        private int port;

        /**
         * RabbitMQ server username
         */
        private String username;

        public String getHost() {
            return host;
        }

        public String getPassword() {
            return password;
        }

        public int getPort() {
            return port;
        }

        public String getUsername() {
            return username;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public void setUsername(String username) {
            this.username = username;
        }
    }

    /**
     * Redis connection configuration.
     */
    public static class Redis {

        /**
         * Redis database index
         */
        private int database;

        /**
         * Redis server hostname
         */
        private String host;

        /**
         * Redis server password
         */
        private String password;

        /**
         * Redis server port
         */
        private int port;

        /**
         * Connection timeout in milliseconds
         */
        private long timeout;

        public int getDatabase() {
            return database;
        }

        public String getHost() {
            return host;
        }

        public String getPassword() {
            return password;
        }

        public int getPort() {
            return port;
        }

        public long getTimeout() {
            return timeout;
        }

        public void setDatabase(int database) {
            this.database = database;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public void setTimeout(long timeout) {
            this.timeout = timeout;
        }
    }

    public static class Remote {

        private Grpc grpc = new Grpc();

        public Grpc getGrpc() {
            return grpc;
        }

        public void setGrpc(Grpc grpc) {
            this.grpc = grpc;
        }

        public static class Grpc {

            private Duration deadline;

            private Duration executionDeadline;

            private DataSize maxInboundMessageSize;

            private boolean plaintext;

            private String serviceToken;

            private Map<String, String> targets;

            public Duration getDeadline() {
                return deadline;
            }

            public Duration getExecutionDeadline() {
                return executionDeadline;
            }

            public DataSize getMaxInboundMessageSize() {
                return maxInboundMessageSize;
            }

            public String getServiceToken() {
                return serviceToken;
            }

            public Map<String, String> getTargets() {
                return targets;
            }

            public boolean isPlaintext() {
                return plaintext;
            }

            public void setDeadline(Duration deadline) {
                this.deadline = deadline;
            }

            public void setExecutionDeadline(Duration executionDeadline) {
                this.executionDeadline = executionDeadline;
            }

            public void setMaxInboundMessageSize(DataSize maxInboundMessageSize) {
                this.maxInboundMessageSize = maxInboundMessageSize;
            }

            public void setPlaintext(boolean plaintext) {
                this.plaintext = plaintext;
            }

            public void setServiceToken(String serviceToken) {
                this.serviceToken = serviceToken;
            }

            public void setTargets(Map<String, String> targets) {
                this.targets = targets;
            }
        }
    }

    /**
     * Static resources configuration.
     */
    public static class Resources {

        /**
         * Web resources path
         */
        private String web;

        public String getWeb() {
            return web;
        }

        public void setWeb(String web) {
            this.web = web;
        }
    }

    /**
     * Script execution configuration.
     */
    public static class Script {

        private Sandbox sandbox = new Sandbox();

        private Trusted trusted = new Trusted();

        private boolean injectConnections;

        private RunnerLimits runnerLimits = new RunnerLimits();

        private Map<String, Runner> runners = new HashMap<>();

        public Runner findRunner(String type) {
            if (runners == null) {
                return null;
            }

            String canonicalType = toCanonicalName(type);

            Runner configuredRunner = null;
            Runner environmentRunner = null;

            for (Map.Entry<String, Runner> entry : runners.entrySet()) {
                String key = entry.getKey();

                if (!canonicalType.equals(toCanonicalName(key))) {
                    continue;
                }

                if (key.equals(canonicalType)) {
                    environmentRunner = entry.getValue();
                } else {
                    configuredRunner = entry.getValue();
                }
            }

            if (configuredRunner == null || environmentRunner == null) {
                return environmentRunner == null ? configuredRunner : environmentRunner;
            }

            return Runner.merge(configuredRunner, environmentRunner);
        }

        public RunnerLimits getRunnerLimits() {
            return runnerLimits;
        }

        public Map<String, Runner> getRunners() {
            return runners;
        }

        public Sandbox getSandbox() {
            return sandbox;
        }

        public Trusted getTrusted() {
            return trusted;
        }

        public boolean isInjectConnections() {
            return injectConnections;
        }

        public void setInjectConnections(boolean injectConnections) {
            this.injectConnections = injectConnections;
        }

        public void setRunnerLimits(RunnerLimits runnerLimits) {
            this.runnerLimits = runnerLimits;
        }

        public void setRunners(Map<String, Runner> runners) {
            this.runners = runners;
        }

        public void setSandbox(Sandbox sandbox) {
            this.sandbox = sandbox;
        }

        public void setTrusted(Trusted trusted) {
            this.trusted = trusted;
        }

        private static String toCanonicalName(String name) {
            StringBuilder sb = new StringBuilder(name.length());

            for (char character : name.toCharArray()) {
                if (Character.isLetterOrDigit(character)) {
                    sb.append(Character.toLowerCase(character));
                }
            }

            return sb.toString();
        }

        public static class Sandbox {

            private boolean enabled;

            private int maxConcurrentExecutions;

            private Duration maxCpuTime;

            private DataSize maxHeapMemory;

            public int getMaxConcurrentExecutions() {
                return maxConcurrentExecutions;
            }

            public Duration getMaxCpuTime() {
                return maxCpuTime;
            }

            public DataSize getMaxHeapMemory() {
                return maxHeapMemory;
            }

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public void setMaxConcurrentExecutions(int maxConcurrentExecutions) {
                this.maxConcurrentExecutions = maxConcurrentExecutions;
            }

            public void setMaxCpuTime(Duration maxCpuTime) {
                this.maxCpuTime = maxCpuTime;
            }

            public void setMaxHeapMemory(DataSize maxHeapMemory) {
                this.maxHeapMemory = maxHeapMemory;
            }
        }

        public static class Trusted {

            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        public static class Runner {

            private Boolean enabled;

            private Map<String, String> properties = new HashMap<>();

            public Map<String, String> getProperties() {
                return properties;
            }

            public Map<String, String> propertiesByCanonicalName() {
                if (properties == null) {
                    return Map.of();
                }

                Map<String, String> canonicalProperties = new TreeMap<>(
                    Comparator.comparing(Script::toCanonicalName));

                canonicalProperties.putAll(properties);

                return Collections.unmodifiableMap(canonicalProperties);
            }

            public boolean isEnabled() {
                return Boolean.TRUE.equals(enabled);
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public void setProperties(Map<String, String> properties) {
                this.properties = properties;
            }

            private static Runner merge(Runner lowerPrecedenceRunner, Runner higherPrecedenceRunner) {
                Runner runner = new Runner();

                runner.enabled = higherPrecedenceRunner.enabled == null
                    ? lowerPrecedenceRunner.enabled : higherPrecedenceRunner.enabled;

                Map<String, String> mergedProperties = new HashMap<>();

                if (lowerPrecedenceRunner.properties != null) {
                    mergedProperties.putAll(lowerPrecedenceRunner.properties);
                }

                if (higherPrecedenceRunner.properties != null) {
                    for (Map.Entry<String, String> entry : higherPrecedenceRunner.properties.entrySet()) {
                        String canonicalName = toCanonicalName(entry.getKey());

                        mergedProperties.keySet()
                            .removeIf(name -> toCanonicalName(name).equals(canonicalName));

                        mergedProperties.put(entry.getKey(), entry.getValue());
                    }
                }

                runner.properties = mergedProperties;

                return runner;
            }
        }

        public static class RunnerLimits {

            private Duration maxWait;

            private DataSize maxLogBytes;

            private DataSize maxTransferBytes;

            public DataSize getMaxLogBytes() {
                return maxLogBytes;
            }

            public DataSize getMaxTransferBytes() {
                return maxTransferBytes;
            }

            public Duration getMaxWait() {
                return maxWait;
            }

            public void setMaxLogBytes(DataSize maxLogBytes) {
                this.maxLogBytes = maxLogBytes;
            }

            public void setMaxTransferBytes(DataSize maxTransferBytes) {
                this.maxTransferBytes = maxTransferBytes;
            }

            public void setMaxWait(Duration maxWait) {
                this.maxWait = maxWait;
            }
        }
    }

    /**
     * Security configuration for authentication and authorization.
     */
    public static class Security {

        /**
         * Content Security Policy header value
         */
        private String contentSecurityPolicy;

        private Login login = new Login();

        /**
         * Remember-me authentication configuration
         */
        private RememberMe rememberMe = new RememberMe();

        /**
         * Enterprise SSO (OIDC + SAML) configuration
         */
        private Sso sso = new Sso();

        /**
         * Social login (OAuth2) configuration
         */
        private SocialLogin socialLogin = new SocialLogin();

        /**
         * System user credentials configuration
         */
        private System system = new System();

        /**
         * Two-factor authentication configuration
         */
        private TwoFactorAuthentication twoFactorAuthentication = new TwoFactorAuthentication();

        public String getContentSecurityPolicy() {
            return contentSecurityPolicy;
        }

        public Login getLogin() {
            return login;
        }

        public RememberMe getRememberMe() {
            return rememberMe;
        }

        public void setContentSecurityPolicy(String contentSecurityPolicy) {
            this.contentSecurityPolicy = contentSecurityPolicy;
        }

        public void setLogin(Login login) {
            this.login = login;
        }

        public void setRememberMe(RememberMe rememberMe) {
            this.rememberMe = rememberMe;
        }

        public Sso getSso() {
            return sso;
        }

        public void setSso(Sso sso) {
            this.sso = sso;
        }

        public SocialLogin getSocialLogin() {
            return socialLogin;
        }

        public void setSocialLogin(SocialLogin socialLogin) {
            this.socialLogin = socialLogin;
        }

        public System getSystem() {
            return system;
        }

        public void setSystem(System system) {
            this.system = system;
        }

        public TwoFactorAuthentication getTwoFactorAuthentication() {
            return twoFactorAuthentication;
        }

        public void setTwoFactorAuthentication(TwoFactorAuthentication twoFactorAuthentication) {
            this.twoFactorAuthentication = twoFactorAuthentication;
        }

        public static class Login {

            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        /**
         * Remember-me authentication configuration.
         */
        public static class RememberMe {

            /**
             * Remember-me token encryption key
             */
            private String key;

            public String getKey() {
                return key;
            }

            public void setKey(String key) {
                this.key = key;
            }
        }

        /**
         * Enterprise SSO (OIDC + SAML) configuration.
         */
        public static class Sso {

            /**
             * Whether enterprise SSO is enabled
             */
            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        /**
         * System user credentials for internal operations.
         */
        public static class System {

            /**
             * System user username
             */
            private String username;

            /**
             * System user password
             */
            private String password;

            public String getUsername() {
                return username;
            }

            public void setUsername(String username) {
                this.username = username;
            }

            public String getPassword() {
                return password;
            }

            public void setPassword(String password) {
                this.password = password;
            }
        }

        /**
         * Social login (OAuth2) configuration for Google and GitHub providers.
         */
        public static class SocialLogin {

            /**
             * Whether social login is enabled
             */
            private boolean enabled;

            /**
             * Google OAuth2 configuration
             */
            private Provider google = new Provider();

            /**
             * GitHub OAuth2 configuration
             */
            private Provider github = new Provider();

            public boolean isEnabled() {
                return enabled;
            }

            public Provider getGoogle() {
                return google;
            }

            public Provider getGithub() {
                return github;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public void setGoogle(Provider google) {
                this.google = google;
            }

            public void setGithub(Provider github) {
                this.github = github;
            }

            /**
             * OAuth2 provider credentials.
             */
            public static class Provider {

                /**
                 * OAuth2 client ID
                 */
                private String clientId;

                /**
                 * OAuth2 client secret
                 */
                private String clientSecret;

                public String getClientId() {
                    return clientId;
                }

                public String getClientSecret() {
                    return clientSecret;
                }

                public void setClientId(String clientId) {
                    this.clientId = clientId;
                }

                public void setClientSecret(String clientSecret) {
                    this.clientSecret = clientSecret;
                }
            }
        }

        /**
         * Two-factor authentication configuration.
         */
        public static class TwoFactorAuthentication {

            /**
             * Whether two-factor authentication is enabled
             */
            private boolean enabled;

            @DurationUnit(ChronoUnit.MINUTES)
            private Duration lockoutDuration;

            private int maxFailedAttempts;

            public boolean isEnabled() {
                return enabled;
            }

            public Duration getLockoutDuration() {
                return lockoutDuration;
            }

            public int getMaxFailedAttempts() {
                return maxFailedAttempts;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public void setLockoutDuration(Duration lockoutDuration) {
                this.lockoutDuration = lockoutDuration;
            }

            public void setMaxFailedAttempts(int maxFailedAttempts) {
                this.maxFailedAttempts = maxFailedAttempts;
            }
        }
    }

    /**
     * Scheduler configuration for scheduled triggers.
     */
    public static class Scheduler {

        /**
         * Available scheduler providers.
         */
        public enum Provider {
            /**
             * AWS EventBridge Scheduler
             */
            AWS,
            /**
             * JobRunr OSS, storing its jobs in the application database
             */
            JOBRUNR,
            /**
             * Quartz Scheduler
             */
            QUARTZ
        }

        /**
         * Scheduler provider
         */
        private Provider provider;

        /**
         * JobRunr scheduler configuration
         */
        private JobRunr jobrunr = new JobRunr();

        /**
         * Quartz scheduler configuration
         */
        private Quartz quartz = new Quartz();

        public JobRunr getJobrunr() {
            return jobrunr;
        }

        public void setJobrunr(JobRunr jobrunr) {
            this.jobrunr = jobrunr;
        }

        public Provider getProvider() {
            return provider;
        }

        public void setProvider(Provider provider) {
            this.provider = provider;
        }

        public Quartz getQuartz() {
            return quartz;
        }

        public void setQuartz(Quartz quartz) {
            this.quartz = quartz;
        }

        /**
         * JobRunr scheduler configuration, used when the provider is {@link Provider#JOBRUNR}.
         */
        public static class JobRunr {

            /**
             * JobRunr dashboard configuration
             */
            private Dashboard dashboard = new Dashboard();

            private int pollIntervalInSeconds;

            public Dashboard getDashboard() {
                return dashboard;
            }

            public void setDashboard(Dashboard dashboard) {
                this.dashboard = dashboard;
            }

            public int getPollIntervalInSeconds() {
                return pollIntervalInSeconds;
            }

            public void setPollIntervalInSeconds(int pollIntervalInSeconds) {
                this.pollIntervalInSeconds = pollIntervalInSeconds;
            }

            /**
             * JobRunr dashboard, a separate web server that lists the scheduled triggers and their runs.
             */
            public static class Dashboard {

                /**
                 * Whether the JobRunr dashboard is started on coordinator nodes
                 */
                private boolean enabled;

                /**
                 * Password for basic authentication on the dashboard, used when a username is set
                 */
                private String password;

                /**
                 * Port the dashboard listens on
                 */
                private int port;

                /**
                 * Username for basic authentication on the dashboard; no authentication when empty
                 */
                private String username;

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }

                public String getPassword() {
                    return password;
                }

                public void setPassword(String password) {
                    this.password = password;
                }

                public int getPort() {
                    return port;
                }

                public void setPort(int port) {
                    this.port = port;
                }

                public String getUsername() {
                    return username;
                }

                public void setUsername(String username) {
                    this.username = username;
                }
            }
        }

        /**
         * Quartz scheduler configuration.
         */
        public static class Quartz {

            /**
             * Whether the Quartz job store runs in clustered mode
             */
            private boolean clustered;

            /**
             * How often a clustered scheduler checks in, in milliseconds
             */
            private long clusterCheckinInterval;

            public boolean isClustered() {
                return clustered;
            }

            public void setClustered(boolean clustered) {
                this.clustered = clustered;
            }

            public long getClusterCheckinInterval() {
                return clusterCheckinInterval;
            }

            public void setClusterCheckinInterval(long clusterCheckinInterval) {
                this.clusterCheckinInterval = clusterCheckinInterval;
            }
        }
    }

    /**
     * HTTP session configuration.
     */
    public static class Session {

        public enum Store {
            JDBC, MEMORY, REDIS
        }

        /**
         * HTTP session store: MEMORY, REDIS or JDBC. REDIS and JDBC require the Enterprise Edition
         */
        private Store store;

        public Store getStore() {
            return store;
        }

        public void setStore(Store store) {
            this.store = store;
        }
    }

    /**
     * User sign-up configuration.
     */
    public static class SignUp {

        /**
         * Whether email activation is required after sign-up
         */
        private boolean activationRequired;

        /**
         * Whether user sign-up is enabled
         */
        private boolean enabled;

        public boolean isActivationRequired() {
            return activationRequired;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setActivationRequired(boolean activationRequired) {
            this.activationRequired = activationRequired;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    /**
     * Multi-tenancy configuration.
     */
    public static class Tenant {

        /**
         * Tenancy mode.
         */
        public enum Mode {
            /**
             * Multi-tenant mode
             */
            MULTI,
            /**
             * Single-tenant mode
             */
            SINGLE
        }

        /**
         * Tenancy mode
         */
        private Mode mode;

        public Mode getMode() {
            return mode;
        }

        public void setMode(Mode mode) {
            this.mode = mode;
        }
    }

    /**
     * Database upgrade configuration. Controls whether Liquibase migrations run at application startup. Useful for
     * disabling migrations on read-only replicas or when only a designated instance should apply schema changes in a
     * multi-instance deployment.
     */
    public static class Upgrade {

        /**
         * Whether database upgrades (Liquibase migrations) run at startup
         */
        private boolean enabled;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    /**
     * User guiding configuration for in-application tutorials.
     */
    public static class UserGuiding {

        /**
         * Container ID for the UserGuiding SDK
         */
        private String containerId;

        /**
         * Whether user guiding is enabled
         */
        private boolean enabled;

        public String getContainerId() {
            return containerId;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setContainerId(String containerId) {
            this.containerId = containerId;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    /**
     * Webhook node configuration for serving the public webhook endpoints.
     */
    public static class Webhook {

        private Discord discord = new Discord();

        /**
         * Whether the public webhook endpoints are served on this node
         */
        private boolean enabled;

        private Whatsapp whatsapp = new Whatsapp();

        public Discord getDiscord() {
            return discord;
        }

        public Whatsapp getWhatsapp() {
            return whatsapp;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setDiscord(Discord discord) {
            this.discord = discord;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public void setWhatsapp(Whatsapp whatsapp) {
            this.whatsapp = whatsapp;
        }

        public static class Discord {

            private String publicKey;

            public String getPublicKey() {
                return publicKey;
            }

            public void setPublicKey(String publicKey) {
                this.publicKey = publicKey;
            }
        }

        public static class Whatsapp {

            private String verifyToken;

            public String getVerifyToken() {
                return verifyToken;
            }

            public void setVerifyToken(String verifyToken) {
                this.verifyToken = verifyToken;
            }
        }
    }

    /**
     * Outbound webhook delivery, such as job status, task started, notification and Slack webhooks.
     */
    public static class WebhookDelivery {

        /**
         * Hosts that job status, task started and notification webhook, Slack and trigger subscription URLs may use
         * even when they resolve to a private or loopback address, given as names, wildcards or ranges
         */
        private List<String> allowedPrivateHosts = List.of();

        /**
         * Former name of allowedPrivateHosts, still accepted; its hosts are added to that list
         */
        private List<String> allowedHosts = List.of();

        /**
         * Outbound webhook POSTs allowed at the same time across all endpoints, each of which receives one delivery at
         * a time; must be at least 1
         */
        private int concurrencyLimit;

        /**
         * Deliveries to one endpoint allowed to wait or run at the same time before new ones to it are dropped; must be
         * at least 1
         */
        private int maxPendingDeliveries;

        public List<String> getAllowedPrivateHosts() {
            return Stream.concat(allowedPrivateHosts.stream(), allowedHosts.stream())
                .distinct()
                .toList();
        }

        public int getConcurrencyLimit() {
            return concurrencyLimit;
        }

        public int getMaxPendingDeliveries() {
            return maxPendingDeliveries;
        }

        @Deprecated
        public void setAllowedHosts(List<String> allowedHosts) {
            this.allowedHosts = allowedHosts == null ? List.of() : List.copyOf(allowedHosts);
        }

        public void setAllowedPrivateHosts(List<String> allowedPrivateHosts) {
            this.allowedPrivateHosts = allowedPrivateHosts == null ? List.of() : List.copyOf(allowedPrivateHosts);
        }

        public void setConcurrencyLimit(int concurrencyLimit) {
            this.concurrencyLimit = concurrencyLimit;
        }

        public void setMaxPendingDeliveries(int maxPendingDeliveries) {
            this.maxPendingDeliveries = maxPendingDeliveries;
        }
    }

    /**
     * Worker node configuration for task execution.
     */
    public static class Worker {

        /**
         * Whether worker is enabled
         */
        private boolean enabled;

        /**
         * Task execution configuration
         */
        private Task task = new Task();

        public boolean isEnabled() {
            return enabled;
        }

        public Task getTask() {
            return task;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public void setTask(Task task) {
            this.task = task;
        }

        /**
         * Task execution configuration for workers.
         */
        public static class Task {

            /**
             * Default timeout for task execution in milliseconds
             */
            private Long defaultTimeout;

            /**
             * Event subscriptions mapped by task type to number of subscribers
             */
            private Map<String, Integer> subscriptions = new HashMap<>();

            /**
             * Concurrent executions allowed in the synchronous, interactive lane — the API Platform sync request path
             * and the editor's Test button. Separate from subscriptions.default so a burst of scheduled runs cannot
             * leave an interactive caller waiting for a permit.
             */
            private int syncConcurrencyLimit;

            public Long getDefaultTimeout() {
                return defaultTimeout;
            }

            public Map<String, Integer> getSubscriptions() {
                return subscriptions;
            }

            public int getSyncConcurrencyLimit() {
                return syncConcurrencyLimit;
            }

            public void setDefaultTimeout(Long defaultTimeout) {
                this.defaultTimeout = defaultTimeout;
            }

            public void setSyncConcurrencyLimit(int syncConcurrencyLimit) {
                this.syncConcurrencyLimit = syncConcurrencyLimit;
            }

            public void setSubscriptions(Map<String, Integer> subscriptions) {
                this.subscriptions = subscriptions;
            }
        }
    }

    /**
     * Workflow engine configuration.
     */
    public static class Workflow {

        /**
         * Code workflow configuration
         */
        private CodeWorkflow codeWorkflow = new CodeWorkflow();

        /**
         * Configuration of the config() expression function
         */
        private Config config = new Config();

        /**
         * Workflow execution configuration
         */
        private Execution execution = new Execution();

        /**
         * Output storage configuration for workflow results
         */
        private OutputStorage outputStorage = new OutputStorage();

        /**
         * Workflow repository configuration
         */
        private Repository repository = new Repository();

        /**
         * Test output configuration for outputs saved by Test Action in the workflow editor
         */
        private TestOutput testOutput = new TestOutput();

        public CodeWorkflow getCodeWorkflow() {
            return codeWorkflow;
        }

        public Config getConfig() {
            return config;
        }

        public Execution getExecution() {
            return execution;
        }

        public OutputStorage getOutputStorage() {
            return outputStorage;
        }

        public Repository getRepository() {
            return repository;
        }

        public TestOutput getTestOutput() {
            return testOutput;
        }

        public void setCodeWorkflow(CodeWorkflow codeWorkflow) {
            this.codeWorkflow = codeWorkflow;
        }

        public void setConfig(Config config) {
            this.config = config;
        }

        public void setExecution(Execution execution) {
            this.execution = execution;
        }

        public void setOutputStorage(OutputStorage outputStorage) {
            this.outputStorage = outputStorage;
        }

        public void setRepository(Repository repository) {
            this.repository = repository;
        }

        public void setTestOutput(TestOutput testOutput) {
            this.testOutput = testOutput;
        }

        public static class Config {

            private List<String> allowedPrefixes;

            public List<String> getAllowedPrefixes() {
                return allowedPrefixes;
            }

            public void setAllowedPrefixes(List<String> allowedPrefixes) {
                this.allowedPrefixes = allowedPrefixes;
            }
        }

        /**
         * Configuration for test outputs saved by Test Action in the workflow editor.
         */
        public static class TestOutput {

            /**
             * Maximum number of items kept from each list in a saved test output
             */
            private int maxSampleItems;

            public int getMaxSampleItems() {
                return maxSampleItems;
            }

            public void setMaxSampleItems(int maxSampleItems) {
                this.maxSampleItems = maxSampleItems;
            }
        }

        /**
         * Code workflow configuration.
         */
        public static class CodeWorkflow {

            private Java java = new Java();

            public Java getJava() {
                return java;
            }

            public void setJava(Java java) {
                this.java = java;
            }

            /**
             * Java code workflow settings.
             */
            public static class Java {

                /**
                 * Whether Java (jar) code workflows are enabled. When disabled, Java code workflow uploads are rejected
                 * and stored Java code workflows are not loaded, while other languages keep working.
                 */
                private boolean enabled;

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }
            }
        }

        /**
         * Workflow execution configuration.
         */
        public static class Execution {

            /**
             * AI agent execution configuration
             */
            private Agent agent = new Agent();

            private ApprovalExpiry approvalExpiry = new ApprovalExpiry();

            public Agent getAgent() {
                return agent;
            }

            public ApprovalExpiry getApprovalExpiry() {
                return approvalExpiry;
            }

            public void setAgent(Agent agent) {
                this.agent = agent;
            }

            public void setApprovalExpiry(ApprovalExpiry approvalExpiry) {
                this.approvalExpiry = approvalExpiry;
            }

            /**
             * AI agent execution configuration.
             */
            public static class Agent {

                /**
                 * Maximum nesting depth of sub-workflows called by AI agent tools
                 */
                private int maxSubflowDepth;

                /**
                 * Max parallel sub-workflow calls per model round; values below 1 count as 1. Keep 1 while older nodes
                 * run.
                 */
                private int maxParallelAgentSubflows;

                public int getMaxParallelAgentSubflows() {
                    return maxParallelAgentSubflows;
                }

                public void setMaxParallelAgentSubflows(int maxParallelAgentSubflows) {
                    this.maxParallelAgentSubflows = maxParallelAgentSubflows;
                }

                public int getMaxSubflowDepth() {
                    return maxSubflowDepth;
                }

                public void setMaxSubflowDepth(int maxSubflowDepth) {
                    this.maxSubflowDepth = maxSubflowDepth;
                }
            }

            public static class ApprovalExpiry {

                private boolean enabled;

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }
            }
        }

        /**
         * Workflow output storage configuration for persisting execution results.
         */
        public static class OutputStorage {

            /**
             * Available output storage providers.
             */
            public enum Provider {
                /**
                 * AWS S3 storage
                 */
                AWS,
                /**
                 * Filesystem storage
                 */
                FILESYSTEM,
                /**
                 * JDBC database storage
                 */
                JDBC
            }

            /**
             * Output storage provider
             */
            private Provider provider;

            public Provider getProvider() {
                return provider;
            }

            public void setProvider(Provider provider) {
                this.provider = provider;
            }
        }

        /**
         * Workflow repository configuration for storing workflow definitions.
         */
        public static class Repository {

            /**
             * Classpath-based workflow repository
             */
            private Classpath classpath = new Classpath();

            /**
             * Filesystem-based workflow repository
             */
            private Filesystem filesystem = new Filesystem();

            /**
             * Git-based workflow repository
             */
            private Git git = new Git();

            /**
             * JDBC-based workflow repository
             */
            private Jdbc jdbc = new Jdbc();

            public Classpath getClasspath() {
                return classpath;
            }

            public Filesystem getFilesystem() {
                return filesystem;
            }

            public Git getGit() {
                return git;
            }

            public Jdbc getJdbc() {
                return jdbc;
            }

            public void setClasspath(Classpath classpath) {
                this.classpath = classpath;
            }

            public void setFilesystem(Filesystem filesystem) {
                this.filesystem = filesystem;
            }

            public void setGit(Git git) {
                this.git = git;
            }

            public void setJdbc(Jdbc jdbc) {
                this.jdbc = jdbc;
            }

            /**
             * Classpath-based workflow repository configuration.
             */
            public static class Classpath {

                /**
                 * Whether classpath repository is enabled
                 */
                private boolean enabled;

                /**
                 * Ant-style pattern for locating workflow files
                 */
                private String locationPattern;

                public String getLocationPattern() {
                    return locationPattern;
                }

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }

                public void setLocationPattern(String locationPattern) {
                    this.locationPattern = locationPattern;
                }
            }

            /**
             * Filesystem-based workflow repository configuration.
             */
            public static class Filesystem {

                /**
                 * Whether filesystem repository is enabled
                 */
                private boolean enabled;

                /**
                 * Ant-style pattern for locating workflow files
                 */
                private String locationPattern;

                public String getLocationPattern() {
                    return locationPattern;
                }

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }

                public void setLocationPattern(String locationPattern) {
                    this.locationPattern = locationPattern;
                }
            }

            /**
             * Git-based workflow repository configuration.
             */
            public static class Git {

                /**
                 * Git branch to use
                 */
                private String branch;

                /**
                 * Whether Git repository is enabled
                 */
                private boolean enabled;

                /**
                 * Git repository password
                 */
                private String password;

                /**
                 * Paths within repository to search for workflows
                 */
                private String[] searchPaths;

                /**
                 * Git repository URL
                 */
                private String url;

                /**
                 * Git repository username
                 */
                private String username;

                public String getBranch() {
                    return branch;
                }

                public String getPassword() {
                    return password;
                }

                public String[] getSearchPaths() {
                    return searchPaths;
                }

                public String getUrl() {
                    return url;
                }

                public String getUsername() {
                    return username;
                }

                public boolean isEnabled() {
                    return enabled;
                }

                public void setBranch(String branch) {
                    this.branch = branch;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }

                public void setPassword(String password) {
                    this.password = password;
                }

                public void setSearchPaths(String[] searchPaths) {
                    this.searchPaths = searchPaths;
                }

                public void setUrl(String url) {
                    this.url = url;
                }

                public void setUsername(String username) {
                    this.username = username;
                }
            }

            /**
             * JDBC-based workflow repository configuration for database storage.
             */
            public static class Jdbc {

                /**
                 * Whether JDBC repository is enabled
                 */
                private boolean enabled;

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }
            }
        }
    }

    /**
     * Workflow templates configuration for the prebuilt project and workflow templates.
     */
    public static class WorkflowTemplates {

        /**
         * Whether prebuilt project and workflow templates are loaded from the GitHub proxy
         */
        private boolean enabled;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
