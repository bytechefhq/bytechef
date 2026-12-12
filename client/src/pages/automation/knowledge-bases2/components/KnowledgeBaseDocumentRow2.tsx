import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import KnowledgeBaseDocumentChunkList from '@/pages/automation/knowledge-base/components/knowledge-base-document-list/KnowledgeBaseDocumentChunkList';
import KnowledgeBaseDocumentListItemDropdownMenu from '@/pages/automation/knowledge-base/components/knowledge-base-document-list/KnowledgeBaseDocumentListItemDropdownMenu';
import useKnowledgeBaseDocumentListItem from '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentListItem';
import useKnowledgeBaseDocumentListItemTagList from '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentListItemTagList';
import {STATUS_READY} from '@/pages/automation/knowledge-base/util/knowledge-base-utils';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {KnowledgeBaseDocument, useKnowledgeBaseDocumentChunksQuery} from '@/shared/middleware/graphql';
import {format} from 'date-fns';
import {useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {DOCUMENT_ROW_AREA_CLASS_NAMES, DOCUMENT_ROW_GRID_CLASS_NAME} from './documentRowGrid';

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface KnowledgeBaseDocumentRow2Props {
    document: KnowledgeBaseDocument;
    knowledgeBaseId: string;
    remainingTags: string[];
    tags: string[];
}

const KnowledgeBaseDocumentRow2 = ({
    document,
    knowledgeBaseId,
    remainingTags,
    tags,
}: KnowledgeBaseDocumentRow2Props) => {
    const [open, setOpen] = useState(false);

    const {chunkCount, currentStatus, displayName, statusBadge} = useKnowledgeBaseDocumentListItem({document});

    const {convertedRemainingTags, convertedTags, updateTagsMutation} = useKnowledgeBaseDocumentListItemTagList({
        knowledgeBaseDocumentId: document.id,
        remainingTags,
        tags,
    });

    const {data: chunksData, isLoading: chunksLoading} = useKnowledgeBaseDocumentChunksQuery(
        {id: document.id},
        {enabled: open}
    );

    const sortedChunks = useMemo(
        () =>
            (chunksData?.knowledgeBaseDocumentChunks ?? [])
                .filter((chunk): chunk is NonNullable<typeof chunk> => chunk !== null)
                .sort((firstChunk, secondChunk) => firstChunk.id.localeCompare(secondChunk.id)),
        [chunksData?.knowledgeBaseDocumentChunks]
    );

    const expandable = chunkCount > 0;
    const createdDate = document.createdDate ? new Date(document.createdDate) : undefined;

    return (
        <li
            className="group/list-row border-b border-stroke-neutral-secondary bg-background last:border-b-0"
            data-document-id={document.id}
            style={{viewTransitionName: `knowledge-base-document-${document.id}`}}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <Collapsible onOpenChange={setOpen} open={open && expandable}>
                <div
                    className={twMerge(
                        DOCUMENT_ROW_GRID_CLASS_NAME,
                        'min-h-12 py-2 transition-colors hover:bg-surface-neutral-primary-hover @4xl/list2:py-1.5',
                        expandable && 'cursor-pointer'
                    )}
                    onClick={(event) => {
                        if (expandable && isCollapsibleRowClick(event)) {
                            setOpen((previousOpen) => !previousOpen);
                        }
                    }}
                    role="presentation"
                >
                    <div className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.expand, 'flex items-center')}>
                        <ListItemExpandButton
                            className="mr-0"
                            hidden={!expandable}
                            label={`Show chunks of ${displayName}`}
                        />
                    </div>

                    <div className={twMerge(DOCUMENT_ROW_AREA_CLASS_NAMES.name, 'flex min-w-0 items-center gap-2')}>
                        <span className="min-w-0 truncate text-sm font-medium" title={displayName}>
                            {displayName}
                        </span>

                        {currentStatus !== STATUS_READY && statusBadge}
                    </div>

                    <div
                        className={twMerge(
                            DOCUMENT_ROW_AREA_CLASS_NAMES.chunks,
                            'text-sm text-content-neutral-secondary tabular-nums'
                        )}
                    >
                        {chunkCount === 1 ? '1 chunk' : `${chunkCount} chunks`}
                    </div>

                    <div className={DOCUMENT_ROW_AREA_CLASS_NAMES.tags} data-interactive>
                        <TagList
                            getRequest={(_id, newTags) => ({
                                input: {
                                    knowledgeBaseDocumentId: document.id,
                                    tags: newTags.map((tag) => tag.name),
                                },
                            })}
                            id={+document.id}
                            remainingTags={convertedRemainingTags}
                            tags={convertedTags}
                            updateTagsMutation={updateTagsMutation}
                        />
                    </div>

                    <div className={DOCUMENT_ROW_AREA_CLASS_NAMES.date}>
                        {createdDate ? (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <span
                                        className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                        data-interactive
                                    >
                                        <span className="sr-only">Created </span>

                                        {format(createdDate, DATE_FORMAT)}
                                    </span>
                                </TooltipTrigger>

                                <TooltipContent>{`Created ${format(createdDate, DATE_TIME_FORMAT)}`}</TooltipContent>
                            </Tooltip>
                        ) : (
                            <span className="text-sm text-content-neutral-secondary">—</span>
                        )}
                    </div>

                    <div className={DOCUMENT_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                        <KnowledgeBaseDocumentListItemDropdownMenu documentId={document.id} />
                    </div>
                </div>

                <CollapsibleContent className="pr-3 pb-2 pl-12">
                    <div className="[&>div]:ml-0 [&>div]:border-l-0 [&>div]:pl-0 [&>p]:ml-0 [&>p]:border-l-0 [&>p]:pl-0">
                        {chunksLoading ? (
                            <p className="py-2 text-sm text-content-neutral-secondary">Loading chunks...</p>
                        ) : (
                            <KnowledgeBaseDocumentChunkList
                                chunks={sortedChunks}
                                documentName={document.name}
                                knowledgeBaseId={knowledgeBaseId}
                            />
                        )}
                    </div>
                </CollapsibleContent>
            </Collapsible>
        </li>
    );
};

export default KnowledgeBaseDocumentRow2;
