import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import matchesMcpServerUrl from '@/shared/components/mcp-server/utils/matchesMcpServerUrl';
import {MCP_CLIENT_COMPONENT_NAME} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo} from 'react';

export interface ConnectedMcpServerI {
    connectionId: number;
    icon?: string;
    title: string;
}

export const useConnectedToolComponents = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {
        data: componentDefinitions,
        error: componentDefinitionsError,
        isLoading: componentDefinitionsLoading,
    } = useGetComponentDefinitionsQuery({connectionDefinitions: true});

    const {
        data: connections,
        error: connectionsError,
        isLoading: connectionsLoading,
    } = useGetWorkspaceConnectionsQuery(
        {environmentId: currentEnvironmentId, id: currentWorkspaceId!},
        currentWorkspaceId != null
    );

    const {catalogEntries} = useMcpServerCatalogTab();

    const toolComponents = useMemo(
        () =>
            (componentDefinitions ?? [])
                .filter(
                    (definition) =>
                        definition.name !== MCP_CLIENT_COMPONENT_NAME &&
                        (definition.clusterElementsCount?.TOOLS ?? 0) > 0
                )
                .sort((left, right) => (left.title || left.name).localeCompare(right.title || right.name)),
        [componentDefinitions]
    );

    const connectedToolComponents = useMemo(() => {
        const connectedComponentNames = new Set((connections ?? []).map((connection) => connection.componentName));

        return toolComponents.filter((definition) => connectedComponentNames.has(definition.name));
    }, [connections, toolComponents]);

    const mcpServers = useMemo<ConnectedMcpServerI[]>(
        () =>
            (connections ?? [])
                .filter((connection) => connection.componentName === MCP_CLIENT_COMPONENT_NAME && connection.id != null)
                .map((connection) => {
                    const catalogEntry = catalogEntries.find((entry) =>
                        matchesMcpServerUrl(entry.url, connection.connectionParameters?.url)
                    );

                    return {
                        connectionId: connection.id!,
                        icon: componentDefinitions?.find(
                            (definition) => definition.name === (catalogEntry?.component ?? MCP_CLIENT_COMPONENT_NAME)
                        )?.icon,
                        title: connection.name,
                    };
                })
                .sort((left, right) => left.title.localeCompare(right.title)),
        [catalogEntries, componentDefinitions, connections]
    );

    return {
        connectedToolComponents,
        errors: [componentDefinitionsError, connectionsError],
        loading: componentDefinitionsLoading || connectionsLoading,
        mcpServers,
        toolComponents,
    };
};
