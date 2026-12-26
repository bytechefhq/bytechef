import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {useMcpIntegrationInstanceConfigurationsQuery} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

export const useMcpWorkflowIdsByConfigurationId = (): Map<number, Set<string>> => {
    const isTenantAdmin = useIsTenantAdmin();

    const {data: mcpIntegrationInstanceConfigurationsData} = useMcpIntegrationInstanceConfigurationsQuery(undefined, {
        enabled: isTenantAdmin,
    });

    return useMemo(() => {
        const result = new Map<number, Set<string>>();

        const mcpConfigurations =
            mcpIntegrationInstanceConfigurationsData?.mcpIntegrationInstanceConfigurations?.filter(
                (configuration) => configuration != null
            ) || [];

        for (const mcpConfiguration of mcpConfigurations) {
            const configurationId = Number(mcpConfiguration.integrationInstanceConfigurationId);

            const workflowIds =
                mcpConfiguration.mcpIntegrationInstanceConfigurationWorkflows
                    ?.filter((mcpWorkflow) => mcpWorkflow?.integrationInstanceConfigurationWorkflow?.workflowId != null)
                    .map((mcpWorkflow) => mcpWorkflow!.integrationInstanceConfigurationWorkflow!.workflowId!) || [];

            const existingSet = result.get(configurationId) || new Set<string>();

            for (const workflowId of workflowIds) {
                existingSet.add(workflowId);
            }

            result.set(configurationId, existingSet);
        }

        return result;
    }, [mcpIntegrationInstanceConfigurationsData]);
};
