import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import matchesMcpServerUrl from '@/shared/components/mcp-server/utils/matchesMcpServerUrl';
import {
    MCP_CLIENT_COMPONENT_NAME,
    MCP_CLIENT_TOOLS_NAME,
} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {AiAgentElement} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

export interface AgentToolMcpServerI {
    connectionName: string;
    icon?: string;
    title?: string;
}

export default function useAgentToolMcpServer(element: AiAgentElement): AgentToolMcpServerI | undefined {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {catalogEntries} = useMcpServerCatalogTab();

    const isMcpServerTool =
        element.parameters?.componentName === MCP_CLIENT_COMPONENT_NAME &&
        element.parameters?.actionName === MCP_CLIENT_TOOLS_NAME;

    const {data: connections} = useGetWorkspaceConnectionsQuery(
        {
            componentName: MCP_CLIENT_COMPONENT_NAME,
            environmentId: currentEnvironmentId,
            id: currentWorkspaceId!,
        },
        isMcpServerTool && !!currentWorkspaceId
    );

    const connection = isMcpServerTool
        ? connections?.find((workspaceConnection) => String(workspaceConnection.id) === String(element.connectionId))
        : undefined;

    const catalogEntry = connection
        ? catalogEntries.find((entry) => matchesMcpServerUrl(entry.url, connection.connectionParameters?.url))
        : undefined;

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery(
        {actionDefinitions: true},
        !!catalogEntry?.component
    );

    if (!connection) {
        return undefined;
    }

    return {
        connectionName: connection.name,
        icon: componentDefinitions?.find((definition) => definition.name === catalogEntry?.component)?.icon,
        title: catalogEntry?.title,
    };
}
