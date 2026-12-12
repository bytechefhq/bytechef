import AlertDialog from '@/components/AlertDialog';
import McpProjectWorkflowDialog from '@/pages/automation/mcp-servers/components/McpProjectWorkflowDialog';
import McpServerDialog from '@/pages/automation/mcp-servers/components/McpServerDialog';
import McpComponentDialog from '@/pages/automation/mcp-servers/components/mcp-component-dialog/McpComponentDialog';
import McpServerToolsContent from '@/pages/automation/mcp-servers/components/mcp-server-list/McpServerToolsContent';
import useMcpServerListItem from '@/pages/automation/mcp-servers/components/mcp-server-list/hooks/useMcpServerListItem';
import ServerRow from '@/pages/automation/servers2/components/ServerRow';
import TagList from '@/shared/components/TagList';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import McpServerListItemDropdownMenu from '@/shared/components/mcp-server/McpServerListItemDropdownMenu';
import McpServerSheet from '@/shared/components/mcp-server/McpServerSheet';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import EEVersion from '@/shared/edition/EEVersion';
import {McpServer, PromotionResourceType, Tag} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {Suspense, lazy, useState} from 'react';

const EnvironmentPromotionDialog = lazy(
    () => import('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog')
);

interface McpServerRow2Props {
    mcpServer: McpServer;
    mcpServerToolsTabEnabled: boolean;
    needsAttention: boolean;
    onRefresh: () => void;
    tags?: Tag[];
    toolCount?: number;
    workflowToolCount?: number;
}

const McpServerRow2 = ({
    mcpServer,
    mcpServerToolsTabEnabled,
    needsAttention,
    onRefresh,
    tags,
    toolCount,
    workflowToolCount,
}: McpServerRow2Props) => {
    const [sheetOpen, setSheetOpen] = useState(false);

    const {
        handleDeleteClick,
        handleOnCheckedChange,
        isEnablePending,
        isPending,
        mcpServerTagIds,
        setShowDeleteDialog,
        setShowEditDialog,
        setShowPromotionDialog,
        showDeleteDialog,
        showEditDialog,
        showPromoteToEnvironment,
        showPromotionDialog,
        updateMcpServerTagsMutation,
    } = useMcpServerListItem(mcpServer, () => setSheetOpen(true));

    const queryClient = useQueryClient();

    return (
        <>
            <ServerRow
                enablePending={isEnablePending}
                enabled={mcpServer.enabled}
                id={mcpServer.id}
                lastModifiedDate={mcpServer.lastModifiedDate}
                menu={
                    <McpServerListItemDropdownMenu
                        mcpServer={mcpServer}
                        onDeleteClick={() => setShowDeleteDialog(true)}
                        onEditClick={() => setShowEditDialog(true)}
                        onPromoteClick={() => setShowPromotionDialog(true)}
                        showPromoteToEnvironment={showPromoteToEnvironment}
                    />
                }
                name={mcpServer.name}
                needsAttention={needsAttention}
                onEnabledChange={handleOnCheckedChange}
                onOpen={() => setSheetOpen(true)}
                selected={sheetOpen}
                tags={
                    <TagList
                        getRequest={(id, tagList) => ({
                            id: id!,
                            tags: tagList || [],
                        })}
                        id={Number.parseInt(mcpServer.id)}
                        remainingTags={tags
                            ?.filter((tag) => !mcpServerTagIds?.includes(tag.id))
                            .map((tag) => ({id: Number.parseInt(tag.id), name: tag.name}))}
                        tags={(mcpServer.tags ?? [])
                            .filter((tag): tag is Tag => !!tag)
                            .map((tag) => ({id: Number.parseInt(tag.id), name: tag.name}))}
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
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <EnvironmentPromotionDialog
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
                    </Suspense>
                </EEVersion>
            )}
        </>
    );
};

export default McpServerRow2;
