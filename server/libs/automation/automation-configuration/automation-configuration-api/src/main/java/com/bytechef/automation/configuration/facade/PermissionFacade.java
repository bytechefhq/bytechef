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

package com.bytechef.automation.configuration.facade;

import com.bytechef.platform.configuration.domain.Environment;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Reads the current user's own roles and scopes.
 *
 * @author Ivica Cardic
 */
public interface PermissionFacade {

    Set<String> getMyEmbeddedScopes(@Nullable Environment environment);

    String getMyWorkspaceRole(long workspaceId);

    Set<String> getMyWorkspaceScopes(long workspaceId);

    Set<String> getMyWorkspaceScopes(long workspaceId, Environment environment);
}
