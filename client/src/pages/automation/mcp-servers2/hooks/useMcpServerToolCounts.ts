import {
    McpProjectsByServerIdDocument,
    McpProjectsByServerIdQuery,
    McpProjectsByServerIdQueryVariables,
    McpServer,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {type QueryObserverResult, useQueries} from '@tanstack/react-query';
import {useCallback, useMemo} from 'react';

export const countMcpComponentTools = (mcpServer: Pick<McpServer, 'mcpComponents'>) =>
    (mcpServer.mcpComponents ?? []).reduce((count, mcpComponent) => count + (mcpComponent?.mcpTools?.length ?? 0), 0);

export const countMcpWorkflowTools = (mcpProjectsData?: McpProjectsByServerIdQuery) =>
    mcpProjectsData
        ? (mcpProjectsData.mcpProjectsByServerId ?? []).reduce(
              (count, mcpProject) =>
                  count +
                  (mcpProject?.mcpProjectWorkflows ?? []).filter((mcpProjectWorkflow) => mcpProjectWorkflow !== null)
                      .length,
              0
          )
        : undefined;

export const useMcpServerWorkflowToolCounts = (mcpServerIds: string[]) => {
    const mcpServerIdsKey = mcpServerIds.join(',');

    const stableMcpServerIds = useMemo(() => (mcpServerIdsKey ? mcpServerIdsKey.split(',') : []), [mcpServerIdsKey]);

    const combine = useCallback(
        (results: QueryObserverResult<McpProjectsByServerIdQuery>[]) =>
            new Map(
                stableMcpServerIds.map((mcpServerId, index) => [
                    mcpServerId,
                    countMcpWorkflowTools(results[index]?.data),
                ])
            ),
        [stableMcpServerIds]
    );

    return useQueries({
        combine,
        queries: stableMcpServerIds.map((mcpServerId) => ({
            queryFn: fetcher<McpProjectsByServerIdQuery, McpProjectsByServerIdQueryVariables>(
                McpProjectsByServerIdDocument,
                {mcpServerId}
            ),
            queryKey: ['mcpProjectsByServerId', {mcpServerId}],
        })),
    });
};
