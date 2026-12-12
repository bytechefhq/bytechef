import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import AutomationExecutionsSheet from '@/ee/pages/embedded/automations/components/automation-executions-sheet/AutomationExecutionsSheet';
import IntegrationInstanceConfigurationWorkflowExecutionsSheet from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet';
import {MCP_SERVER_STEPS, Type} from '@/ee/pages/embedded/mcp-servers/McpServers';
import McpServerDialog from '@/ee/pages/embedded/mcp-servers/components/McpServerDialog';
import McpServersLeftSidebarNav from '@/ee/pages/embedded/mcp-servers/components/McpServersLeftSidebarNav';
import useMcpServerList from '@/ee/pages/embedded/mcp-servers/components/mcp-server-list/hooks/useMcpServerList';
import useMcpServers from '@/ee/pages/embedded/mcp-servers/hooks/useMcpServers';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {countMcpComponentTools} from '@/pages/automation/mcp-servers2/hooks/useMcpServerToolCounts';
import ServerList from '@/pages/automation/servers2/components/ServerList';
import ServerListSkeleton from '@/pages/automation/servers2/components/ServerListSkeleton';
import ServerListToolbar from '@/pages/automation/servers2/components/ServerListToolbar';
import useServerList from '@/pages/automation/servers2/hooks/useServerList';
import {
    type ServerListEntryI,
    type ServerStatusFilterType,
    needsAttention,
} from '@/pages/automation/servers2/utils/serverStatus';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {McpServer} from '@/shared/middleware/graphql';
import {FilterXIcon, ServerIcon} from 'lucide-react';
import {useMemo} from 'react';

import McpServerRow from './components/McpServerRow';
import {useEmbeddedMcpServerWorkflowToolCounts} from './hooks/useEmbeddedMcpServerWorkflowToolCounts';

const EMPTY_STATUS_MESSAGES: Record<ServerStatusFilterType, string> = {
    all: 'No MCP servers.',
    attention: 'Every enabled MCP server has tools.',
    disabled: 'No MCP server is disabled.',
    enabled: 'No MCP server is enabled.',
};

interface McpServerEntryI extends ServerListEntryI {
    mcpServer: McpServer;
    workflowToolCount?: number;
}

const McpServers2 = () => {
    const {
        allComponentNames,
        componentDefinitions,
        filterData,
        filteredMcpServers,
        mcpServersError,
        mcpServersIsLoading,
        tags,
        tagsError,
        tagsIsLoading,
        uniqueIntegrations,
        validMcpServerIds,
    } = useMcpServers();

    const environmentScopeNote = useEnvironmentScopeNote();

    const mcpServers = filteredMcpServers as McpServer[];

    const {createHandleRefresh} = useMcpServerList(mcpServers);

    const workflowToolCounts = useEmbeddedMcpServerWorkflowToolCounts(mcpServers.map((mcpServer) => mcpServer.id));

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

    const {
        handleClearListFilters,
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        handleStatusFilterChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        statusCounts,
        statusFilter,
        visibleServers,
    } = useServerList(serverEntries);

    const workflowReadOnlyValue = useMemo(() => ({useGetComponentDefinitionsQuery}), []);

    const hasSidebarFilter = !!filterData.id;
    const listIsLoading = mcpServersIsLoading || tagsIsLoading;
    const isFirstRun = !listIsLoading && !mcpServersError && !hasSidebarFilter && mcpServers.length === 0;
    const showList = !listIsLoading && mcpServers.length > 0;

    const pageTitle = useMemo(() => {
        if (filterData.id && filterData.type === Type.Component) {
            return (
                componentDefinitions?.find((componentDefinition) => componentDefinition.name === filterData.id)
                    ?.title ?? 'Component'
            );
        }

        if (filterData.id && filterData.type === Type.Integration) {
            return uniqueIntegrations.find((integration) => integration.id === filterData.id)?.name ?? 'Integration';
        }

        if (filterData.id && filterData.type === Type.Tag) {
            const tagName = tags?.find((tag) => tag.id === filterData.id)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All MCP servers';
    }, [componentDefinitions, filterData, tags, uniqueIntegrations]);

    return (
        <LayoutContainer
            header={
                listIsLoading ? (
                    <ListHeaderSkeleton />
                ) : isFirstRun ? (
                    <Header centerTitle position="main" title="MCP Servers" />
                ) : (
                    <Header
                        centerTitle={true}
                        position="main"
                        right={
                            <div className="flex items-center gap-2">
                                {showList && (
                                    <ServerListToolbar
                                        onSearchTextChange={handleSearchTextChange}
                                        onSortChange={handleSortChange}
                                        onStatusFilterChange={handleStatusFilterChange}
                                        searchInputRef={searchInputRef}
                                        searchLabel="Search MCP servers"
                                        searchText={searchText}
                                        sort={sort}
                                        statusCounts={statusCounts}
                                        statusFilter={statusFilter}
                                        toolsLabel="Tools"
                                    />
                                )}

                                <McpServerDialog
                                    mcpServer={undefined}
                                    triggerNode={<Button label="New MCP Server" />}
                                />
                            </div>
                        }
                        title={
                            <h1 className="flex items-baseline gap-2">
                                <span className="truncate font-semibold">{pageTitle}</span>

                                <span
                                    aria-label={`${mcpServers.length} ${mcpServers.length === 1 ? 'MCP server' : 'MCP servers'}`}
                                    className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                >
                                    {mcpServers.length}
                                </span>
                            </h1>
                        }
                    />
                )
            }
            leftSidebarBody={
                <McpServersLeftSidebarNav
                    allComponentNames={allComponentNames}
                    mcpServersIsLoading={mcpServersIsLoading}
                    validMcpServerIds={validMcpServerIds}
                />
            }
            leftSidebarHeader={<Header position="sidebar" title="MCP Servers" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[mcpServersError, tagsError]} loading={false}>
                {listIsLoading ? (
                    <ServerListSkeleton label="Loading MCP servers" toolsLabel="Tools" />
                ) : showList ? (
                    <WorkflowReadOnlyProvider value={workflowReadOnlyValue}>
                        <ServerList
                            emptyStatusMessages={EMPTY_STATUS_MESSAGES}
                            listLabel="MCP servers"
                            listSearchText={listSearchText}
                            onClearListFilters={handleClearListFilters}
                            onColumnSortClick={handleColumnSortClick}
                            renderServer={(serverEntry: McpServerEntryI) => (
                                <McpServerRow
                                    key={serverEntry.id}
                                    mcpServer={serverEntry.mcpServer}
                                    needsAttention={needsAttention(serverEntry)}
                                    onRefresh={createHandleRefresh(serverEntry.id)}
                                    tags={tags}
                                    toolCount={serverEntry.toolCount}
                                    workflowToolCount={serverEntry.workflowToolCount}
                                />
                            )}
                            servers={visibleServers}
                            sort={sort}
                            statusFilter={statusFilter}
                            toolsLabel="Tools"
                        />

                        <IntegrationInstanceConfigurationWorkflowExecutionsSheet />

                        <AutomationExecutionsSheet />
                    </WorkflowReadOnlyProvider>
                ) : hasSidebarFilter ? (
                    <EmptyState
                        description="Try a different filter."
                        icon={<FilterXIcon />}
                        title="No matching MCP servers"
                    />
                ) : (
                    <EmptyState
                        actions={
                            <McpServerDialog mcpServer={undefined} triggerNode={<Button label="Create MCP Server" />} />
                        }
                        description="An MCP server lets the AI agents you build call tools for your connected users. You choose which component actions and integration workflows it exposes as tools."
                        icon={<ServerIcon />}
                        note={environmentScopeNote}
                        title="Create your first MCP server"
                    >
                        <JourneySteps aria-label="Getting started" steps={MCP_SERVER_STEPS} />
                    </EmptyState>
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default McpServers2;
