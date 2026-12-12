import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {MCP_SERVERS_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import {MCP_SERVER_STEPS, Type} from '@/pages/automation/mcp-servers/McpServers';
import McpServerDialog from '@/pages/automation/mcp-servers/components/McpServerDialog';
import McpServersLeftSidebarNav from '@/pages/automation/mcp-servers/components/McpServersLeftSidebarNav';
import useMcpServerList from '@/pages/automation/mcp-servers/components/mcp-server-list/hooks/useMcpServerList';
import useMcpServers from '@/pages/automation/mcp-servers/hooks/useMcpServers';
import ProjectDeploymentWorkflowExecutionsSheet from '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet';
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
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {McpServer} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useQueryClient} from '@tanstack/react-query';
import {FilterXIcon, ServerIcon} from 'lucide-react';
import {useEffect, useMemo} from 'react';

import McpServerRow2 from './components/McpServerRow2';
import {countMcpComponentTools, useMcpServerWorkflowToolCounts} from './hooks/useMcpServerToolCounts';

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
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const {
        allComponentNames,
        componentDefinitions,
        componentDefinitionsIsLoading,
        filterData,
        filteredMcpServers,
        mcpProjectsIsLoading,
        mcpServersError,
        mcpServersIsLoading,
        tags,
        tagsError,
        tagsIsLoading,
        uniqueProjects,
    } = useMcpServers();

    const queryClient = useQueryClient();

    const mcpServers = filteredMcpServers as McpServer[];

    const {createHandleRefresh} = useMcpServerList(mcpServers);

    const {isMcpServerToolsTabEnabled} = useMcpServerCatalogTab();

    const workflowToolCounts = useMcpServerWorkflowToolCounts(mcpServers.map((mcpServer) => mcpServer.id));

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

        if (filterData.id && filterData.type === Type.Project) {
            return uniqueProjects.find((project) => project.id === filterData.id)?.name ?? 'Project';
        }

        if (filterData.id && filterData.type === Type.Tag) {
            const tagName = tags?.find((tag) => tag.id === filterData.id)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All MCP servers';
    }, [componentDefinitions, filterData, tags, uniqueProjects]);

    const newMcpServerButton = (
        <McpServerDialog mcpServer={undefined} triggerNode={<Button label="New MCP Server" />} />
    );

    useEffect(() => {
        return registerPostTurn(Source.MCP_SERVER, () => {
            void queryClient.invalidateQueries({queryKey: ['workspaceMcpServers']});
            void queryClient.invalidateQueries({queryKey: ['mcpProjects']});
            void queryClient.invalidateQueries({queryKey: ['mcpProjectsByServerId']});
        });
    }, [queryClient, registerPostTurn]);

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

                                {newMcpServerButton}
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
                    componentDefinitions={componentDefinitions}
                    componentDefinitionsIsLoading={componentDefinitionsIsLoading}
                    filterData={filterData}
                    mcpProjectsIsLoading={mcpProjectsIsLoading}
                    mcpServersIsLoading={mcpServersIsLoading}
                    tags={tags}
                    tagsIsLoading={tagsIsLoading}
                    uniqueProjects={uniqueProjects}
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
                                <McpServerRow2
                                    key={serverEntry.id}
                                    mcpServer={serverEntry.mcpServer}
                                    mcpServerToolsTabEnabled={isMcpServerToolsTabEnabled}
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

                        <ProjectDeploymentWorkflowExecutionsSheet />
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
                        description="An MCP server turns component actions and workflows into tools that AI assistants like Claude or Cursor can call, through a single URL."
                        docsLink={{href: MCP_SERVERS_DOCUMENTATION_URL, label: 'How MCP servers work'}}
                        icon={<ServerIcon />}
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
