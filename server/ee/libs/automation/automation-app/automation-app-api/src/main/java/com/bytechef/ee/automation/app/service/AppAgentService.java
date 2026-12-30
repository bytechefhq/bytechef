/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppAgentService {

    AppAgent confirm(long appInstanceId, String key, AgentNeed need, @Nullable Long projectDeploymentId);

    Optional<AppAgent> fetchBinding(long appInstanceId, String key);

    List<AppAgent> getBindings(long appInstanceId);

    List<AppAgent> getConfirmedRows(long appInstanceId);

    boolean withdraw(long appInstanceId, String key, String needHash);
}
