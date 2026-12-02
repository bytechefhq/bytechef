import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import CreateKnowledgeBaseDialog from '@/pages/automation/knowledge-bases/components/CreateKnowledgeBaseDialog';
import KnowledgeBaseEmbeddingInactiveEmptyState from '@/pages/automation/knowledge-bases/components/KnowledgeBaseEmbeddingInactiveEmptyState';
import KnowledgeBasesEmptyState from '@/pages/automation/knowledge-bases/components/KnowledgeBasesEmptyState';
import KnowledgeBasesFilterTitle from '@/pages/automation/knowledge-bases/components/KnowledgeBasesFilterTitle';
import KnowledgeBasesLeftSidebarNav from '@/pages/automation/knowledge-bases/components/KnowledgeBasesLeftSidebarNav';
import useKnowledgeBaseEmbeddingActive from '@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBaseEmbeddingActive';
import useKnowledgeBases from '@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBases';
import KnowledgeBaseList from '@/pages/automation/knowledge-bases/components/knowledge-base-list/KnowledgeBaseList';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import StorageUsageBanner from '@/shared/components/StorageUsageBanner';
import CopilotButton from '@/shared/components/copilot/CopilotButton';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useKnowledgeBaseStorageUsageQuery} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {DatabaseIcon} from 'lucide-react';
import {useEffect} from 'react';

const KnowledgeBases = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const {allTags, error, filteredKnowledgeBases, isLoading, knowledgeBases, tagId, tagsByKnowledgeBaseData} =
        useKnowledgeBases();

    const {embeddingActive, isLoading: embeddingActiveLoading} = useKnowledgeBaseEmbeddingActive();

    const {data: storageUsageData} = useKnowledgeBaseStorageUsageQuery();

    const queryClient = useQueryClient();

    const initialLoadComplete = useInitialLoadComplete(isLoading || embeddingActiveLoading);
    const canCreateKnowledgeBase = useHasWorkspaceScope(currentWorkspaceId, 'KNOWLEDGE_BASE_CREATE');

    const showKnowledgeBases = embeddingActive && knowledgeBases.length > 0;

    const isLoaded = !isLoading && !embeddingActiveLoading;

    const isFirstRun = isLoaded && !tagId && knowledgeBases.length === 0;

    const leftSidebarHidden = isFirstRun || (isLoaded && !embeddingActive);

    const storageUsage = storageUsageData?.knowledgeBaseStorageUsage;

    useEffect(() => {
        return registerPostTurn(Source.KNOWLEDGE_BASE, () => {
            void queryClient.invalidateQueries({queryKey: ['knowledgeBases']});
            void queryClient.invalidateQueries({queryKey: ['knowledgeBaseTags']});
            void queryClient.invalidateQueries({queryKey: ['knowledgeBaseTagsByKnowledgeBase']});
        });
    }, [queryClient, registerPostTurn]);

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    position="main"
                    right={
                        embeddingActive &&
                        (knowledgeBases.length > 0 || !isLoading) && (
                            <div className="flex items-center gap-1">
                                <CopilotButton source={Source.KNOWLEDGE_BASE} />

                                {showKnowledgeBases && canCreateKnowledgeBase && (
                                    <CreateKnowledgeBaseDialog
                                        trigger={<Button>New Knowledge Base</Button>}
                                        workspaceId={String(currentWorkspaceId)}
                                    />
                                )}
                            </div>
                        )
                    }
                    title={
                        showKnowledgeBases ? (
                            <KnowledgeBasesFilterTitle
                                allTags={allTags}
                                tagsByKnowledgeBaseData={tagsByKnowledgeBaseData}
                            />
                        ) : (
                            leftSidebarHidden && 'Knowledge Bases'
                        )
                    }
                />
            }
            leftSidebarBody={embeddingActive && <KnowledgeBasesLeftSidebarNav />}
            leftSidebarHeader={<Header position="sidebar" title="Knowledge Bases" />}
            leftSidebarHidden={!initialLoadComplete || leftSidebarHidden}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error]} loading={isLoading || embeddingActiveLoading}>
                {isFirstRun ? (
                    <KnowledgeBasesEmptyState
                        canCreateKnowledgeBase={canCreateKnowledgeBase}
                        embeddingActive={embeddingActive}
                        workspaceId={String(currentWorkspaceId)}
                    />
                ) : !embeddingActive ? (
                    <KnowledgeBaseEmbeddingInactiveEmptyState />
                ) : (
                    <div className="flex size-full flex-col">
                        {storageUsage && (
                            <StorageUsageBanner
                                label="Knowledge base"
                                limitBytes={storageUsage.limitBytes}
                                percentage={storageUsage.percentage}
                                unlimited={storageUsage.unlimited}
                                usedBytes={storageUsage.usedBytes}
                            />
                        )}

                        <div className="flex flex-1">
                            {filteredKnowledgeBases.length > 0 ? (
                                <KnowledgeBaseList
                                    allTags={allTags}
                                    knowledgeBases={filteredKnowledgeBases}
                                    tagsByKnowledgeBaseData={tagsByKnowledgeBaseData}
                                />
                            ) : (
                                <EmptyList
                                    icon={<DatabaseIcon className="size-24 text-stroke-neutral-tertiary" />}
                                    message="No knowledge bases match the selected tag."
                                    title="No Matching Knowledge Bases"
                                />
                            )}
                        </div>
                    </div>
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default KnowledgeBases;
