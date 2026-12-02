import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import AutomationExecutionsSheet from '@/ee/pages/embedded/automations/components/automation-executions-sheet/AutomationExecutionsSheet';
import {EMBEDDED_MCP_SERVERS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import IntegrationInstanceConfigurationWorkflowExecutionsSheet from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet';
import {MCP_SERVER_STEPS, Type} from '@/ee/pages/embedded/mcp-servers/McpServers';
import McpServerDialog from '@/ee/pages/embedded/mcp-servers/components/McpServerDialog';
import McpServersLeftSidebarNav from '@/ee/pages/embedded/mcp-servers/components/McpServersLeftSidebarNav';
import useMcpServerList from '@/ee/pages/embedded/mcp-servers/components/mcp-server-list/hooks/useMcpServerList';
import useMcpServers from '@/ee/pages/embedded/mcp-servers/hooks/useMcpServers';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import McpServersListBody from '@/pages/automation/mcp-servers2/components/McpServersListBody';
import McpServersPageHeader from '@/pages/automation/mcp-servers2/components/McpServersPageHeader';
import {useMcpServerListPage} from '@/pages/automation/mcp-servers2/hooks/useMcpServerListPage';
import {needsAttention} from '@/pages/automation/servers2/utils/serverStatus';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {McpServer} from '@/shared/middleware/graphql';
import {ServerIcon} from 'lucide-react';
import {useMemo} from 'react';

import McpServerRow from './components/McpServerRow';
import {useEmbeddedMcpServerWorkflowToolCounts} from './hooks/useEmbeddedMcpServerWorkflowToolCounts';

const MCP_SERVER_FILTER_TYPES = {component: Type.Component, owner: Type.Integration, tag: Type.Tag};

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

    const canCreateMcpServer = useHasEmbeddedScope('MCP_CREATE');

    const environmentScopeNote = useEnvironmentScopeNote();

    const mcpServers = filteredMcpServers as McpServer[];

    const {createHandleRefresh} = useMcpServerList(mcpServers);

    const workflowToolCounts = useEmbeddedMcpServerWorkflowToolCounts(mcpServers.map((mcpServer) => mcpServer.id));

    const {hasSidebarFilter, isFirstRun, listIsLoading, pageTitle, serverList, showList} = useMcpServerListPage({
        componentDefinitions,
        filterData,
        filterTypes: MCP_SERVER_FILTER_TYPES,
        mcpServers,
        mcpServersError,
        mcpServersIsLoading,
        ownerLabel: 'Integration',
        owners: uniqueIntegrations,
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
                    mcpServersIsLoading={mcpServersIsLoading}
                    validMcpServerIds={validMcpServerIds}
                />
            }
            leftSidebarHeader={<Header position="sidebar" title="MCP Servers" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[mcpServersError, tagsError]} loading={false}>
                <McpServersListBody
                    executionSheets={
                        <>
                            <IntegrationInstanceConfigurationWorkflowExecutionsSheet />

                            <AutomationExecutionsSheet />
                        </>
                    }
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
                            description="An MCP server lets the AI agents you build call tools for your connected users. You choose which component actions and integration workflows it exposes as tools."
                            docsLink={{href: EMBEDDED_MCP_SERVERS_DOCUMENTATION_URL, label: 'How MCP servers work'}}
                            icon={<ServerIcon />}
                            note={environmentScopeNote}
                            title="Create your first MCP server"
                        >
                            <JourneySteps aria-label="Getting started" steps={MCP_SERVER_STEPS} />
                        </EmptyState>
                    }
                    hasSidebarFilter={hasSidebarFilter}
                    listIsLoading={listIsLoading}
                    renderServer={(serverEntry) => (
                        <McpServerRow
                            arrived={serverEntry.id === arrivedMcpServerId}
                            key={serverEntry.id}
                            mcpServer={serverEntry.mcpServer}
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
