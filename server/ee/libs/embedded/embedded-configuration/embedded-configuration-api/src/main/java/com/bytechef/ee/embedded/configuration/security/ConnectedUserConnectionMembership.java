/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.security;

import com.bytechef.platform.configuration.domain.Environment;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConnectedUserConnectionMembership {

    Set<Long> getConnectionIds(long connectedUserId, Environment environment);

    Set<Long> getOwnedConnectionIds(long connectedUserId, Environment environment);

    boolean isOwnedByConnectedUser(long connectionId);

    Set<Long> getConnectedUserOwnedConnectionIds(Set<Long> connectionIds);
}
