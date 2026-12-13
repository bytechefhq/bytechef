import AlertDialog from '@/components/AlertDialog';
import EmbeddedMcpServerSheet from '@/ee/pages/embedded/mcp-servers/components/EmbeddedMcpServerSheet';
import McpIntegrationInstanceConfigurationWorkflowDialog from '@/ee/pages/embedded/mcp-servers/components/McpIntegrationInstanceConfigurationWorkflowDialog';
import McpServerDialog from '@/ee/pages/embedded/mcp-servers/components/McpServerDialog';
import McpComponentDialog from '@/ee/pages/embedded/mcp-servers/components/mcp-component-dialog/McpComponentDialog';
import McpServerToolsContent from '@/ee/pages/embedded/mcp-servers/components/mcp-server-list/McpServerToolsContent';
import useMcpServerListItem from '@/ee/pages/embedded/mcp-servers/components/mcp-server-list/hooks/useMcpServerListItem';
import McpServerTagList from '@/pages/automation/mcp-servers2/components/McpServerTagList';
import ServerRow from '@/pages/automation/servers2/components/ServerRow';
import McpServerConfigurationCode from '@/shared/components/mcp-server/McpServerConfigurationCode';
import McpServerListItemDropdownMenu from '@/shared/components/mcp-server/McpServerListItemDropdownMenu';
import {McpServer, Tag} from '@/shared/middleware/graphql';
import {useEffect, useState} from 'react';

interface McpServerRowProps {
    arrived?: boolean;
    mcpServer: McpServer;
    needsAttention: boolean;
    onRefresh: () => void;
    tags?: Tag[];
    toolCount?: number;
    workflowToolCount?: number;
}

const McpServerRow = ({
    arrived = false,
    mcpServer,
    needsAttention,
    onRefresh,
    tags,
    toolCount,
    workflowToolCount,
}: McpServerRowProps) => {
    const [sheetOpen, setSheetOpen] = useState(false);

    const {
        handleDeleteClick,
        handleOnCheckedChange,
        isEnablePending,
        isPending,
        setShowDeleteDialog,
        setShowEditDialog,
        showDeleteDialog,
        showEditDialog,
        updateEmbeddedMcpServerTagsMutation,
    } = useMcpServerListItem(mcpServer, () => setSheetOpen(true));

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
                id={mcpServer.id}
                lastModifiedDate={mcpServer.lastModifiedDate}
                menu={
                    <McpServerListItemDropdownMenu
                        mcpServer={mcpServer}
                        onDeleteClick={() => setShowDeleteDialog(true)}
                        onEditClick={() => setShowEditDialog(true)}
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
                        tags={tags}
                        updateTagsMutation={updateEmbeddedMcpServerTagsMutation}
                    />
                }
                toolCountLabel={
                    toolCount === undefined ? undefined : `${toolCount} ${toolCount === 1 ? 'tool' : 'tools'}`
                }
                viewTransitionPrefix="embedded-mcp-server"
            />

            {sheetOpen && (
                <EmbeddedMcpServerSheet
                    connectContent={
                        <div className="flex-1 space-y-4">
                            <h2 className="font-semibold text-foreground">Server URL</h2>

                            <McpServerConfigurationCode codeSnippet={mcpServer.url || ''} onRefresh={onRefresh} />
                        </div>
                    }
                    mcpComponentDialog={McpComponentDialog}
                    mcpServer={mcpServer}
                    onOpenChange={setSheetOpen}
                    open={sheetOpen}
                    toolsContent={McpServerToolsContent}
                    workflowDialog={McpIntegrationInstanceConfigurationWorkflowDialog}
                    workflowToolCount={workflowToolCount}
                    workflowsAddButtonHidden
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
        </>
    );
};

export default McpServerRow;
