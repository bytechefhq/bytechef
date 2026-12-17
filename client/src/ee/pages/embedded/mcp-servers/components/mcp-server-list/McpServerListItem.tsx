import AlertDialog from '@/components/AlertDialog';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import McpServerDialog from '@/ee/pages/embedded/mcp-servers/components/McpServerDialog';
import TagList from '@/shared/components/TagList';
import McpServerListItemDropdownMenu from '@/shared/components/mcp-server/McpServerListItemDropdownMenu';
import McpServerToolCounts from '@/shared/components/mcp-server/McpServerToolCounts';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {McpServer, Tag} from '@/shared/middleware/graphql';
import {twMerge} from 'tailwind-merge';

import useMcpServerListItem from './hooks/useMcpServerListItem';

interface McpServerListItemProps {
    arrived?: boolean;
    mcpServer: McpServer;
    onSelect: () => void;
    selected: boolean;
    tags?: Tag[];
    workflowToolCount: number;
}

const McpServerListItem = ({
    arrived = false,
    mcpServer,
    onSelect,
    selected,
    tags,
    workflowToolCount,
}: McpServerListItemProps) => {
    const canDeleteMcpServer = useHasEmbeddedScope('MCP_DELETE');
    const canEditMcpServer = useHasEmbeddedScope('MCP_EDIT');

    const {
        handleDeleteClick,
        handleMcpServerListItemClick,
        handleOnCheckedChange,
        isEnablePending,
        isPending,
        mcpServerTagIds,
        setShowDeleteDialog,
        setShowEditDialog,
        showDeleteDialog,
        showEditDialog,
        updateEmbeddedMcpServerTagsMutation,
    } = useMcpServerListItem(mcpServer, onSelect);

    return (
        <>
            <div
                aria-current={selected ? 'true' : undefined}
                className={twMerge(
                    'mb-2 flex w-full cursor-pointer items-center justify-between rounded border border-border/50 px-3 hover:bg-surface-neutral-primary-hover',
                    selected && 'bg-surface-neutral-primary-hover',
                    arrived && LIST_ROW_ARRIVED_CLASS_NAME
                )}
                data-list-arrival={arrived || undefined}
                onClick={(event) => handleMcpServerListItemClick(event)}
                role="presentation"
            >
                <div className="flex flex-1 items-center py-1">
                    <div className="flex-1">
                        <div className="flex items-center justify-between">
                            <button className="text-base font-semibold" onClick={onSelect} type="button">
                                {mcpServer.name}
                            </button>
                        </div>

                        <div className="mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                            <div className="flex items-center">
                                <button
                                    className="mr-4 flex text-xs font-semibold text-muted-foreground"
                                    onClick={onSelect}
                                    type="button"
                                >
                                    <McpServerToolCounts mcpServer={mcpServer} workflowToolCount={workflowToolCount} />
                                </button>

                                <div onClick={(event) => event.preventDefault()} role="presentation">
                                    <TagList
                                        getRequest={(id, tags) => ({
                                            id: id!,
                                            tags: tags || [],
                                        })}
                                        id={parseInt(mcpServer.id!)}
                                        readOnly={!canEditMcpServer}
                                        remainingTags={tags
                                            ?.filter((tag) => !mcpServerTagIds?.includes(tag.id))
                                            .map((tag) => {
                                                return {id: parseInt(tag.id), name: tag.name};
                                            })}
                                        tags={(mcpServer.tags ?? []).map((tag) => {
                                            return {id: parseInt(tag!.id), name: tag!.name};
                                        })}
                                        updateTagsMutation={updateEmbeddedMcpServerTagsMutation}
                                    />
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        <div className="flex min-w-52 flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            <div className="flex items-center">
                                {isEnablePending && <LoadingIcon />}

                                <Switch
                                    checked={mcpServer.enabled}
                                    disabled={isEnablePending || !canEditMcpServer}
                                    onCheckedChange={handleOnCheckedChange}
                                />
                            </div>

                            <Tooltip>
                                <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                                    {mcpServer.lastModifiedDate ? (
                                        <span className="text-xs">
                                            {`Modified at ${new Date(mcpServer.lastModifiedDate).toLocaleDateString()} ${new Date(mcpServer.lastModifiedDate).toLocaleTimeString()}`}
                                        </span>
                                    ) : (
                                        <span className="text-xs">No modifications</span>
                                    )}
                                </TooltipTrigger>

                                <TooltipContent>Modified Date</TooltipContent>
                            </Tooltip>
                        </div>

                        <McpServerListItemDropdownMenu
                            canDelete={canDeleteMcpServer}
                            canEdit={canEditMcpServer}
                            mcpServer={mcpServer}
                            onDeleteClick={() => setShowDeleteDialog(true)}
                            onEditClick={() => setShowEditDialog(true)}
                        />
                    </div>
                </div>
            </div>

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

export default McpServerListItem;
