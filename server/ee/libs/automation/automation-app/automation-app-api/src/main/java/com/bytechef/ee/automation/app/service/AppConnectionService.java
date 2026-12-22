/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppConnectionService {

    AppConnection confirm(long appInstanceId, String bindingKey, ConnectionNeed need, long connectionId);

    Optional<AppConnection> fetchBinding(long appInstanceId, String bindingKey);

    /**
     * The connections confirming accepts for the instance: automation connections in the instance's workspace and
     * environment.
     */
    List<Connection> getBindableConnections(AppInstance appInstance);

    /**
     * Deletes every binding of the instance.
     */
    void deleteBindings(long appInstanceId);

    List<AppConnection> getBindings(long appInstanceId);

    List<AppConnection> getBindingsByConnectionId(long connectionId);

    List<AppConnection> getConfirmedRows(long appInstanceId);

    /**
     * Whether confirming accepts the connection for the instance.
     */
    boolean isBindable(AppInstance appInstance, long connectionId);

    /**
     * Whether confirming accepts the connection for an instance of the workspace and environment.
     */
    boolean isBindable(long workspaceId, Environment environment, long connectionId);

    boolean isConnectionOfComponent(long connectionId, String componentName);

    boolean withdraw(long appInstanceId, String bindingKey, String needHash);
}
