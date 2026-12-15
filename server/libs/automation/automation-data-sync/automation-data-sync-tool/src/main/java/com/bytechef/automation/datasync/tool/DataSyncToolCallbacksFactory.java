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

package com.bytechef.automation.datasync.tool;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public class DataSyncToolCallbacksFactory {

    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public DataSyncToolCallbacksFactory(DataSyncFacade dataSyncFacade) {
        this.dataSyncFacade = dataSyncFacade;
    }

    public List<ToolCallback> readToolCallbacks() {
        return List.of(new ListDataSyncsToolCallback(dataSyncFacade), new GetDataSyncToolCallback(dataSyncFacade));
    }
}
