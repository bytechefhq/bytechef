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

package com.bytechef.automation.datasync.exception;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.exception.AbstractErrorType;

/**
 * @author Ivica Cardic
 */
public class DataSyncErrorType extends AbstractErrorType {

    public static final DataSyncErrorType DATA_SYNC_HAS_DEPLOYMENTS = new DataSyncErrorType(100);

    public static final DataSyncErrorType SOURCE_MISSING = new DataSyncErrorType(101);

    public static final DataSyncErrorType DESTINATION_MISSING = new DataSyncErrorType(102);

    public static final DataSyncErrorType ELEMENT_CONNECTION_MISSING = new DataSyncErrorType(103);

    public static final DataSyncErrorType SCHEDULE_EXPRESSION_MISSING = new DataSyncErrorType(104);

    public static final DataSyncErrorType DEPLOYMENT_DISABLED = new DataSyncErrorType(105);

    public static final DataSyncErrorType PROCESSOR_NOT_FIELD_MAPPER = new DataSyncErrorType(106);

    public static final DataSyncErrorType DEPLOYMENT_NOT_OWNED = new DataSyncErrorType(107);

    public static final DataSyncErrorType VERSION_NOT_RESTORABLE = new DataSyncErrorType(108);

    public static final DataSyncErrorType CONNECTION_NOT_IN_WORKSPACE = new DataSyncErrorType(109);

    public static final DataSyncErrorType CONNECTION_COMPONENT_MISMATCH = new DataSyncErrorType(110);

    public static final DataSyncErrorType NAME_ALREADY_EXISTS = new DataSyncErrorType(111);

    public static final DataSyncErrorType ELEMENT_COMPONENT_MISSING = new DataSyncErrorType(112);

    public static final DataSyncErrorType CODE_WORKFLOW_PROJECT = new DataSyncErrorType(113);

    public static final DataSyncErrorType SCHEDULE_EXPRESSION_INVALID = new DataSyncErrorType(114);

    public static final DataSyncErrorType MAPPING_DELETION_NOT_ALLOWED = new DataSyncErrorType(115);

    private DataSyncErrorType(int errorKey) {
        super(DataSyncFacade.class, errorKey);
    }
}
