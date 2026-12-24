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

package com.bytechef.platform.billing.service;

import com.bytechef.platform.billing.domain.BillingSubscription;
import java.util.List;
import java.util.Optional;

/**
 * @author Matija Petanjek
 */
public interface BillingSubscriptionService {

    Optional<BillingSubscription> fetchCurrentSubscription();

    Optional<BillingSubscription> fetchSubscriptionBySubscriptionId(String subscriptionId);

    /**
     * Returns the subscriptions of the tenant that exist at Stripe and are not canceled. There can be more than one,
     * because a completed checkout adds a subscription without ending the previous one.
     */
    List<BillingSubscription> getUncanceledStripeSubscriptions();

    BillingSubscription save(BillingSubscription subscription);
}
