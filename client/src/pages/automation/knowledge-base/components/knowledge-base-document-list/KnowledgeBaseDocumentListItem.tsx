import {CollapsibleTrigger} from '@/components/ui/collapsible';
import KnowledgeBaseDocumentListItemDropdownMenu from '@/pages/automation/knowledge-base/components/knowledge-base-document-list/KnowledgeBaseDocumentListItemDropdownMenu';
import useKnowledgeBaseDocumentListItem from '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentListItem';
import useKnowledgeBaseDocumentListItemTagList from '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentListItemTagList';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import TagList from '@/shared/components/TagList';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {KnowledgeBaseDocument} from '@/shared/middleware/graphql';
import {ChevronRightIcon} from 'lucide-react';

interface KnowledgeBaseDocumentListItemProps {
    document: KnowledgeBaseDocument;
    remainingTags?: string[];
    tags: string[];
}

const KnowledgeBaseDocumentListItem = ({document, remainingTags, tags}: KnowledgeBaseDocumentListItemProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {
        chunkCount,
        chunksCollapsibleTriggerRef,
        displayName,
        documentIcon,
        handleDocumentListItemClick,
        handleDocumentListItemKeyDown,
        handleTagListClick,
        statusBadge,
    } = useKnowledgeBaseDocumentListItem({document});

    const {convertedRemainingTags, convertedTags, updateTagsMutation} = useKnowledgeBaseDocumentListItemTagList({
        knowledgeBaseDocumentId: document.id,
        remainingTags,
        tags,
    });

    const canEditKnowledgeBase = useHasWorkspaceScope(currentWorkspaceId, 'KNOWLEDGE_BASE_EDIT');

    return (
        <div
            className="flex w-full cursor-pointer items-center justify-between rounded-md px-2 hover:bg-muted/50"
            onClick={handleDocumentListItemClick}
            onKeyDown={handleDocumentListItemKeyDown}
            role="button"
            tabIndex={0}
        >
            <div className="flex flex-1 items-center py-1">
                <div className="flex-1">
                    <div className="flex items-center gap-2">
                        {documentIcon}

                        <span className="text-base font-semibold">{displayName}</span>
                    </div>

                    <div className="mt-1 flex min-h-6 items-center gap-4">
                        <CollapsibleTrigger
                            className="group flex items-center text-xs font-semibold text-muted-foreground"
                            disabled={chunkCount === 0}
                            ref={chunksCollapsibleTriggerRef}
                        >
                            <span className="mr-1">
                                {chunkCount === 1 ? `${chunkCount} chunk` : `${chunkCount} chunks`}
                            </span>

                            {chunkCount > 0 && (
                                <ChevronRightIcon className="size-4 duration-300 group-data-[state=open]:rotate-90" />
                            )}
                        </CollapsibleTrigger>

                        {document.createdDate && (
                            <span className="text-xs text-muted-foreground">
                                Created {new Date(document.createdDate).toLocaleDateString()}
                            </span>
                        )}

                        <span onClick={handleTagListClick} role="presentation">
                            <TagList
                                getRequest={(_id, newTags) => ({
                                    input: {
                                        knowledgeBaseDocumentId: document.id,
                                        tags: newTags.map((tag) => tag.name),
                                    },
                                })}
                                id={+document.id}
                                readOnly={!canEditKnowledgeBase}
                                remainingTags={convertedRemainingTags}
                                tags={convertedTags}
                                updateTagsMutation={updateTagsMutation}
                            />
                        </span>
                    </div>
                </div>

                <div className="flex items-center justify-end gap-x-4">
                    {statusBadge}

                    <KnowledgeBaseDocumentListItemDropdownMenu documentId={document.id} />
                </div>
            </div>
        </div>
    );
};

export default KnowledgeBaseDocumentListItem;
