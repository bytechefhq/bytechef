import McpProjectWorkflowDialog from '@/pages/automation/mcp-servers/components/McpProjectWorkflowDialog';
import McpComponentDialog from '@/pages/automation/mcp-servers/components/mcp-component-dialog/McpComponentDialog';
import McpServerListItem from '@/pages/automation/mcp-servers/components/mcp-server-list/McpServerListItem';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import McpServerSheet from '@/shared/components/mcp-server/McpServerSheet';
import {McpServerTabsProps} from '@/shared/components/mcp-server/McpServerTabs';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {McpServer, Tag, useMcpProjectsByServerIdQuery} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useEffect, useMemo, useState} from 'react';

import {McpProjectWorkflowItemType} from '../mcp-project-workflow-list/hooks/useMcpProjectList';
import McpServerToolsContent from './McpServerToolsContent';
import useMcpServerList from './hooks/useMcpServerList';

interface McpServerListProps {
    arrivedMcpServerId?: string;
    mcpServers: McpServer[];
    tags?: Tag[];
}

interface McpServerListEntryProps extends Omit<McpServerTabsProps, 'workflowToolCount'> {
    arrived: boolean;
    tags?: Tag[];
}

const McpServerListEntry = ({arrived, tags, ...mcpServerTabsProps}: McpServerListEntryProps) => {
    const [sheetOpen, setSheetOpen] = useState(false);

    const {mcpServer} = mcpServerTabsProps;

    const {data: mcpProjectsData} = useMcpProjectsByServerIdQuery({
        mcpServerId: mcpServer.id!,
    });

    const mcpProjects = mcpProjectsData?.mcpProjectsByServerId?.filter((project) => project !== null) || [];

    const mcpProjectWorkflows: McpProjectWorkflowItemType[] = mcpProjects
        .flatMap((project) => project?.mcpProjectWorkflows || [])
        .filter((workflow): workflow is NonNullable<typeof workflow> => workflow !== null);

    useEffect(() => {
        if (arrived) {
            setSheetOpen(true);
        }
    }, [arrived]);

    return (
        <>
            <McpServerListItem
                arrived={arrived}
                mcpProjectWorkflows={mcpProjectWorkflows}
                mcpServer={mcpServer}
                onSelect={() => setSheetOpen(true)}
                selected={sheetOpen}
                tags={tags}
            />

            {sheetOpen && (
                <McpServerSheet
                    {...mcpServerTabsProps}
                    copilotSource={Source.MCP_SERVER}
                    onOpenChange={setSheetOpen}
                    open={sheetOpen}
                    workflowToolCount={mcpProjectWorkflows.length}
                />
            )}
        </>
    );
};

const McpServerList = ({arrivedMcpServerId, mcpServers, tags}: McpServerListProps) => {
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
                            arrived={mcpServer.id === arrivedMcpServerId}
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
