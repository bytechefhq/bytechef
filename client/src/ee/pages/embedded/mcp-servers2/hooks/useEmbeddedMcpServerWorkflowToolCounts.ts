import {
    McpAutomationProjectConfigurationsByServerIdDocument,
    McpAutomationProjectConfigurationsByServerIdQuery,
    McpAutomationProjectConfigurationsByServerIdQueryVariables,
    McpIntegrationInstanceConfigurationsByServerIdDocument,
    McpIntegrationInstanceConfigurationsByServerIdQuery,
    McpIntegrationInstanceConfigurationsByServerIdQueryVariables,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {type QueryObserverResult, useQueries} from '@tanstack/react-query';
import {useCallback, useMemo} from 'react';

type WorkflowToolQueryResultType = QueryObserverResult<
    McpAutomationProjectConfigurationsByServerIdQuery | McpIntegrationInstanceConfigurationsByServerIdQuery
>;

export const countIntegrationWorkflowTools = (data?: McpIntegrationInstanceConfigurationsByServerIdQuery) =>
    data
        ? (data.mcpIntegrationInstanceConfigurationsByServerId ?? []).reduce(
              (count, mcpIntegrationInstanceConfiguration) =>
                  count +
                  (mcpIntegrationInstanceConfiguration?.mcpIntegrationInstanceConfigurationWorkflows ?? []).filter(
                      (workflow) => workflow !== null
                  ).length,
              0
          )
        : undefined;

export const countAutomationWorkflowTools = (data?: McpAutomationProjectConfigurationsByServerIdQuery) =>
    data
        ? (data.mcpAutomationProjectConfigurationsByServerId ?? []).reduce(
              (count, mcpAutomationProjectConfiguration) => count + mcpAutomationProjectConfiguration.workflows.length,
              0
          )
        : undefined;

export const useEmbeddedMcpServerWorkflowToolCounts = (mcpServerIds: string[]) => {
    const mcpServerIdsKey = mcpServerIds.join(',');

    const stableMcpServerIds = useMemo(() => (mcpServerIdsKey ? mcpServerIdsKey.split(',') : []), [mcpServerIdsKey]);

    const combine = useCallback(
        (results: WorkflowToolQueryResultType[]) =>
            new Map(
                stableMcpServerIds.map((mcpServerId, index) => {
                    const integrationToolCount = countIntegrationWorkflowTools(
                        results[index * 2]?.data as McpIntegrationInstanceConfigurationsByServerIdQuery | undefined
                    );
                    const automationToolCount = countAutomationWorkflowTools(
                        results[index * 2 + 1]?.data as McpAutomationProjectConfigurationsByServerIdQuery | undefined
                    );

                    return [
                        mcpServerId,
                        integrationToolCount === undefined || automationToolCount === undefined
                            ? undefined
                            : integrationToolCount + automationToolCount,
                    ];
                })
            ),
        [stableMcpServerIds]
    );

    return useQueries({
        combine,
        queries: stableMcpServerIds.flatMap((mcpServerId) => [
            {
                queryFn: fetcher<
                    McpIntegrationInstanceConfigurationsByServerIdQuery,
                    McpIntegrationInstanceConfigurationsByServerIdQueryVariables
                >(McpIntegrationInstanceConfigurationsByServerIdDocument, {mcpServerId}),
                queryKey: ['mcpIntegrationInstanceConfigurationsByServerId', {mcpServerId}],
            },
            {
                queryFn: fetcher<
                    McpAutomationProjectConfigurationsByServerIdQuery,
                    McpAutomationProjectConfigurationsByServerIdQueryVariables
                >(McpAutomationProjectConfigurationsByServerIdDocument, {mcpServerId}),
                queryKey: ['mcpAutomationProjectConfigurationsByServerId', {mcpServerId}],
            },
        ]),
    });
};
