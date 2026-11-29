import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {MCP_CLIENT_COMPONENT_NAME} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo} from 'react';

export default function useMcpServerToolConnectionNames(enabled: boolean): Map<string, string> {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data: connections} = useGetWorkspaceConnectionsQuery(
        {
            componentName: MCP_CLIENT_COMPONENT_NAME,
            environmentId: currentEnvironmentId,
            id: currentWorkspaceId!,
        },
        enabled && !!currentWorkspaceId
    );

    return useMemo(
        () =>
            new Map(
                (connections ?? [])
                    .filter((connection) => connection.id != null)
                    .map((connection) => [String(connection.id), connection.name])
            ),
        [connections]
    );
}
