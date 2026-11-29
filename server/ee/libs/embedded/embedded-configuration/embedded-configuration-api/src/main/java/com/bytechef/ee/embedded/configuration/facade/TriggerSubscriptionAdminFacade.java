/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionDisableReason;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionStatus;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserTriggerSubscriptionDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionTestEventResultDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionWebhookSettingsDTO;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface TriggerSubscriptionAdminFacade {

    void deleteConnectedUserTriggerSubscriptions(long connectedUserId);

    void deleteTriggerSubscription(long id);

    void disableConnectedUserTriggerSubscriptions(long connectedUserId, TriggerSubscriptionDisableReason reason);

    void enableTriggerSubscription(long id, boolean enable);

    List<TriggerSubscriptionDTO> getConnectedUserTriggerSubscriptions(long connectedUserId);

    List<String> getTriggerSubscriptionComponentNames(long environmentId);

    Page<ConnectedUserTriggerSubscriptionDTO> getTriggerSubscriptions(
        long environmentId, @Nullable Long connectedUserId, @Nullable String componentName,
        @Nullable TriggerSubscriptionStatus status, int pageNumber);

    TriggerSubscriptionWebhookSettingsDTO getWebhookSettings(long environmentId);

    TriggerSubscriptionWebhookSettingsDTO rotateSigningSecret(long environmentId);

    TriggerSubscriptionTestEventResultDTO sendTestEvent(long environmentId);

    TriggerSubscriptionWebhookSettingsDTO updateWebhookUrl(long environmentId, @Nullable String webhookUrl);
}
