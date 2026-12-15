import KnowledgeBaseInfoCard from '@/pages/automation/knowledge-base/components/KnowledgeBaseInfoCard';
import KnowledgeBaseTabs from '@/pages/automation/knowledge-base/components/KnowledgeBaseTabs';
import KnowledgeBaseEmbeddingInactiveEmptyState from '@/pages/automation/knowledge-bases/components/KnowledgeBaseEmbeddingInactiveEmptyState';
import {KnowledgeBase, KnowledgeBaseDocument} from '@/shared/middleware/graphql';
import {twMerge} from 'tailwind-merge';

interface KnowledgeBaseContentProps {
    className?: string;
    documents: KnowledgeBaseDocument[];
    embeddingActive: boolean;
    knowledgeBase?: KnowledgeBase & {documents: KnowledgeBaseDocument[]};
    onDeleted?: () => void;
}

const KnowledgeBaseContent = ({
    className,
    documents,
    embeddingActive,
    knowledgeBase,
    onDeleted,
}: KnowledgeBaseContentProps) => {
    if (!embeddingActive) {
        return <KnowledgeBaseEmbeddingInactiveEmptyState />;
    }

    if (!knowledgeBase) {
        return null;
    }

    return (
        <div className={twMerge('flex h-full w-full flex-col self-start', className)}>
            <KnowledgeBaseInfoCard knowledgeBase={knowledgeBase} onDeleted={onDeleted} />

            <KnowledgeBaseTabs documents={documents} knowledgeBaseId={knowledgeBase.id} />
        </div>
    );
};

export default KnowledgeBaseContent;
