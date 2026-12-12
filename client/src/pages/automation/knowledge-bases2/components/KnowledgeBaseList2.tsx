import Button from '@/components/Button/Button';
import {type ServerSortKeyType} from '@/pages/automation/servers2/utils/serverStatus';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {KnowledgeBase, Tag} from '@/shared/middleware/graphql';
import {twMerge} from 'tailwind-merge';

import {KnowledgeBaseListColumnHeader} from './KnowledgeBaseListSkeleton';
import KnowledgeBaseRow2 from './KnowledgeBaseRow2';

interface KnowledgeBaseList2Props {
    allTags: Tag[];
    knowledgeBases: KnowledgeBase[];
    listSearchText: string;
    onClearSearch: () => void;
    onColumnSortClick: (key: ServerSortKeyType) => void;
    sort: ListSortI<ServerSortKeyType>;
    tagsByKnowledgeBaseId: Map<string, Tag[]>;
}

const KnowledgeBaseList2 = ({
    allTags,
    knowledgeBases,
    listSearchText,
    onClearSearch,
    onColumnSortClick,
    sort,
    tagsByKnowledgeBaseId,
}: KnowledgeBaseList2Props) => (
    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
        <style>{LIST_VIEW_TRANSITION_CSS}</style>

        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            {knowledgeBases.length > 0 ? (
                <>
                    <KnowledgeBaseListColumnHeader onColumnSortClick={onColumnSortClick} sort={sort} />

                    <ul aria-label="Knowledge bases" role="list">
                        {knowledgeBases.map((knowledgeBase) => {
                            const tags = tagsByKnowledgeBaseId.get(knowledgeBase.id) ?? [];

                            const tagIds = new Set(tags.map((tag) => tag.id));

                            return (
                                <KnowledgeBaseRow2
                                    key={knowledgeBase.id}
                                    knowledgeBase={knowledgeBase}
                                    remainingTags={allTags.filter((tag) => !tagIds.has(tag.id))}
                                    tags={tags}
                                />
                            );
                        })}
                    </ul>
                </>
            ) : (
                <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                    <p className="text-sm text-content-neutral-secondary">
                        {`No knowledge bases match “${listSearchText.trim()}”.`}
                    </p>

                    <Button label="Clear search" onClick={onClearSearch} size="sm" variant="outline" />
                </div>
            )}
        </div>
    </div>
);

export default KnowledgeBaseList2;
