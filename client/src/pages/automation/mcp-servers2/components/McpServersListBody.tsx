import EmptyState from '@/components/EmptyState/EmptyState';
import ServerList from '@/pages/automation/servers2/components/ServerList';
import ServerListSkeleton from '@/pages/automation/servers2/components/ServerListSkeleton';
import {type ServerStatusFilterType} from '@/pages/automation/servers2/utils/serverStatus';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import {FilterXIcon} from 'lucide-react';
import {type ComponentProps, type ReactNode} from 'react';

import {type McpServerEntryI, type McpServerListControlsType} from '../hooks/useMcpServerListPage';

const EMPTY_STATUS_MESSAGES: Record<ServerStatusFilterType, string> = {
    all: 'No MCP servers.',
    attention: 'Every enabled MCP server has tools.',
    disabled: 'No MCP server is disabled.',
    enabled: 'No MCP server is enabled.',
};

interface McpServersListBodyProps {
    executionSheets: ReactNode;
    firstRunEmptyState: ReactNode;
    hasSidebarFilter: boolean;
    listIsLoading: boolean;
    renderServer: (serverEntry: McpServerEntryI) => ReactNode;
    serverList: McpServerListControlsType;
    showList: boolean;
    workflowReadOnlyValue: ComponentProps<typeof WorkflowReadOnlyProvider>['value'];
}

const McpServersListBody = ({
    executionSheets,
    firstRunEmptyState,
    hasSidebarFilter,
    listIsLoading,
    renderServer,
    serverList,
    showList,
    workflowReadOnlyValue,
}: McpServersListBodyProps) => {
    if (listIsLoading) {
        return <ServerListSkeleton label="Loading MCP servers" toolsLabel="Tools" />;
    }

    if (showList) {
        return (
            <WorkflowReadOnlyProvider value={workflowReadOnlyValue}>
                <ServerList
                    emptyStatusMessages={EMPTY_STATUS_MESSAGES}
                    listLabel="MCP servers"
                    listSearchText={serverList.listSearchText}
                    onClearListFilters={serverList.handleClearListFilters}
                    onColumnSortClick={serverList.handleColumnSortClick}
                    renderServer={renderServer}
                    servers={serverList.visibleServers}
                    sort={serverList.sort}
                    statusFilter={serverList.statusFilter}
                    toolsLabel="Tools"
                />

                {executionSheets}
            </WorkflowReadOnlyProvider>
        );
    }

    if (hasSidebarFilter) {
        return (
            <EmptyState description="Try a different filter." icon={<FilterXIcon />} title="No matching MCP servers" />
        );
    }

    return firstRunEmptyState;
};

export default McpServersListBody;
