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

package com.bytechef.automation.data.table.tool.datatable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.datatable.DataTableQuerySupport.WhereParseException;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DataTableQuerySupportTest {

    private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);

    @Test
    void testResolveLimitCapsAndDefaults() {
        assertThat(DataTableQuerySupport.resolveLimit(null)).isEqualTo(DataTableQuerySupport.MAX_LIMIT);
        assertThat(DataTableQuerySupport.resolveLimit(0)).isEqualTo(DataTableQuerySupport.MAX_LIMIT);
        assertThat(DataTableQuerySupport.resolveLimit(-3)).isEqualTo(DataTableQuerySupport.MAX_LIMIT);
        assertThat(DataTableQuerySupport.resolveLimit(10)).isEqualTo(10);
        assertThat(DataTableQuerySupport.resolveLimit(999)).isEqualTo(DataTableQuerySupport.MAX_LIMIT);
    }

    @Test
    void testQueryRowsThrowsOnMalformedWhere() {
        assertThatExceptionOfType(WhereParseException.class)
            .isThrownBy(
                () -> DataTableQuerySupport.queryRows(workspaceDataTableFacade, 7L, "no operator", 50, 0L));

        verifyNoInteractions(workspaceDataTableFacade);
    }
}
