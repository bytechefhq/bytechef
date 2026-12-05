import {ClusterElementContextI} from '@/pages/platform/workflow-editor/components/properties/ClusterElementContext';
import {useClusterElementOptionsQuery} from '@/shared/middleware/graphql';

interface UseClusterElementContextOptionsQueryPropsI {
    clusterElementContext: ClusterElementContextI | null;
    enabled: boolean;
    inputParameters?: Record<string, unknown>;
    lookupDependsOnPaths?: string[];
    lookupDependsOnValues?: unknown[];
    propertyName: string;
}

const useClusterElementContextOptionsQuery = ({
    clusterElementContext,
    enabled,
    inputParameters,
    lookupDependsOnPaths,
    lookupDependsOnValues,
    propertyName,
}: UseClusterElementContextOptionsQueryPropsI) =>
    useClusterElementOptionsQuery(
        {
            clusterElementName: clusterElementContext?.clusterElementName || '',
            componentName: clusterElementContext?.componentName || '',
            componentVersion: clusterElementContext?.componentVersion || 0,
            connectionId: clusterElementContext?.connectionId,
            inputParameters,
            lookupDependsOnPaths: lookupDependsOnPaths || [],
            mcpComponentId: clusterElementContext?.mcpComponentId,
            mcpServerId: clusterElementContext?.mcpServerId,
            propertyName,
        },
        {
            enabled,
            queryKey: [
                'clusterElementOptions',
                {
                    clusterElementName: clusterElementContext?.clusterElementName,
                    componentName: clusterElementContext?.componentName,
                    componentVersion: clusterElementContext?.componentVersion,
                    connectionId: clusterElementContext?.connectionId,
                    lookupDependsOnValues,
                    mcpComponentId: clusterElementContext?.mcpComponentId,
                    mcpServerId: clusterElementContext?.mcpServerId,
                    propertyName,
                },
            ],
        }
    );

export default useClusterElementContextOptionsQuery;
