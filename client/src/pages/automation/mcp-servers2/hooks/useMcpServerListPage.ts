import useServerList from '@/pages/automation/servers2/hooks/useServerList';
import {type ServerListEntryI} from '@/pages/automation/servers2/utils/serverStatus';
import {McpServer} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

import {countMcpComponentTools} from './useMcpServerToolCounts';

export interface McpServerEntryI extends ServerListEntryI {
    mcpServer: McpServer;
    workflowToolCount?: number;
}

interface NamedFilterOptionI {
    id?: number | string | null;
    name?: string | null;
}

interface UseMcpServerListPagePropsI {
    componentDefinitions?: {name?: string; title?: string}[];
    filterData: {id?: number | string; type: number};
    filterTypes: {component: number; owner: number; tag: number};
    mcpServers: McpServer[];
    mcpServersError: unknown;
    mcpServersIsLoading: boolean;
    ownerLabel: string;
    owners: NamedFilterOptionI[];
    tags?: NamedFilterOptionI[];
    tagsIsLoading: boolean;
    workflowToolCounts: Map<string, number | undefined>;
}

export const useMcpServerListPage = ({
    componentDefinitions,
    filterData,
    filterTypes,
    mcpServers,
    mcpServersError,
    mcpServersIsLoading,
    ownerLabel,
    owners,
    tags,
    tagsIsLoading,
    workflowToolCounts,
}: UseMcpServerListPagePropsI) => {
    const serverEntries = useMemo(
        () =>
            mcpServers.map((mcpServer): McpServerEntryI => {
                const workflowToolCount = workflowToolCounts.get(mcpServer.id);

                return {
                    enabled: mcpServer.enabled,
                    id: mcpServer.id,
                    lastModifiedDate: mcpServer.lastModifiedDate,
                    mcpServer,
                    name: mcpServer.name,
                    toolCount:
                        workflowToolCount === undefined
                            ? undefined
                            : countMcpComponentTools(mcpServer) + workflowToolCount,
                    workflowToolCount,
                };
            }),
        [mcpServers, workflowToolCounts]
    );

    const serverList = useServerList(serverEntries);

    const hasSidebarFilter = !!filterData.id;
    const listIsLoading = mcpServersIsLoading || tagsIsLoading;
    const isFirstRun = !listIsLoading && !mcpServersError && !hasSidebarFilter && mcpServers.length === 0;
    const showList = !listIsLoading && mcpServers.length > 0;

    const pageTitle = useMemo(() => {
        if (filterData.id && filterData.type === filterTypes.component) {
            return (
                componentDefinitions?.find((componentDefinition) => componentDefinition.name === filterData.id)
                    ?.title ?? 'Component'
            );
        }

        if (filterData.id && filterData.type === filterTypes.owner) {
            return owners.find((owner) => owner.id === filterData.id)?.name ?? ownerLabel;
        }

        if (filterData.id && filterData.type === filterTypes.tag) {
            const tagName = tags?.find((tag) => tag.id === filterData.id)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All MCP servers';
    }, [componentDefinitions, filterData.id, filterData.type, filterTypes, ownerLabel, owners, tags]);

    return {hasSidebarFilter, isFirstRun, listIsLoading, pageTitle, serverList, showList};
};

export type McpServerListControlsType = ReturnType<typeof useServerList<McpServerEntryI>>;
