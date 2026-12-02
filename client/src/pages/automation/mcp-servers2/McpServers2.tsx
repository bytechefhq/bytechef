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
import {needsAttention} from '@/pages/automation/servers2/utils/serverStatus';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {McpServer} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useQueryClient} from '@tanstack/react-query';
import {ServerIcon} from 'lucide-react';
import {useEffect, useMemo} from 'react';

import McpServerRow2 from './components/McpServerRow2';
import McpServersListBody from './components/McpServersListBody';
import McpServersPageHeader from './components/McpServersPageHeader';
import {useMcpServerListPage} from './hooks/useMcpServerListPage';
import {useMcpServerWorkflowToolCounts} from './hooks/useMcpServerToolCounts';

const MCP_SERVER_FILTER_TYPES = {component: Type.Component, owner: Type.Project, tag: Type.Tag};

const McpServers2 = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canCreateMcpServer = useHasWorkspaceScope(currentWorkspaceId, 'MCP_CREATE');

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

    const {hasSidebarFilter, isFirstRun, listIsLoading, pageTitle, serverList, showList} = useMcpServerListPage({
        componentDefinitions,
        filterData,
        filterTypes: MCP_SERVER_FILTER_TYPES,
        mcpServers,
        mcpServersError,
        mcpServersIsLoading,
        ownerLabel: 'Project',
        owners: uniqueProjects,
        tags,
        tagsIsLoading,
        workflowToolCounts,
    });

    const visibleMcpServerIds = useMemo(
        () => (listIsLoading ? undefined : serverList.visibleServers.map((visibleServer) => visibleServer.id)),
        [listIsLoading, serverList.visibleServers]
    );

    const {arrivedId: arrivedMcpServerId} = useListArrival({
        itemIds: visibleMcpServerIds,
        itemName: 'MCP server',
        paramName: 'mcpServerId',
    });

    const workflowReadOnlyValue = useMemo(() => ({useGetComponentDefinitionsQuery}), []);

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
                <McpServersPageHeader
                    isFirstRun={isFirstRun}
                    listIsLoading={listIsLoading}
                    newServerButton={
                        canCreateMcpServer && (
                            <McpServerDialog mcpServer={undefined} triggerNode={<Button label="New MCP Server" />} />
                        )
                    }
                    pageTitle={pageTitle}
                    serverCount={mcpServers.length}
                    serverList={serverList}
                    showList={showList}
                />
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
                <McpServersListBody
                    executionSheets={<ProjectDeploymentWorkflowExecutionsSheet />}
                    firstRunEmptyState={
                        <EmptyState
                            actions={
                                canCreateMcpServer && (
                                    <McpServerDialog
                                        mcpServer={undefined}
                                        triggerNode={<Button label="Create MCP Server" />}
                                    />
                                )
                            }
                            description="An MCP server turns component actions and workflows into tools that AI assistants like Claude or Cursor can call, through a single URL."
                            docsLink={{href: MCP_SERVERS_DOCUMENTATION_URL, label: 'How MCP servers work'}}
                            icon={<ServerIcon />}
                            title="Create your first MCP server"
                        >
                            <JourneySteps aria-label="Getting started" steps={MCP_SERVER_STEPS} />
                        </EmptyState>
                    }
                    hasSidebarFilter={hasSidebarFilter}
                    listIsLoading={listIsLoading}
                    renderServer={(serverEntry) => (
                        <McpServerRow2
                            arrived={serverEntry.id === arrivedMcpServerId}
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
                    serverList={serverList}
                    showList={showList}
                    workflowReadOnlyValue={workflowReadOnlyValue}
                />
            </PageLoader>
        </LayoutContainer>
    );
};

export default McpServers2;
