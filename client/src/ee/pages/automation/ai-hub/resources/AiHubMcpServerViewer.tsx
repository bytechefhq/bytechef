import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AiHubReadOnlyWorkflowContent from '@/ee/pages/automation/ai-hub/resources/AiHubReadOnlyWorkflowContent';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import McpProjectWorkflowDialog from '@/pages/automation/mcp-servers/components/McpProjectWorkflowDialog';
import McpComponentDialog from '@/pages/automation/mcp-servers/components/mcp-component-dialog/McpComponentDialog';
import McpServerToolsContent from '@/pages/automation/mcp-servers/components/mcp-server-list/McpServerToolsContent';
import useMcpServerList from '@/pages/automation/mcp-servers/components/mcp-server-list/hooks/useMcpServerList';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import McpServerTabs from '@/shared/components/mcp-server/McpServerTabs';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import {McpServer, useMcpProjectsByServerIdQuery, useWorkspaceMcpServersQuery} from '@/shared/middleware/graphql';

const EMPTY_MCP_SERVERS: McpServer[] = [];

const AiHubMcpServerViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data, error, isLoading} = useWorkspaceMcpServersQuery(
        {workspaceId: String(workspaceId)},
        {enabled: workspaceId != null}
    );

    const mcpServer = data?.workspaceMcpServers?.find((server) => server?.id === resourceId) as McpServer | undefined;

    const {data: mcpProjectsData} = useMcpProjectsByServerIdQuery(
        {mcpServerId: resourceId},
        {enabled: mcpServer != null}
    );

    const {createHandleRefresh} = useMcpServerList(EMPTY_MCP_SERVERS);
    const {isMcpServerToolsTabEnabled} = useMcpServerCatalogTab();

    const workflowToolCount = (mcpProjectsData?.mcpProjectsByServerId ?? []).flatMap(
        (mcpProject) => mcpProject?.mcpProjectWorkflows?.filter((workflow) => workflow != null) ?? []
    ).length;

    if (error && !data) {
        return <AiHubViewerMessage message="Failed to load the MCP server." />;
    }

    if (isLoading || workspaceId == null) {
        return <AiHubViewerLoading label="Loading MCP server..." />;
    }

    if (!mcpServer) {
        return <AiHubViewerMessage message="This MCP server no longer exists. It may have been deleted." />;
    }

    return (
        <AiHubReadOnlyWorkflowContent>
            <McpServerTabs
                connectContent={
                    <McpConnectPanel
                        authenticationRequired={mcpServer.authenticationRequired}
                        mcpServerUrl={mcpServer.url}
                        onRefresh={createHandleRefresh(mcpServer.id)}
                    />
                }
                mcpComponentDialog={McpComponentDialog}
                mcpServer={mcpServer}
                mcpServerToolsTabEnabled={isMcpServerToolsTabEnabled}
                toolsContent={McpServerToolsContent}
                workflowDialog={McpProjectWorkflowDialog}
                workflowToolCount={workflowToolCount}
            />
        </AiHubReadOnlyWorkflowContent>
    );
};

export default AiHubMcpServerViewer;
