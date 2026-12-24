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

package com.bytechef.platform.billing.facade;

import com.bytechef.platform.billing.client.StripeClient;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.service.TenantDeletionService;
import com.stripe.model.Event;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Matija Petanjek
 */
@Service
@ConditionalOnProperty(prefix = "billing", name = "enabled", havingValue = "true")
public class BillingWebhookFacadeImpl implements BillingWebhookFacade {

    private static final Logger log = LoggerFactory.getLogger(BillingWebhookFacadeImpl.class);

    private static final String CHECKOUT_SESSION_COMPLETED = "checkout.session.completed";

    private final BillingSubscriptionFacade billingSubscriptionFacade;
    private final BillingWebhookEventHandler billingWebhookEventHandler;
    private final ObjectMapper objectMapper;
    private final StripeClient stripeClient;
    private final ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public BillingWebhookFacadeImpl(
        BillingSubscriptionFacade billingSubscriptionFacade, BillingWebhookEventHandler billingWebhookEventHandler,
        ObjectMapper objectMapper, StripeClient stripeClient,
        ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider) {

        this.billingSubscriptionFacade = billingSubscriptionFacade;
        this.billingWebhookEventHandler = billingWebhookEventHandler;
        this.objectMapper = objectMapper;
        this.stripeClient = stripeClient;
        this.tenantDeletionServiceProvider = tenantDeletionServiceProvider;
    }

    @Override
    public void processWebhookEvent(String payload, String stripeSignatureHeader) {
        Event event = stripeClient.verifyWebhookSignature(payload, stripeSignatureHeader);

        String tenantId = extractTenantId(payload, event.getType());

        Optional<TenantDeletion.Status> deletionStatus = fetchDeletionStatus(tenantId);

        if (deletionStatus.isEmpty() || deletionStatus.get() == TenantDeletion.Status.CANCELLED) {
            TenantContext.runWithTenantId(tenantId, () -> billingWebhookEventHandler.handle(event));
        } else if (deletionStatus.get() == TenantDeletion.Status.PENDING_DELETION) {
            processPendingDeletionEvent(tenantId, event);
        } else {
            processPurgedEvent(payload, tenantId, event);
        }
    }

    private Optional<TenantDeletion.Status> fetchDeletionStatus(String tenantId) {
        TenantDeletionService tenantDeletionService = tenantDeletionServiceProvider.getIfAvailable();

        if (tenantDeletionService == null) {
            return Optional.empty();
        }

        return tenantDeletionService.fetchTenantDeletion(tenantId)
            .map(TenantDeletion::status);
    }

    /**
     * The event can bring a subscription back, for example when a checkout opened before the request is paid after it,
     * and by then the teardown may be over. The subscriptions are therefore canceled again after each event. When that
     * fails, Stripe is answered with an error and sends the event again.
     */
    private void processPendingDeletionEvent(String tenantId, Event event) {
        try {
            TenantAccessGuard.runAsTeardown(
                () -> TenantContext.runWithTenantId(tenantId, () -> {
                    billingWebhookEventHandler.handle(event);

                    List<String> failures = billingSubscriptionFacade.cancelSubscriptionsImmediately();

                    if (!failures.isEmpty()) {
                        throw new IllegalStateException(
                            "Unable to cancel the subscriptions of tenant " + tenantId + ": " + failures);
                    }
                }));
        } catch (RuntimeException runtimeException) {
            throw runtimeException;
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * A checkout opened before the request can outlive a short grace period. Nothing is left to record it in, but the
     * customer must not go on paying.
     */
    private void processPurgedEvent(String payload, String tenantId, Event event) {
        if (!CHECKOUT_SESSION_COMPLETED.equals(event.getType())) {
            log.info("Ignoring webhook event {} of the deleted tenant {}", event.getId(), tenantId);

            return;
        }

        String stripeSubscriptionId = objectMapper.readTree(payload)
            .path("data")
            .path("object")
            .path("subscription")
            .stringValue(null);

        if (stripeSubscriptionId != null) {
            stripeClient.cancelImmediately(stripeSubscriptionId);

            log.info("Cancelled subscription {} that was bought for the deleted tenant {}", stripeSubscriptionId,
                tenantId);
        }
    }

    private String extractTenantId(String payload, String eventType) {
        JsonNode dataObject = objectMapper.readTree(payload)
            .path("data")
            .path("object");

        String tenantId = dataObject.path("metadata")
            .path("tenantId")
            .stringValue(null);

        if (tenantId == null) {
            throw new IllegalStateException(
                "Missing tenantId metadata in " + eventType + " webhook event");
        }

        return tenantId;
    }
}
