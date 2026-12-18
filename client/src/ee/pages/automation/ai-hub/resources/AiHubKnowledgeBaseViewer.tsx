import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import getAiHubResourceLoadState from '@/ee/pages/automation/ai-hub/resources/getAiHubResourceLoadState';
import KnowledgeBaseContent from '@/pages/automation/knowledge-base/components/KnowledgeBaseContent';
import useKnowledgeBase from '@/pages/automation/knowledge-base/hooks/useKnowledgeBase';
import useKnowledgeBaseEmbeddingActive from '@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBaseEmbeddingActive';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useKnowledgeBasesQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

const AiHubKnowledgeBaseViewer = ({onClose, resourceId}: AiHubResourceViewerProps) => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {documents, error, failureReason, isLoading, knowledgeBase} = useKnowledgeBase(resourceId);

    const {embeddingActive, isLoading: embeddingActiveLoading} = useKnowledgeBaseEmbeddingActive();

    const loadError = failureReason ?? error;

    const {
        data: knowledgeBasesData,
        isFetching: knowledgeBasesFetching,
        isLoading: knowledgeBasesLoading,
    } = useKnowledgeBasesQuery(
        {environmentId: String(currentEnvironmentId), workspaceId: String(workspaceId)},
        {enabled: loadError != null && workspaceId != null}
    );

    const isListed = knowledgeBasesData?.knowledgeBases?.some((item) => item?.id === resourceId);

    const loadState = getAiHubResourceLoadState({
        error: loadError,
        isListFetching: knowledgeBasesFetching,
        isListLoading: knowledgeBasesLoading,
        isListed,
        isLoading,
        isResourceLoaded: knowledgeBase != null,
    });

    if (loadState === 'loading' || embeddingActiveLoading) {
        return <AiHubViewerLoading label="Loading knowledge base..." />;
    }

    if (loadState === 'failed') {
        return <AiHubViewerMessage message="Failed to load the knowledge base." />;
    }

    if (loadState === 'missing' || !knowledgeBase) {
        return <AiHubViewerMessage message="This knowledge base no longer exists. It may have been deleted." />;
    }

    return (
        <div className="size-full overflow-y-auto p-3">
            <KnowledgeBaseContent
                documents={documents}
                embeddingActive={embeddingActive}
                knowledgeBase={knowledgeBase}
                onDeleted={onClose}
            />
        </div>
    );
};

export default AiHubKnowledgeBaseViewer;
