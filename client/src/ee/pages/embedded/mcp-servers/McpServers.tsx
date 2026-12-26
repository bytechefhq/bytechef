import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import AutomationExecutionsSheet from '@/ee/pages/embedded/automations/components/automation-executions-sheet/AutomationExecutionsSheet';
import {EMBEDDED_MCP_SERVERS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import IntegrationInstanceConfigurationWorkflowExecutionsSheet from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {McpServer} from '@/shared/middleware/graphql';
import {ServerIcon} from 'lucide-react';
import {useMemo} from 'react';

import McpServerDialog from './components/McpServerDialog';
import McpServersFilterTitle from './components/McpServersFilterTitle';
import McpServersLeftSidebarNav from './components/McpServersLeftSidebarNav';
import McpServerList from './components/mcp-server-list/McpServerList';
import useMcpServers from './hooks/useMcpServers';

export enum Type {
    Component,
    Integration,
    Tag,
}

export const MCP_SERVER_STEPS = [
    {id: 'createMcpServer', label: 'Create an MCP server', status: 'current' as const},
    {id: 'addTools', label: 'Add tools', status: 'upcoming' as const},
    {id: 'connectAiAgent', label: 'Connect an AI agent', status: 'upcoming' as const},
];

const McpServers = () => {
    const canCreateMcpServer = useHasEmbeddedScope('MCP_CREATE');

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
        validMcpServers,
    } = useMcpServers();

    const environmentScopeNote = useEnvironmentScopeNote();

    const hasActiveFilter = filterData.id !== undefined;

    const initialLoadComplete = useInitialLoadComplete(mcpServersIsLoading);

    const filteredMcpServerIds = useMemo(
        () => (mcpServersIsLoading ? undefined : filteredMcpServers.map((mcpServer) => mcpServer.id)),
        [filteredMcpServers, mcpServersIsLoading]
    );

    const {arrivedId: arrivedMcpServerId} = useListArrival({
        itemIds: filteredMcpServerIds,
        itemName: 'MCP server',
        paramName: 'mcpServerId',
    });

    const isFirstRun = !mcpServersIsLoading && !hasActiveFilter && validMcpServers.length === 0;

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    position="main"
                    right={
                        canCreateMcpServer &&
                        validMcpServers.length > 0 && (
                            <McpServerDialog mcpServer={undefined} triggerNode={<Button label="New MCP Server" />} />
                        )
                    }
                    title={
                        validMcpServers.length > 0 ? (
                            <McpServersFilterTitle
                                componentDefinitions={componentDefinitions}
                                filterData={filterData}
                                tags={tags}
                                uniqueIntegrations={uniqueIntegrations}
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
                    mcpServersIsLoading={mcpServersIsLoading}
                    validMcpServerIds={validMcpServerIds}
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

                        <IntegrationInstanceConfigurationWorkflowExecutionsSheet />

                        <AutomationExecutionsSheet />
                    </WorkflowReadOnlyProvider>
                ) : hasActiveFilter ? (
                    <EmptyList
                        icon={<ServerIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message="No MCP servers match the selected filter."
                        title="No Matching MCP Servers"
                    />
                ) : !canCreateMcpServer ? (
                    <EmptyList
                        icon={<ServerIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message="There are no MCP servers yet."
                        title="No MCP Servers"
                    />
                ) : (
                    <EmptyState
                        actions={
                            <McpServerDialog mcpServer={undefined} triggerNode={<Button label="Create MCP Server" />} />
                        }
                        description="An MCP server lets the AI agents you build call tools for your connected users. You choose which component actions and integration workflows it exposes as tools."
                        docsLink={{href: EMBEDDED_MCP_SERVERS_DOCUMENTATION_URL, label: 'How MCP servers work'}}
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

export default McpServers;
