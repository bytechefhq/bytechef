import AlertDialog from '@/components/AlertDialog';
import EnvironmentPromotionDialogLoader from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialogLoader';
import McpProjectWorkflowDialog from '@/pages/automation/mcp-servers/components/McpProjectWorkflowDialog';
import McpServerDialog from '@/pages/automation/mcp-servers/components/McpServerDialog';
import McpComponentDialog from '@/pages/automation/mcp-servers/components/mcp-component-dialog/McpComponentDialog';
import McpServerToolsContent from '@/pages/automation/mcp-servers/components/mcp-server-list/McpServerToolsContent';
import useMcpServerListItem from '@/pages/automation/mcp-servers/components/mcp-server-list/hooks/useMcpServerListItem';
import ServerRow from '@/pages/automation/servers2/components/ServerRow';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import McpServerListItemDropdownMenu from '@/shared/components/mcp-server/McpServerListItemDropdownMenu';
import McpServerSheet from '@/shared/components/mcp-server/McpServerSheet';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {McpServer, PromotionResourceType, Tag} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useState} from 'react';

import McpServerTagList from './McpServerTagList';

interface McpServerRow2Props {
    arrived?: boolean;
    mcpServer: McpServer;
    mcpServerToolsTabEnabled: boolean;
    needsAttention: boolean;
    onRefresh: () => void;
    tags?: Tag[];
    toolCount?: number;
    workflowToolCount?: number;
}

const McpServerRow2 = ({
    arrived = false,
    mcpServer,
    mcpServerToolsTabEnabled,
    needsAttention,
    onRefresh,
    tags,
    toolCount,
    workflowToolCount,
}: McpServerRow2Props) => {
    const [sheetOpen, setSheetOpen] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canDeleteMcpServer = useHasWorkspaceScope(currentWorkspaceId, 'MCP_DELETE');
    const canEditMcpServer = useHasWorkspaceScope(currentWorkspaceId, 'MCP_EDIT');
    const canPromoteMcpServer = useHasWorkspaceScope(currentWorkspaceId, 'MCP_CREATE');

    const {
        handleDeleteClick,
        handleOnCheckedChange,
        isEnablePending,
        isPending,
        setShowDeleteDialog,
        setShowEditDialog,
        setShowPromotionDialog,
        showDeleteDialog,
        showEditDialog,
        showPromotionDialog,
        updateMcpServerTagsMutation,
    } = useMcpServerListItem(mcpServer, () => setSheetOpen(true));

    const queryClient = useQueryClient();

    useEffect(() => {
        if (arrived) {
            setSheetOpen(true);
        }
    }, [arrived]);

    return (
        <>
            <ServerRow
                arrived={arrived}
                enablePending={isEnablePending}
                enabled={mcpServer.enabled}
                enabledChangeDisabled={!canEditMcpServer}
                id={mcpServer.id}
                lastModifiedDate={mcpServer.lastModifiedDate}
                menu={
                    <McpServerListItemDropdownMenu
                        canDelete={canDeleteMcpServer}
                        canEdit={canEditMcpServer}
                        canPromote={canPromoteMcpServer}
                        mcpServer={mcpServer}
                        onDeleteClick={() => setShowDeleteDialog(true)}
                        onEditClick={() => setShowEditDialog(true)}
                        onPromoteClick={() => setShowPromotionDialog(true)}
                    />
                }
                name={mcpServer.name}
                needsAttention={needsAttention}
                onEnabledChange={handleOnCheckedChange}
                onOpen={() => setSheetOpen(true)}
                selected={sheetOpen}
                tags={
                    <McpServerTagList
                        mcpServer={mcpServer}
                        readOnly={!canEditMcpServer}
                        tags={tags}
                        updateTagsMutation={updateMcpServerTagsMutation}
                    />
                }
                toolCountLabel={
                    toolCount === undefined ? undefined : `${toolCount} ${toolCount === 1 ? 'tool' : 'tools'}`
                }
                viewTransitionPrefix="mcp-server"
            />

            {sheetOpen && (
                <McpServerSheet
                    canEdit={canEditMcpServer}
                    connectContent={
                        <McpConnectPanel
                            authenticationRequired={mcpServer.authenticationRequired}
                            mcpServerUrl={mcpServer.url}
                            onRefresh={onRefresh}
                        />
                    }
                    copilotSource={Source.MCP_SERVER}
                    mcpComponentDialog={McpComponentDialog}
                    mcpServer={mcpServer}
                    mcpServerToolsTabEnabled={mcpServerToolsTabEnabled}
                    onOpenChange={setSheetOpen}
                    open={sheetOpen}
                    toolsContent={McpServerToolsContent}
                    workflowDialog={McpProjectWorkflowDialog}
                    workflowToolCount={workflowToolCount}
                />
            )}

            <AlertDialog
                isPending={isPending}
                onCancel={() => setShowDeleteDialog(false)}
                onConfirm={handleDeleteClick}
                open={showDeleteDialog}
            />

            {showEditDialog && (
                <McpServerDialog
                    mcpServer={mcpServer}
                    onOpenChange={setShowEditDialog}
                    open={showEditDialog}
                    triggerNode={<></>}
                />
            )}

            {showPromotionDialog && (
                <EnvironmentPromotionDialogLoader
                    onClose={() => setShowPromotionDialog(false)}
                    onPromoted={() => {
                        void queryClient.invalidateQueries({queryKey: ['workspaceMcpServers']});
                    }}
                    resourceType={PromotionResourceType.McpServer}
                    sourceEnvironmentId={+mcpServer.environmentId}
                    sourceId={mcpServer.id}
                    sourceName={mcpServer.name}
                    targetListPath="/automation/mcp-servers2"
                />
            )}
        </>
    );
};

export default McpServerRow2;
