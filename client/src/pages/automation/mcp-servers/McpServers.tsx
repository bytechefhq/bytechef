import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {MCP_SERVERS_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import ProjectDeploymentWorkflowExecutionsSheet from '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {McpServer} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useQueryClient} from '@tanstack/react-query';
import {ServerIcon} from 'lucide-react';
import {useEffect, useMemo} from 'react';

export const MCP_SERVER_STEPS = [
    {
        id: 'createMcpServer',
        label: 'Create an MCP server',
        status: 'current' as const,
    },
    {id: 'addTools', label: 'Add tools', status: 'upcoming' as const},
    {id: 'connectAiClient', label: 'Connect an AI client', status: 'upcoming' as const},
];

import McpServerDialog from './components/McpServerDialog';
import McpServersFilterTitle from './components/McpServersFilterTitle';
import McpServersLeftSidebarNav from './components/McpServersLeftSidebarNav';
import McpServerList from './components/mcp-server-list/McpServerList';
import useMcpServers from './hooks/useMcpServers';

export enum Type {
    Component,
    Project,
    Tag,
}

const McpServers = () => {
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canCreateMcpServer = useHasWorkspaceScope(currentWorkspaceId, 'MCP_CREATE');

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
        validMcpServers,
    } = useMcpServers();

    const queryClient = useQueryClient();

    const initialLoadComplete = useInitialLoadComplete(mcpServersIsLoading || tagsIsLoading);

    const isFirstRun = !mcpServersIsLoading && !tagsIsLoading && !mcpServersError && validMcpServers.length === 0;

    const visibleMcpServerIds = useMemo(
        () =>
            mcpServersIsLoading || tagsIsLoading
                ? undefined
                : (filteredMcpServers as McpServer[]).map((mcpServer) => mcpServer.id),
        [filteredMcpServers, mcpServersIsLoading, tagsIsLoading]
    );

    const {arrivedId: arrivedMcpServerId} = useListArrival({
        itemIds: visibleMcpServerIds,
        itemName: 'MCP server',
        paramName: 'mcpServerId',
    });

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
                <Header
                    centerTitle={true}
                    position="main"
                    right={
                        (validMcpServers.length > 0 || !(mcpServersIsLoading || tagsIsLoading)) && (
                            <div className="flex items-center gap-1">
                                {canCreateMcpServer && validMcpServers.length > 0 && (
                                    <McpServerDialog
                                        mcpServer={undefined}
                                        triggerNode={<Button label="New MCP Server" />}
                                    />
                                )}
                            </div>
                        )
                    }
                    title={
                        validMcpServers.length > 0 ? (
                            <McpServersFilterTitle
                                componentDefinitions={componentDefinitions}
                                filterData={filterData}
                                tags={tags}
                                uniqueProjects={uniqueProjects}
                            />
                        ) : (
                            isFirstRun && 'MCP Servers'
                        )
                    }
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
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[mcpServersError, tagsError]} loading={mcpServersIsLoading || tagsIsLoading}>
                {filteredMcpServers.length > 0 ? (
                    <WorkflowReadOnlyProvider value={{useGetComponentDefinitionsQuery}}>
                        <McpServerList
                            arrivedMcpServerId={arrivedMcpServerId}
                            mcpServers={filteredMcpServers as McpServer[]}
                            tags={tags}
                        />

                        <ProjectDeploymentWorkflowExecutionsSheet />
                    </WorkflowReadOnlyProvider>
                ) : validMcpServers.length > 0 ? (
                    <EmptyFilterResult entityName="MCP servers" entityTitle="MCP Servers" />
                ) : (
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
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default McpServers;
