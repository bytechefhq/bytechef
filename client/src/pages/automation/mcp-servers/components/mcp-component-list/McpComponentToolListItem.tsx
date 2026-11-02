import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Popover} from '@/components/ui/popover';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import McpComponentToolPropertiesPopover from '@/pages/platform/mcp-servers/components/McpComponentToolPropertiesPopover';
import McpToolActionsMenu from '@/shared/components/mcp-server/McpToolActionsMenu';
import McpToolConfigureButton from '@/shared/components/mcp-server/McpToolConfigureButton';
import {useCloseActivePopoverOnUnmount, useMcpActivePopover} from '@/shared/contexts/McpActivePopoverContext';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {
    McpTool,
    useUpdateEmbeddedMcpToolEnabledMutation,
    useUpdateWorkspaceMcpToolEnabledMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useState} from 'react';

import useMcpProjectComponentToolDropdownMenu from './hooks/useMcpProjectComponentToolDropdownMenu';

interface McpComponentToolListItemProps {
    componentName: string;
    componentVersion: number;
    connectionId?: string | null;
    connectionRequired?: boolean;
    description?: string | null;
    embedded?: boolean;
    enabledSwitchVisible?: boolean;
    mcpServerId?: string;
    mcpTool: McpTool;
    unusableByConnectedUsers?: boolean;
}

const McpComponentToolListItem = ({
    componentName,
    componentVersion,
    connectionId,
    connectionRequired,
    description,
    embedded,
    enabledSwitchVisible,
    mcpServerId,
    mcpTool,
    unusableByConnectedUsers,
}: McpComponentToolListItemProps) => {
    const [isEnablePending, setIsEnablePending] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canEditWorkspaceMcpServer = useHasWorkspaceScope(currentWorkspaceId, 'MCP_EDIT');
    const canEditEmbeddedMcpServer = useHasEmbeddedScope('MCP_EDIT');

    const {handleConfirmDelete, isDeletePending, setShowDeleteDialog, showDeleteDialog} =
        useMcpProjectComponentToolDropdownMenu({
            embedded,
            mcpTool,
        });

    const {activePopoverId, closePopover, openPopover} = useMcpActivePopover();

    const queryClient = useQueryClient();

    const updateEmbeddedMcpToolEnabledMutation = useUpdateEmbeddedMcpToolEnabledMutation();
    const updateWorkspaceMcpToolEnabledMutation = useUpdateWorkspaceMcpToolEnabledMutation();

    const canEditMcpServer = embedded ? canEditEmbeddedMcpServer : canEditWorkspaceMcpServer;
    const enabledSwitchShown = embedded || (canEditMcpServer && enabledSwitchVisible);
    const popoverId = `component-tool-${mcpTool.id}`;
    const toolLabel = mcpTool.title || mcpTool.name;
    const isPopoverOpen = activePopoverId === popoverId;

    useCloseActivePopoverOnUnmount(isPopoverOpen);

    const handleEnabledChange = (value: boolean) => {
        setIsEnablePending(true);

        const mutateOptions = {
            onSettled: () => {
                setIsEnablePending(false);
            },
            onSuccess: () => {
                if (embedded) {
                    void queryClient.invalidateQueries({queryKey: ['embeddedMcpComponentsByServerId']});
                } else {
                    void queryClient.invalidateQueries({queryKey: ['mcpComponentsByServerId']});
                    void queryClient.invalidateQueries({queryKey: ['mcpToolsByComponentId']});
                }
            },
        };

        if (embedded) {
            updateEmbeddedMcpToolEnabledMutation.mutate({enabled: value, id: mcpTool.id}, mutateOptions);
        } else {
            updateWorkspaceMcpToolEnabledMutation.mutate({enabled: value, id: mcpTool.id}, mutateOptions);
        }
    };

    return (
        <>
            <Popover onOpenChange={(open) => !open && closePopover()} open={isPopoverOpen}>
                <div className="-mx-3 flex min-h-12 items-center gap-2 px-3 py-1 hover:bg-surface-neutral-primary-hover">
                    <div className="flex min-w-0 flex-1 flex-col">
                        <span className="truncate text-sm font-medium">{toolLabel}</span>

                        {description && <span className="truncate text-xs text-muted-foreground">{description}</span>}
                    </div>

                    {(canEditMcpServer || enabledSwitchShown || unusableByConnectedUsers) && (
                        <div className="flex shrink-0 items-center gap-2">
                            {unusableByConnectedUsers && (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <Badge
                                            label="Not usable by connected users"
                                            styleType="warning-filled"
                                            weight="semibold"
                                        />
                                    </TooltipTrigger>

                                    <TooltipContent>
                                        This tool returns a set of tools that connected users cannot sign in to, so the
                                        MCP server does not offer it to MCP clients.
                                    </TooltipContent>
                                </Tooltip>
                            )}

                            {canEditMcpServer && (
                                <McpToolConfigureButton
                                    anchorsPopover
                                    label={toolLabel}
                                    onClick={() => openPopover(popoverId)}
                                />
                            )}

                            {enabledSwitchShown && (
                                <Switch
                                    aria-label={`Enable ${toolLabel}`}
                                    checked={mcpTool.enabled}
                                    className="mr-1"
                                    disabled={isEnablePending || !canEditMcpServer}
                                    onCheckedChange={handleEnabledChange}
                                />
                            )}

                            {canEditMcpServer && (
                                <McpToolActionsMenu label={toolLabel} onDeleteClick={() => setShowDeleteDialog(true)} />
                            )}
                        </div>
                    )}
                </div>

                {isPopoverOpen && (
                    <McpComponentToolPropertiesPopover
                        componentName={componentName}
                        componentVersion={componentVersion}
                        connectionId={connectionId}
                        connectionRequired={connectionRequired}
                        embedded={embedded}
                        mcpServerId={mcpServerId}
                        mcpTool={mcpTool}
                        onClose={closePopover}
                    />
                )}
            </Popover>

            <AlertDialog
                isPending={isDeletePending}
                onCancel={() => setShowDeleteDialog(false)}
                onConfirm={handleConfirmDelete}
                open={showDeleteDialog}
            />
        </>
    );
};

export default McpComponentToolListItem;
