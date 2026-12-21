import {type ReactNode, useEffect} from 'react';
import isEqual from 'react-fast-compare';

import McpToolPermissionsPanel from './McpToolPermissionsPanel';
import {
    type McpClientToolI,
    type McpToolParametersType,
    getStringArray,
    isMcpPermissionsMode,
    withKnownReadOnlyTools,
} from './utils/mcpToolPermissions';

interface McpClientToolsQueryResultI {
    data?: McpClientToolI[];
    error: unknown;
    isLoading: boolean;
}

export interface McpToolPermissionsFieldProps {
    askAvailable: boolean;
    connectionId?: number | string | null;
    gated?: boolean;
    isNew?: boolean;
    notice?: ReactNode;
    onChange: (parameters: McpToolParametersType) => void;
    parameters: McpToolParametersType;
    query: McpClientToolsQueryResultI;
}

const getListError = (connectionId: number | string | null | undefined, error: unknown) => {
    if (!connectionId) {
        return 'Select a connection to see the tools of this server.';
    }

    if (!error) {
        return undefined;
    }

    const reason = error instanceof Error && error.message ? `: ${error.message}` : '.';

    return `The tools of this server could not be listed${reason}`;
};

const McpToolPermissionsField = ({
    askAvailable,
    connectionId,
    gated,
    isNew = false,
    notice,
    onChange,
    parameters,
    query,
}: McpToolPermissionsFieldProps) => {
    const {data, error, isLoading} = query;

    const tools = connectionId && !error ? data : undefined;

    useEffect(() => {
        if (!isNew || !tools || !isMcpPermissionsMode(parameters)) {
            return;
        }

        const currentParameters = withKnownReadOnlyTools(parameters, tools);

        if (!isEqual(currentParameters.knownReadOnlyTools, getStringArray(parameters.knownReadOnlyTools))) {
            onChange(currentParameters);
        }
    }, [isNew, onChange, parameters, tools]);

    return (
        <McpToolPermissionsPanel
            askAvailable={askAvailable}
            error={getListError(connectionId, error)}
            gated={gated}
            loading={!!connectionId && isLoading}
            notice={notice}
            onChange={onChange}
            parameters={parameters}
            tools={tools}
        />
    );
};

export default McpToolPermissionsField;
