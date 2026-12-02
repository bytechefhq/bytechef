import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import EditKnowledgeBaseDialog from '@/pages/automation/knowledge-base/components/EditKnowledgeBaseDialog';
import KnowledgeBaseListItemDeleteDialog from '@/pages/automation/knowledge-bases/components/knowledge-base-list/KnowledgeBaseListItemDeleteDialog';
import KnowledgeBaseListItemTagList from '@/pages/automation/knowledge-bases/components/knowledge-base-list/KnowledgeBaseListItemTagList';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {KnowledgeBase, Tag} from '@/shared/middleware/graphql';
import {format} from 'date-fns';
import {EditIcon, EllipsisVerticalIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';
import {Link, useNavigate} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import {KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES, KNOWLEDGE_BASE_ROW_GRID_CLASS_NAME} from './knowledgeBaseRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]', 'textarea'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

export const formatKnowledgeBaseChunking = (knowledgeBase: KnowledgeBase) => {
    if (!knowledgeBase.maxChunkSize) {
        return 'Default chunking';
    }

    const overlapLabel = knowledgeBase.overlap ? `${knowledgeBase.overlap} overlap` : 'no overlap';

    return `${knowledgeBase.maxChunkSize} · ${overlapLabel}`;
};

interface KnowledgeBaseRow2Props {
    knowledgeBase: KnowledgeBase;
    remainingTags: Tag[];
    tags: Tag[];
}

const KnowledgeBaseRow2 = ({knowledgeBase, remainingTags, tags}: KnowledgeBaseRow2Props) => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canDelete = useHasWorkspaceScope(currentWorkspaceId, 'KNOWLEDGE_BASE_DELETE');
    const canEditKnowledgeBase = useHasWorkspaceScope(currentWorkspaceId, 'KNOWLEDGE_BASE_EDIT');

    const navigate = useNavigate();

    const knowledgeBasePath = `/automation/knowledge-bases2/${knowledgeBase.id}`;

    const date = knowledgeBase.lastModifiedDate ? new Date(knowledgeBase.lastModifiedDate) : undefined;

    const nameLink = (
        <Link
            className="min-w-0 truncate rounded-sm text-sm font-medium underline-offset-4 group-hover/list-row:underline focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
            to={knowledgeBasePath}
        >
            {knowledgeBase.name}
        </Link>
    );

    return (
        <li
            className="group/list-row border-b border-stroke-neutral-secondary bg-background last:border-b-0"
            data-knowledge-base-id={knowledgeBase.id}
            style={{viewTransitionName: `knowledge-base-${knowledgeBase.id}`}}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <div
                className={twMerge(
                    KNOWLEDGE_BASE_ROW_GRID_CLASS_NAME,
                    'min-h-12 cursor-pointer py-2 transition-colors hover:bg-surface-neutral-primary-hover @4xl/list2:py-1.5'
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        void navigate(knowledgeBasePath);
                    }
                }}
                role="presentation"
            >
                <div className={twMerge(KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.name, 'flex min-w-0 items-center gap-2')}>
                    {knowledgeBase.description ? (
                        <Tooltip>
                            <TooltipTrigger asChild>{nameLink}</TooltipTrigger>

                            <TooltipContent>{knowledgeBase.description}</TooltipContent>
                        </Tooltip>
                    ) : (
                        nameLink
                    )}
                </div>

                <div
                    className={twMerge(
                        KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.chunking,
                        'truncate text-sm text-content-neutral-secondary tabular-nums'
                    )}
                >
                    {formatKnowledgeBaseChunking(knowledgeBase)}
                </div>

                <div className={KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.tags} data-interactive>
                    <KnowledgeBaseListItemTagList
                        knowledgeBaseId={knowledgeBase.id}
                        remainingTags={remainingTags}
                        tags={tags}
                    />
                </div>

                <div className={KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.date}>
                    {date ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span
                                    className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                    data-interactive
                                >
                                    <span className="sr-only">Modified </span>

                                    {format(date, DATE_FORMAT)}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>{`Modified ${format(date, DATE_TIME_FORMAT)}`}</TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-sm text-content-neutral-secondary">—</span>
                    )}
                </div>

                <div className={KNOWLEDGE_BASE_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    {(canEditKnowledgeBase || canDelete) && (
                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label={`More actions for ${knowledgeBase.name}`}
                                    icon={<EllipsisVerticalIcon />}
                                    size="icon"
                                    variant="ghost"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                {canEditKnowledgeBase && (
                                    <DropdownMenuItem
                                        icon={<EditIcon />}
                                        label="Edit"
                                        onClick={() => setShowEditDialog(true)}
                                    />
                                )}

                                {canEditKnowledgeBase && canDelete && <DropdownMenuSeparator />}

                                {canDelete && (
                                    <DropdownMenuItem
                                        icon={<Trash2Icon />}
                                        label="Delete"
                                        onClick={() => setShowDeleteDialog(true)}
                                        variant="destructive"
                                    />
                                )}
                            </DropdownMenuContent>
                        </DropdownMenu>
                    )}
                </div>
            </div>

            <KnowledgeBaseListItemDeleteDialog
                knowledgeBaseId={knowledgeBase.id}
                onClose={() => setShowDeleteDialog(false)}
                open={showDeleteDialog}
            />

            <EditKnowledgeBaseDialog
                knowledgeBase={knowledgeBase}
                onOpenChange={setShowEditDialog}
                open={showEditDialog}
            />
        </li>
    );
};

export default KnowledgeBaseRow2;
