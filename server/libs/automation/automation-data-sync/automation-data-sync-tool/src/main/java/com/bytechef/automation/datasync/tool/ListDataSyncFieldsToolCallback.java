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

import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireDataSyncId;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireSideKind;

import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.AbstractException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class ListDataSyncFieldsToolCallback
    extends AbstractDataSyncToolCallback<ListDataSyncFieldsToolCallback.ListDataSyncFieldsInput> {

    static final String TOOL_NAME = "listDataSyncFields";

    private static final String DESCRIPTION = """
        List the fields of the source or the destination of a Data Sync, such as the fields of an Airtable table or
        the header of a file. Call it once per side before setDataSyncMapping and use the returned names unchanged.
        The side must already be set with its connection and parameters. A database destination returns only the
        columns listed in its columns parameter: when the array is empty there, ask the user for the columns and set
        them with updateDataSyncElement first. Returns a JSON array of {name, label}. For any other side an empty
        array means the fields cannot be detected: ask the user for the field names and pass them to
        setDataSyncMapping directly, never guess them.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "dataSyncId": {"type": "integer", "description": "Data Sync id from listDataSyncs"},
                "kind": {"type": "string", "enum": ["SOURCE", "DESTINATION"], "description": "Side of the Data Sync"}
            },
            "required": ["dataSyncId", "kind"]
        }""";

    private static final Logger log = LoggerFactory.getLogger(ListDataSyncFieldsToolCallback.class);

    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    ListDataSyncFieldsToolCallback(DataSyncFacade dataSyncFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, ListDataSyncFieldsInput.class);

        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(ListDataSyncFieldsInput input, @Nullable ToolContext toolContext) {
        long dataSyncId = requireDataSyncId(input.dataSyncId(), dataSyncFacade, toolContext);
        Kind kind = requireSideKind(input.kind());

        try {
            return dataSyncFacade.getDataSyncElementFields(dataSyncId, kind);
        } catch (AbstractException | ProviderException exception) {
            if (exception.getCause() == null && exception instanceof AbstractException) {
                throw exception;
            }

            log.warn("Reading the {} fields of Data Sync {} failed", kind, dataSyncId, exception);

            throw new IllegalArgumentException(
                "The " + kind + " fields could not be read. " + toAdvice(exception), exception);
        }
    }

    private static String toAdvice(Throwable throwable) {
        if (ProviderException.isRetryable(throwable)) {
            return "The connected system is busy or limits requests: change nothing and try again later.";
        }

        Integer statusCode = fetchStatusCode(throwable);

        if (statusCode != null && (statusCode == 401 || statusCode == 403)) {
            return "The connected system refused the connection: ask the user to reconnect it or to check its access " +
                "rights.";
        }

        if (statusCode != null && statusCode == 404) {
            return "Something its parameters point to, such as a table, does not exist: check them with getDataSync " +
                "and ask the user for the right value.";
        }

        return "Check its connection and parameters with getDataSync, or ask the user for the field names.";
    }

    private static @Nullable Integer fetchStatusCode(Throwable throwable) {
        Throwable current = throwable;

        while (current != null) {
            if (current instanceof ProviderException providerException && providerException.getStatusCode() != null) {
                return providerException.getStatusCode();
            }

            current = current.getCause();
        }

        return null;
    }

    record ListDataSyncFieldsInput(@Nullable Long dataSyncId, @Nullable Kind kind) {
    }
}
