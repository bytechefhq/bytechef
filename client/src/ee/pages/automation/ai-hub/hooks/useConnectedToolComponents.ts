import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo} from 'react';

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

    const toolComponents = useMemo(
        () =>
            (componentDefinitions ?? [])
                .filter((definition) => (definition.clusterElementsCount?.TOOLS ?? 0) > 0)
                .sort((left, right) => (left.title || left.name).localeCompare(right.title || right.name)),
        [componentDefinitions]
    );

    const connectedToolComponents = useMemo(() => {
        const connectedComponentNames = new Set((connections ?? []).map((connection) => connection.componentName));

        return toolComponents.filter((definition) => connectedComponentNames.has(definition.name));
    }, [connections, toolComponents]);

    return {
        connectedToolComponents,
        errors: [componentDefinitionsError, connectionsError],
        loading: componentDefinitionsLoading || connectionsLoading,
        toolComponents,
    };
};
