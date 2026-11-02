import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import EnvironmentPromotionDialogLoader from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialogLoader';
import PromoteToEnvironmentMenuItem from '@/ee/shared/components/environment-promotion/PromoteToEnvironmentMenuItem';
import EditKnowledgeBaseDialog from '@/pages/automation/knowledge-base/components/EditKnowledgeBaseDialog';
import KnowledgeBaseListItemDeleteDialog from '@/pages/automation/knowledge-bases/components/knowledge-base-list/KnowledgeBaseListItemDeleteDialog';
import KnowledgeBaseListItemTagList from '@/pages/automation/knowledge-bases/components/knowledge-base-list/KnowledgeBaseListItemTagList';
import useKnowledgeBaseListItem from '@/pages/automation/knowledge-bases/components/knowledge-base-list/hooks/useKnowledgeBaseListItem';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {KnowledgeBase, PromotionResourceType, Tag} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {handleActivationKeyDown} from '@/shared/util/keyboard-utils';
import {useQueryClient} from '@tanstack/react-query';
import {DatabaseIcon, EditIcon, EllipsisVerticalIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';

interface KnowledgeBaseListItemProps {
    knowledgeBase: KnowledgeBase;
    remainingTags?: Tag[];
    tags: Tag[];
}

const KnowledgeBaseListItem = ({knowledgeBase, remainingTags, tags}: KnowledgeBaseListItemProps) => {
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {
        handleCloseDeleteDialog,
        handleEditClick,
        handleEditDialogOpenChange,
        handleKnowledgeBaseClick,
        handleShowDeleteDialog,
        handleTagListClick,
        showDeleteDialog,
        showEditDialog,
    } = useKnowledgeBaseListItem({knowledgeBase});

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canCreateKnowledgeBase = useHasWorkspaceScope(currentWorkspaceId, 'KNOWLEDGE_BASE_CREATE');
    const canDelete = useHasWorkspaceScope(currentWorkspaceId, 'KNOWLEDGE_BASE_DELETE');
    const canEditKnowledgeBase = useHasWorkspaceScope(currentWorkspaceId, 'KNOWLEDGE_BASE_EDIT');

    const queryClient = useQueryClient();

    return (
        <>
            <div
                className="group/row mb-2 flex w-full cursor-pointer items-center justify-between rounded border border-border/50 px-3 hover:bg-muted/50"
                onClick={handleKnowledgeBaseClick}
                onKeyDown={handleActivationKeyDown}
                role="button"
                tabIndex={0}
            >
                <div className="flex flex-1 items-center py-1">
                    <div className="flex-1">
                        <div className="flex items-center gap-2">
                            <DatabaseIcon className="size-5 text-muted-foreground" />

                            {knowledgeBase.description ? (
                                <Tooltip>
                                    <TooltipTrigger>
                                        <span className="text-base font-semibold underline-offset-4 group-hover/row:text-content-brand-primary group-hover/row:underline">
                                            {knowledgeBase.name}
                                        </span>
                                    </TooltipTrigger>

                                    <TooltipContent>{knowledgeBase.description}</TooltipContent>
                                </Tooltip>
                            ) : (
                                <span className="text-base font-semibold underline-offset-4 group-hover/row:text-content-brand-primary group-hover/row:underline">
                                    {knowledgeBase.name}
                                </span>
                            )}
                        </div>

                        <div className="relative mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                            <div className="flex items-center gap-3">
                                <div className="flex items-center gap-4 text-xs text-muted-foreground">
                                    {knowledgeBase.maxChunkSize && <span>Max chunk: {knowledgeBase.maxChunkSize}</span>}

                                    {knowledgeBase.overlap !== undefined && (
                                        <span>Overlap: {knowledgeBase.overlap}</span>
                                    )}
                                </div>

                                <div onClick={handleTagListClick} role="presentation">
                                    <KnowledgeBaseListItemTagList
                                        knowledgeBaseId={knowledgeBase.id}
                                        remainingTags={remainingTags}
                                        tags={tags}
                                    />
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        <div className="flex flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            <Tooltip>
                                <TooltipTrigger>
                                    <div className="text-sm text-muted-foreground">
                                        {knowledgeBase.lastModifiedDate ? (
                                            <span className="text-xs">
                                                {`Modified at ${new Date(knowledgeBase.lastModifiedDate).toLocaleDateString()} ${new Date(knowledgeBase.lastModifiedDate).toLocaleTimeString()}`}
                                            </span>
                                        ) : (
                                            <span className="text-xs">Never modified</span>
                                        )}
                                    </div>
                                </TooltipTrigger>

                                <TooltipContent>Modified Date</TooltipContent>
                            </Tooltip>
                        </div>

                        {(canEditKnowledgeBase || canCreateKnowledgeBase || canDelete) && (
                            <DropdownMenu>
                                <DropdownMenuTrigger asChild onClick={(event) => event.stopPropagation()}>
                                    <Button
                                        aria-label="More KnowledgeBase Actions"
                                        icon={<EllipsisVerticalIcon />}
                                        size="icon"
                                        variant="ghost"
                                    />
                                </DropdownMenuTrigger>

                                <DropdownMenuContent align="end">
                                    {canEditKnowledgeBase && (
                                        <DropdownMenuItem icon={<EditIcon />} label="Edit" onClick={handleEditClick} />
                                    )}

                                    {canCreateKnowledgeBase && (
                                        <PromoteToEnvironmentMenuItem
                                            onClick={(event) => {
                                                event.stopPropagation();

                                                setShowPromotionDialog(true);
                                            }}
                                        />
                                    )}

                                    {(canEditKnowledgeBase || canCreateKnowledgeBase) && canDelete && (
                                        <DropdownMenuSeparator />
                                    )}

                                    {canDelete && (
                                        <DropdownMenuItem
                                            icon={<Trash2Icon />}
                                            label="Delete"
                                            onClick={(event) => {
                                                event.stopPropagation();

                                                handleShowDeleteDialog();
                                            }}
                                            variant="destructive"
                                        />
                                    )}
                                </DropdownMenuContent>
                            </DropdownMenu>
                        )}
                    </div>
                </div>
            </div>

            <KnowledgeBaseListItemDeleteDialog
                knowledgeBaseId={knowledgeBase.id}
                onClose={handleCloseDeleteDialog}
                open={showDeleteDialog}
            />

            <EditKnowledgeBaseDialog
                knowledgeBase={knowledgeBase}
                onOpenChange={handleEditDialogOpenChange}
                open={showEditDialog}
            />

            {showPromotionDialog && (
                <EnvironmentPromotionDialogLoader
                    onClose={() => setShowPromotionDialog(false)}
                    onPromoted={() => {
                        void queryClient.invalidateQueries({queryKey: ['knowledgeBases']});
                    }}
                    resourceType={PromotionResourceType.KnowledgeBase}
                    sourceEnvironmentId={Number(currentEnvironmentId)}
                    sourceId={knowledgeBase.id}
                    sourceName={knowledgeBase.name}
                    targetListPath="/automation/knowledge-bases"
                />
            )}
        </>
    );
};

export default KnowledgeBaseListItem;
