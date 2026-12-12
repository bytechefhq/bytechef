import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import useKnowledgeBaseDocumentList from '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentList';
import useKnowledgeBaseDocumentListItemDeleteDialog from '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentListItemDeleteDialog';
import {type ServerSortKeyType} from '@/pages/automation/servers2/utils/serverStatus';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {KnowledgeBaseDocument} from '@/shared/middleware/graphql';
import {twMerge} from 'tailwind-merge';

import {DocumentListColumnHeader} from './DocumentListSkeleton';
import KnowledgeBaseDocumentRow2 from './KnowledgeBaseDocumentRow2';

interface KnowledgeBaseDocumentList2Props {
    documents: KnowledgeBaseDocument[];
    knowledgeBaseId: string;
    listSearchText: string;
    onClearSearch: () => void;
    onColumnSortClick: (key: ServerSortKeyType) => void;
    sort: ListSortI<ServerSortKeyType>;
}

const KnowledgeBaseDocumentList2 = ({
    documents,
    knowledgeBaseId,
    listSearchText,
    onClearSearch,
    onColumnSortClick,
    sort,
}: KnowledgeBaseDocumentList2Props) => {
    const {getRemainingTagsForDocument, getTagsForDocument} = useKnowledgeBaseDocumentList({knowledgeBaseId});

    const {
        handleClose: handleDeleteDialogClose,
        handleConfirm: handleDeleteConfirm,
        isPending: isDeletePending,
        open: deleteDialogOpen,
    } = useKnowledgeBaseDocumentListItemDeleteDialog({knowledgeBaseId});

    return (
        <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
            <style>{LIST_VIEW_TRANSITION_CSS}</style>

            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                {documents.length > 0 ? (
                    <>
                        <DocumentListColumnHeader onColumnSortClick={onColumnSortClick} sort={sort} />

                        <ul aria-label="Documents" role="list">
                            {documents.map((document) => (
                                <KnowledgeBaseDocumentRow2
                                    document={document}
                                    key={document.id}
                                    knowledgeBaseId={knowledgeBaseId}
                                    remainingTags={getRemainingTagsForDocument(document.id)}
                                    tags={getTagsForDocument(document.id)}
                                />
                            ))}
                        </ul>
                    </>
                ) : (
                    <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                        <p className="text-sm text-content-neutral-secondary">
                            {`No documents match “${listSearchText.trim()}”.`}
                        </p>

                        <Button label="Clear search" onClick={onClearSearch} size="sm" variant="outline" />
                    </div>
                )}
            </div>

            <AlertDialog
                isPending={isDeletePending}
                onCancel={handleDeleteDialogClose}
                onConfirm={handleDeleteConfirm}
                open={deleteDialogOpen}
            />
        </div>
    );
};

export default KnowledgeBaseDocumentList2;
