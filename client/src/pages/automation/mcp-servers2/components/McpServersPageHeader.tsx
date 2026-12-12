import ServerListToolbar from '@/pages/automation/servers2/components/ServerListToolbar';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import Header from '@/shared/layout/Header';
import {type ReactNode} from 'react';

import {type McpServerListControlsType} from '../hooks/useMcpServerListPage';

interface McpServersPageHeaderProps {
    isFirstRun: boolean;
    listIsLoading: boolean;
    newServerButton: ReactNode;
    pageTitle: string;
    serverCount: number;
    serverList: McpServerListControlsType;
    showList: boolean;
}

const McpServersPageHeader = ({
    isFirstRun,
    listIsLoading,
    newServerButton,
    pageTitle,
    serverCount,
    serverList,
    showList,
}: McpServersPageHeaderProps) => {
    if (listIsLoading) {
        return <ListHeaderSkeleton />;
    }

    if (isFirstRun) {
        return <Header centerTitle position="main" title="MCP Servers" />;
    }

    return (
        <Header
            centerTitle={true}
            position="main"
            right={
                <div className="flex items-center gap-2">
                    {showList && (
                        <ServerListToolbar
                            onSearchTextChange={serverList.handleSearchTextChange}
                            onSortChange={serverList.handleSortChange}
                            onStatusFilterChange={serverList.handleStatusFilterChange}
                            searchInputRef={serverList.searchInputRef}
                            searchLabel="Search MCP servers"
                            searchText={serverList.searchText}
                            sort={serverList.sort}
                            statusCounts={serverList.statusCounts}
                            statusFilter={serverList.statusFilter}
                            toolsLabel="Tools"
                        />
                    )}

                    {newServerButton}
                </div>
            }
            title={
                <h1 className="flex items-baseline gap-2">
                    <span className="truncate font-semibold">{pageTitle}</span>

                    <span
                        aria-label={`${serverCount} ${serverCount === 1 ? 'MCP server' : 'MCP servers'}`}
                        className="text-base font-medium text-content-neutral-secondary tabular-nums"
                    >
                        {serverCount}
                    </span>
                </h1>
            }
        />
    );
};

export default McpServersPageHeader;
