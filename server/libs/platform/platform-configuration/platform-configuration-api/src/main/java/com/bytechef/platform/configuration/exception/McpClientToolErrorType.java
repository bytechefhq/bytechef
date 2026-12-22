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

package com.bytechef.platform.configuration.exception;

import com.bytechef.exception.AbstractErrorType;
import com.bytechef.platform.configuration.facade.McpClientToolFacade;

/**
 * @author Ivica Cardic
 */
public class McpClientToolErrorType extends AbstractErrorType {

    public static final McpClientToolErrorType CONNECTION_COMPONENT_MISMATCH = new McpClientToolErrorType(100);

    public static final McpClientToolErrorType CONNECTION_MISSING = new McpClientToolErrorType(101);

    public static final McpClientToolErrorType NOT_AN_MCP_CLIENT = new McpClientToolErrorType(102);

    private McpClientToolErrorType(int errorKey) {
        super(McpClientToolFacade.class, errorKey);
    }
}
