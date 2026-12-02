import McpProjectWorkflowDialog from '@/pages/automation/mcp-servers/components/McpProjectWorkflowDialog';
import McpComponentDialog from '@/pages/automation/mcp-servers/components/mcp-component-dialog/McpComponentDialog';
import McpServerListItem from '@/pages/automation/mcp-servers/components/mcp-server-list/McpServerListItem';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import McpServerCollapsibleItem from '@/shared/components/mcp-server/McpServerCollapsibleItem';
import {McpServerTabsProps} from '@/shared/components/mcp-server/McpServerTabs';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {McpServer, Tag, useMcpProjectsByServerIdQuery} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useMemo} from 'react';

import {McpProjectWorkflowItemType} from '../mcp-project-workflow-list/hooks/useMcpProjectList';
import McpServerToolsContent from './McpServerToolsContent';
import useMcpServerList from './hooks/useMcpServerList';

interface McpServerListProps {
    mcpServers: McpServer[];
    tags?: Tag[];
}

interface McpServerListEntryProps extends Omit<McpServerTabsProps, 'workflowToolCount'> {
    tags?: Tag[];
}

const McpServerListEntry = ({tags, ...mcpServerTabsProps}: McpServerListEntryProps) => {
    const {mcpServer} = mcpServerTabsProps;

    const {data: mcpProjectsData} = useMcpProjectsByServerIdQuery({
        mcpServerId: mcpServer.id!,
    });

    const mcpProjects = mcpProjectsData?.mcpProjectsByServerId?.filter((project) => project !== null) || [];

    const mcpProjectWorkflows: McpProjectWorkflowItemType[] = mcpProjects
        .flatMap((project) => project?.mcpProjectWorkflows || [])
        .filter((workflow): workflow is NonNullable<typeof workflow> => workflow !== null);

    return (
        <McpServerCollapsibleItem
            {...mcpServerTabsProps}
            header={<McpServerListItem mcpProjectWorkflows={mcpProjectWorkflows} mcpServer={mcpServer} tags={tags} />}
            workflowToolCount={mcpProjectWorkflows.length}
        />
    );
};

const McpServerList = ({mcpServers, tags}: McpServerListProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canEditMcpServer = useHasWorkspaceScope(currentWorkspaceId, 'MCP_EDIT');

    const {createHandleRefresh, sortedMcpServers} = useMcpServerList(mcpServers);

    const {isMcpServerToolsTabEnabled} = useMcpServerCatalogTab();

    const workflowReadOnlyValue = useMemo(() => ({useGetComponentDefinitionsQuery}), []);

    return (
        <div className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
            <WorkflowReadOnlyProvider value={workflowReadOnlyValue}>
                {sortedMcpServers.map((mcpServer) => {
                    const handleRefresh = createHandleRefresh(mcpServer.id!);

                    return (
                        <McpServerListEntry
                            canEdit={canEditMcpServer}
                            connectContent={
                                <McpConnectPanel
                                    authenticationRequired={mcpServer.authenticationRequired}
                                    mcpServerUrl={mcpServer.url}
                                    onRefresh={handleRefresh}
                                />
                            }
                            key={mcpServer.id}
                            mcpComponentDialog={McpComponentDialog}
                            mcpServer={mcpServer}
                            mcpServerToolsTabEnabled={isMcpServerToolsTabEnabled}
                            tags={tags}
                            toolsContent={McpServerToolsContent}
                            workflowDialog={McpProjectWorkflowDialog}
                        />
                    );
                })}
            </WorkflowReadOnlyProvider>
        </div>
    );
};

export default McpServerList;
