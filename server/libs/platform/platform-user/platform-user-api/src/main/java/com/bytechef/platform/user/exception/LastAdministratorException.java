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

package com.bytechef.platform.user.exception;

import com.bytechef.exception.ConfigurationException;

/**
 * Thrown when a change would leave the organization without an active administrator.
 *
 * @author Ivica Cardic
 */
public class LastAdministratorException extends ConfigurationException {

    public LastAdministratorException() {
        super("The organization needs at least one active administrator", UserErrorType.LAST_ADMINISTRATOR);
    }
}
