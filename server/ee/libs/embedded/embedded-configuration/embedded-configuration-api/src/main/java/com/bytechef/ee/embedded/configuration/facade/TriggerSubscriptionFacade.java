/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionDisableReason;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionStatus;
import com.bytechef.ee.embedded.configuration.dto.ComponentTriggerDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserTriggerSubscriptionDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionTestEventResultDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionWebhookSettingsDTO;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface TriggerSubscriptionFacade {

    TriggerSubscriptionDTO createTriggerSubscription(
        String externalUserId, String componentName, int componentVersion, String triggerName, Map<String, ?> input,
        @Nullable String name, @Nullable String externalId, @Nullable String webhookUrl, @Nullable Long instanceId,
        Environment environment);

    void deleteConnectedUserTriggerSubscriptions(long connectedUserId);

    void deleteTriggerSubscription(long id);

    void deleteTriggerSubscription(String externalUserId, long id, Environment environment);

    void disableConnectedUserTriggerSubscriptions(long connectedUserId, TriggerSubscriptionDisableReason reason);

    void enableTriggerSubscription(long id, boolean enable);

    void enableTriggerSubscription(String externalUserId, long id, boolean enable, Environment environment);

    List<ComponentTriggerDTO> getComponentTriggers(String externalUserId, String componentName, int componentVersion);

    List<TriggerSubscriptionDTO> getConnectedUserTriggerSubscriptions(long connectedUserId);

    TriggerSubscriptionDTO getTriggerSubscription(String externalUserId, long id, Environment environment);

    List<String> getTriggerSubscriptionComponentNames(long environmentId);

    Page<ConnectedUserTriggerSubscriptionDTO> getTriggerSubscriptions(
        long environmentId, @Nullable Long connectedUserId, @Nullable String componentName,
        @Nullable TriggerSubscriptionStatus status, int pageNumber);

    List<TriggerSubscriptionDTO> getTriggerSubscriptions(String externalUserId, Environment environment);

    TriggerSubscriptionWebhookSettingsDTO getWebhookSettings(long environmentId);

    TriggerSubscriptionWebhookSettingsDTO rotateSigningSecret(long environmentId);

    TriggerSubscriptionTestEventResultDTO sendTestEvent(long environmentId);

    TriggerSubscriptionDTO updateTriggerSubscription(
        String externalUserId, long id, Map<String, ?> input, @Nullable String name, @Nullable String externalId,
        @Nullable String webhookUrl, Environment environment);

    TriggerSubscriptionWebhookSettingsDTO updateWebhookUrl(long environmentId, @Nullable String webhookUrl);
}
