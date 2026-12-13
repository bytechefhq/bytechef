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

package com.bytechef.cli.command.embedded;

import com.bytechef.cli.client.embeddedexecution.ApiException;
import com.bytechef.cli.client.embeddedexecution.api.TriggerSubscriptionApi;
import com.bytechef.cli.client.embeddedexecution.model.TriggerSubscriptionRequestModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.output.OutputRenderer;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * Commands for the component triggers a connected user can subscribe to and for the user's trigger subscriptions.
 *
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class EmbeddedTriggerSubscriptionCommand {

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();

    @Command(
        name = "embedded trigger list",
        description = "List the triggers of a component a connected user can subscribe to.")
    public void triggerList(
        @Option(longName = "external-user-id", required = true) String externalUserId,
        @Option(longName = "component-name", required = true) String componentName,
        @Option(longName = "component-version", required = true) Integer componentVersion,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = EmbeddedSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment);
        TriggerSubscriptionApi triggerSubscriptionApi = EmbeddedExecutionClientFactory.triggerSubscriptionApi(config);

        try {
            new OutputRenderer(System.out).renderJson(
                triggerSubscriptionApi.getComponentTriggers(externalUserId, componentName, componentVersion, null));
        } catch (ApiException exception) {
            throw EmbeddedExecutionClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "embedded trigger-subscription list", description = "List a connected user's trigger subscriptions.")
    public void triggerSubscriptionList(
        @Option(longName = "external-user-id", required = true) String externalUserId,
        @Option(longName = "output", defaultValue = "json") String output,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = EmbeddedSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment);
        TriggerSubscriptionApi triggerSubscriptionApi = EmbeddedExecutionClientFactory.triggerSubscriptionApi(config);

        try {
            new OutputRenderer(System.out).render(
                triggerSubscriptionApi.getTriggerSubscriptions(externalUserId, null), output);
        } catch (ApiException exception) {
            throw EmbeddedExecutionClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "embedded trigger-subscription get", description = "Get a connected user's trigger subscription by id.")
    public void triggerSubscriptionGet(
        @Option(longName = "external-user-id", required = true) String externalUserId,
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = EmbeddedSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment);
        TriggerSubscriptionApi triggerSubscriptionApi = EmbeddedExecutionClientFactory.triggerSubscriptionApi(config);

        try {
            new OutputRenderer(System.out).renderJson(
                triggerSubscriptionApi.getTriggerSubscription(externalUserId, id, null));
        } catch (ApiException exception) {
            throw EmbeddedExecutionClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "embedded trigger-subscription create",
        description = "Subscribe a connected user to a component trigger from a JSON body.")
    public void triggerSubscriptionCreate(
        @Option(longName = "external-user-id", required = true) String externalUserId,
        @Option(longName = "component-name", required = true) String componentName,
        @Option(longName = "component-version", required = true) Integer componentVersion,
        @Option(longName = "trigger-name", required = true) String triggerName,
        @Option(longName = "data", required = true) String data,
        @Option(longName = "instance-id") Long instanceId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = EmbeddedSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment);
        TriggerSubscriptionApi triggerSubscriptionApi = EmbeddedExecutionClientFactory.triggerSubscriptionApi(config);

        TriggerSubscriptionRequestModel triggerSubscriptionRequestModel = EmbeddedSupport.readBody(
            data, TriggerSubscriptionRequestModel.class);

        try {
            new OutputRenderer(System.out).renderJson(
                triggerSubscriptionApi.createTriggerSubscription(
                    externalUserId, componentName, componentVersion, triggerName, triggerSubscriptionRequestModel,
                    null, instanceId));
        } catch (ApiException exception) {
            throw EmbeddedExecutionClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "embedded trigger-subscription update",
        description = "Update a connected user's trigger subscription from a JSON body.")
    public void triggerSubscriptionUpdate(
        @Option(longName = "external-user-id", required = true) String externalUserId,
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "data", required = true) String data,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = EmbeddedSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment);
        TriggerSubscriptionApi triggerSubscriptionApi = EmbeddedExecutionClientFactory.triggerSubscriptionApi(config);

        TriggerSubscriptionRequestModel triggerSubscriptionRequestModel = EmbeddedSupport.readBody(
            data, TriggerSubscriptionRequestModel.class);

        try {
            new OutputRenderer(System.out).renderJson(
                triggerSubscriptionApi.updateTriggerSubscription(
                    externalUserId, id, triggerSubscriptionRequestModel, null));
        } catch (ApiException exception) {
            throw EmbeddedExecutionClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "embedded trigger-subscription enable", description = "Enable a connected user's trigger subscription.")
    public void triggerSubscriptionEnable(
        @Option(longName = "external-user-id", required = true) String externalUserId,
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = EmbeddedSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment);
        TriggerSubscriptionApi triggerSubscriptionApi = EmbeddedExecutionClientFactory.triggerSubscriptionApi(config);

        try {
            triggerSubscriptionApi.enableTriggerSubscription(externalUserId, id, null);
        } catch (ApiException exception) {
            throw EmbeddedExecutionClientFactory.toCliException(exception);
        }

        System.out.println("Trigger subscription " + id + " enabled.");
    }

    @Command(
        name = "embedded trigger-subscription disable",
        description = "Disable a connected user's trigger subscription.")
    public void triggerSubscriptionDisable(
        @Option(longName = "external-user-id", required = true) String externalUserId,
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = EmbeddedSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment);
        TriggerSubscriptionApi triggerSubscriptionApi = EmbeddedExecutionClientFactory.triggerSubscriptionApi(config);

        try {
            triggerSubscriptionApi.disableTriggerSubscription(externalUserId, id, null);
        } catch (ApiException exception) {
            throw EmbeddedExecutionClientFactory.toCliException(exception);
        }

        System.out.println("Trigger subscription " + id + " disabled.");
    }

    @Command(
        name = "embedded trigger-subscription delete", description = "Delete a connected user's trigger subscription.")
    public void triggerSubscriptionDelete(
        @Option(longName = "external-user-id", required = true) String externalUserId,
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = EmbeddedSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment);
        TriggerSubscriptionApi triggerSubscriptionApi = EmbeddedExecutionClientFactory.triggerSubscriptionApi(config);

        try {
            triggerSubscriptionApi.deleteTriggerSubscription(externalUserId, id, null);
        } catch (ApiException exception) {
            throw EmbeddedExecutionClientFactory.toCliException(exception);
        }

        System.out.println("Trigger subscription " + id + " deleted.");
    }

    void setConfigPath(Path configPath) {
        this.configPath = configPath;
    }

    void setEnvironmentVariables(Map<String, String> environmentVariables) {
        this.environmentVariables = environmentVariables;
    }
}
