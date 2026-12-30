/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.agui.core.agent.AgentSubscriber;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface TurnAcceptedSubscriber extends AgentSubscriber {

    void onTurnAccepted();
}
