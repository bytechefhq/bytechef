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

package com.bytechef.ai.copilot.subagent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SubAgentAskChannelRelayTest {

    private static final String ASK_PAYLOAD = "{\"kind\":\"ask-user-question\"}";

    @Test
    void testOfferedPayloadIsVisibleWithinTheChannel() {
        String result = SubAgentAskChannelRelay.runInChannel(() -> {
            SubAgentAskChannelRelay.offer(ASK_PAYLOAD);

            return SubAgentAskChannelRelay.pending();
        });

        assertThat(result).isEqualTo(ASK_PAYLOAD);
    }

    @Test
    void testSecondOfferInOneDelegationIsRejected() {
        Boolean secondOfferAccepted = SubAgentAskChannelRelay.runInChannel(() -> {
            SubAgentAskChannelRelay.offer(ASK_PAYLOAD);

            return SubAgentAskChannelRelay.offer(ASK_PAYLOAD);
        });

        assertThat(secondOfferAccepted).isFalse();
    }

    @Test
    void testFirstOfferSurvivesARejectedSecondOffer() {
        String result = SubAgentAskChannelRelay.runInChannel(() -> {
            SubAgentAskChannelRelay.offer(ASK_PAYLOAD);
            SubAgentAskChannelRelay.offer("{\"kind\":\"ask-user-question\",\"questions\":[\"second\"]}");

            return SubAgentAskChannelRelay.pending();
        });

        assertThat(result).isEqualTo(ASK_PAYLOAD);
    }

    @Test
    void testOfferOutsideAChannelIsIgnored() {
        assertThat(SubAgentAskChannelRelay.offer(ASK_PAYLOAD)).isFalse();
        assertThat(SubAgentAskChannelRelay.pending()).isNull();
    }

    @Test
    void testNestedChannelsRestoreTheOuterBinding() {
        String outerPending = SubAgentAskChannelRelay.runInChannel(() -> {
            SubAgentAskChannelRelay.offer("outer");

            SubAgentAskChannelRelay.runInChannel(() -> {
                SubAgentAskChannelRelay.offer("inner");

                return null;
            });

            return SubAgentAskChannelRelay.pending();
        });

        assertThat(outerPending).isEqualTo("outer");
    }

    @Test
    void testChannelIsUnboundAfterTheSupplierReturns() {
        SubAgentAskChannelRelay.runInChannel(() -> SubAgentAskChannelRelay.offer(ASK_PAYLOAD));

        assertThat(SubAgentAskChannelRelay.pending()).isNull();
    }

    @Test
    void testChannelIsUnboundAfterTheSupplierThrows() {
        try {
            SubAgentAskChannelRelay.runInChannel(() -> {
                SubAgentAskChannelRelay.offer(ASK_PAYLOAD);

                throw new IllegalStateException("specialist blew up");
            });
        } catch (IllegalStateException exception) {
            assertThat(exception).hasMessage("specialist blew up");
        }

        assertThat(SubAgentAskChannelRelay.pending()).isNull();
    }
}
