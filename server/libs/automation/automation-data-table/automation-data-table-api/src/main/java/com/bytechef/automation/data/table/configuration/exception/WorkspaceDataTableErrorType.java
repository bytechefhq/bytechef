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

package com.bytechef.automation.data.table.configuration.exception;

import com.bytechef.exception.AbstractErrorType;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;

/**
 * @author Ivica Cardic
 */
public class WorkspaceDataTableErrorType extends AbstractErrorType {

    public static final WorkspaceDataTableErrorType LIST_DATA_TABLES = new WorkspaceDataTableErrorType(100);
    public static final WorkspaceDataTableErrorType CREATE_DATA_TABLE = new WorkspaceDataTableErrorType(101);
    public static final WorkspaceDataTableErrorType FILE_NOT_FOUND = new WorkspaceDataTableErrorType(102);

    private WorkspaceDataTableErrorType(int errorKey) {
        super(DataTableInfo.class, errorKey);
    }
}
