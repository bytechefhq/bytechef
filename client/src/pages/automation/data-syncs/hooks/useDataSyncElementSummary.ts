import {elementKindKey} from '@/pages/automation/data-syncs/utils/dataSyncElements';
import formatParameterValue from '@/pages/automation/data-syncs/utils/formatParameterValue';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {convertNameToSnakeCase} from '@/pages/platform/cluster-element-editor/utils/clusterElementsUtils';
import {
    ComponentOperationType,
    type DataSyncElement,
    useClusterElementDefinitionQuery,
} from '@/shared/middleware/graphql';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import useFormDisplayConditions from '@/shared/queries/platform/useFormDisplayConditions';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {PropertyAllType} from '@/shared/types';
import {useMemo} from 'react';

export interface SummaryRowI {
    label: string;
    value: string;
}

export default function useDataSyncElementSummary(element: DataSyncElement): SummaryRowI[] {
    const {componentName, componentVersion, connectionId, kind, operationName} = element;

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {data: componentDefinition} = useGetComponentDefinitionQuery({componentName, componentVersion});

    const {data: clusterElementDefinitionData} = useClusterElementDefinitionQuery({
        clusterElementName: operationName,
        componentName,
        componentVersion,
    });

    const {data: connections, isSuccess: connectionsLoaded} = useGetWorkspaceConnectionsQuery(
        {componentName, environmentId: currentEnvironmentId ?? undefined, id: currentWorkspaceId!},
        currentWorkspaceId != null
    );

    const parameters = useMemo(() => (element.parameters ?? {}) as Record<string, unknown>, [element.parameters]);

    const {displayConditions, isEvaluating} = useFormDisplayConditions({
        componentName,
        componentVersion,
        operationName,
        operationType: ComponentOperationType.ClusterElement,
        parameters,
    });

    return useMemo(() => {
        const operation = componentDefinition?.clusterElements?.find(
            (clusterElement) =>
                clusterElement.name === operationName &&
                clusterElement.type === convertNameToSnakeCase(elementKindKey(kind))
        );

        const rows: SummaryRowI[] = [
            {label: 'Component', value: componentDefinition?.title || componentName},
            {label: 'Operation', value: operation?.title || operationName},
        ];

        if (connectionId != null) {
            const connection = connections?.find(({id}) => String(id) === String(connectionId));

            if (connection || connectionsLoaded) {
                rows.push({label: 'Connection', value: connection?.name ?? 'Not available'});
            }
        } else if (componentDefinition?.connection) {
            rows.push({label: 'Connection', value: 'Not selected'});
        }

        if (isEvaluating) {
            return rows;
        }

        const properties = (clusterElementDefinitionData?.clusterElementDefinition?.properties ??
            []) as unknown as PropertyAllType[];

        for (const property of properties) {
            const {displayCondition, hidden, label, name} = property;

            if (!name || hidden || (displayCondition && displayConditions && !displayConditions[displayCondition])) {
                continue;
            }

            const value = formatParameterValue(property, parameters[name]);

            if (value) {
                rows.push({label: label || name, value});
            }
        }

        return rows;
    }, [
        clusterElementDefinitionData,
        componentDefinition,
        componentName,
        connectionId,
        connections,
        connectionsLoaded,
        displayConditions,
        isEvaluating,
        kind,
        operationName,
        parameters,
    ]);
}
