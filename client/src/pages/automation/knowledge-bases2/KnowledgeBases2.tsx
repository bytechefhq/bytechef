import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import CreateKnowledgeBaseDialog from '@/pages/automation/knowledge-bases/components/CreateKnowledgeBaseDialog';
import KnowledgeBaseEmbeddingInactiveEmptyState from '@/pages/automation/knowledge-bases/components/KnowledgeBaseEmbeddingInactiveEmptyState';
import KnowledgeBasesEmptyState from '@/pages/automation/knowledge-bases/components/KnowledgeBasesEmptyState';
import useKnowledgeBaseEmbeddingActive from '@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBaseEmbeddingActive';
import useKnowledgeBases from '@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBases';
import useServerList from '@/pages/automation/servers2/hooks/useServerList';
import {SERVER_SORT_KEYS, type ServerListEntryI} from '@/pages/automation/servers2/utils/serverStatus';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import StorageUsageBanner from '@/shared/components/StorageUsageBanner';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {KnowledgeBase, Tag, useKnowledgeBaseStorageUsageQuery} from '@/shared/middleware/graphql';
import {FilterXIcon} from 'lucide-react';
import {useMemo} from 'react';

import KnowledgeBaseList2 from './components/KnowledgeBaseList2';
import KnowledgeBaseListSkeleton from './components/KnowledgeBaseListSkeleton';
import KnowledgeBases2LeftSidebarNav from './components/KnowledgeBases2LeftSidebarNav';
import {KNOWLEDGE_BASE_SORT_KEY_LABELS, getKnowledgeBaseSortDirectionLabel} from './components/knowledgeBaseRowGrid';

interface KnowledgeBaseEntryI extends ServerListEntryI {
    knowledgeBase: KnowledgeBase;
}

const KnowledgeBases2 = () => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const currentWorkspaceId = String(workspaceId);

    const {allTags, error, filteredKnowledgeBases, isLoading, knowledgeBases, tagId, tagsByKnowledgeBaseData} =
        useKnowledgeBases();

    const {embeddingActive, isLoading: embeddingActiveLoading} = useKnowledgeBaseEmbeddingActive();

    const canCreateKnowledgeBase = useHasWorkspaceScope(workspaceId, 'KNOWLEDGE_BASE_CREATE');

    const {data: storageUsageData} = useKnowledgeBaseStorageUsageQuery();

    const knowledgeBaseEntries = useMemo(
        () =>
            filteredKnowledgeBases.map((knowledgeBase): KnowledgeBaseEntryI => ({
                enabled: true,
                id: knowledgeBase.id,
                knowledgeBase,
                lastModifiedDate: knowledgeBase.lastModifiedDate ? new Date(knowledgeBase.lastModifiedDate) : undefined,
                name: knowledgeBase.name,
                toolCount: knowledgeBase.maxChunkSize ?? 0,
            })),
        [filteredKnowledgeBases]
    );

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleServers,
    } = useServerList(knowledgeBaseEntries);

    const tagsByKnowledgeBaseId = useMemo(
        () =>
            new Map(
                tagsByKnowledgeBaseData.map((entry) => [
                    String(entry.knowledgeBaseId),
                    (entry.tags ?? []).filter((tag): tag is Tag => tag != null),
                ])
            ),
        [tagsByKnowledgeBaseData]
    );

    const loading = isLoading || embeddingActiveLoading;
    const isFirstRun = !loading && !error && !tagId && knowledgeBases.length === 0;
    const embeddingMissing = !loading && !embeddingActive;
    const showList = !loading && embeddingActive && filteredKnowledgeBases.length > 0;
    const storageUsage = storageUsageData?.knowledgeBaseStorageUsage;

    const pageTitle = useMemo(() => {
        if (!tagId) {
            return 'All knowledge bases';
        }

        const tagName = allTags.find((tag) => String(tag.id) === tagId)?.name;

        return tagName ? `Tagged “${tagName}”` : 'Tagged';
    }, [allTags, tagId]);

    let header = (
        <Header
            centerTitle={true}
            position="main"
            right={
                <div className="flex items-center gap-2">
                    {showList && (
                        <ListToolbar
                            counts={{all: filteredKnowledgeBases.length}}
                            defaultSortDirections={{modified: 'desc', name: 'asc', tools: 'desc'}}
                            filterLabels={{all: 'All'}}
                            filters={['all']}
                            onFilterChange={() => undefined}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search knowledge bases"
                            searchPlaceholder="Search knowledge bases"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getKnowledgeBaseSortDirectionLabel}
                            sortKeyLabels={KNOWLEDGE_BASE_SORT_KEY_LABELS}
                            sortKeys={SERVER_SORT_KEYS}
                            statusFilter="all"
                        />
                    )}

                    {canCreateKnowledgeBase && (
                        <CreateKnowledgeBaseDialog
                            claimsCreateIntent={true}
                            trigger={<Button>New Knowledge Base</Button>}
                            workspaceId={currentWorkspaceId}
                        />
                    )}
                </div>
            }
            title={
                <h1 className="flex items-baseline gap-2">
                    <span className="truncate font-semibold">{pageTitle}</span>

                    <span
                        aria-label={`${filteredKnowledgeBases.length} ${filteredKnowledgeBases.length === 1 ? 'knowledge base' : 'knowledge bases'}`}
                        className="text-base font-medium text-content-neutral-secondary tabular-nums"
                    >
                        {filteredKnowledgeBases.length}
                    </span>
                </h1>
            }
        />
    );

    if (loading) {
        header = <ListHeaderSkeleton />;
    } else if (isFirstRun || embeddingMissing) {
        header = <Header centerTitle position="main" title="Knowledge Bases" />;
    }

    let content = (
        <EmptyState description="Try a different tag." icon={<FilterXIcon />} title="No matching knowledge bases" />
    );

    if (loading) {
        content = <KnowledgeBaseListSkeleton />;
    } else if (isFirstRun) {
        content = (
            <KnowledgeBasesEmptyState
                canCreateKnowledgeBase={canCreateKnowledgeBase}
                embeddingActive={embeddingActive}
                workspaceId={currentWorkspaceId}
            />
        );
    } else if (embeddingMissing) {
        content = <KnowledgeBaseEmbeddingInactiveEmptyState />;
    } else if (showList) {
        content = (
            <KnowledgeBaseList2
                allTags={allTags}
                knowledgeBases={visibleServers.map((entry) => entry.knowledgeBase)}
                listSearchText={listSearchText}
                onClearSearch={() => handleSearchTextChange('')}
                onColumnSortClick={handleColumnSortClick}
                sort={sort}
                tagsByKnowledgeBaseId={tagsByKnowledgeBaseId}
            />
        );
    }

    return (
        <LayoutContainer
            header={header}
            leftSidebarBody={<KnowledgeBases2LeftSidebarNav />}
            leftSidebarHeader={<Header position="sidebar" title="Knowledge Bases" />}
            leftSidebarHidden={isFirstRun || embeddingMissing}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error]} loading={false}>
                {storageUsage && showList && (
                    <StorageUsageBanner
                        label="Knowledge base"
                        limitBytes={storageUsage.limitBytes}
                        percentage={storageUsage.percentage}
                        unlimited={storageUsage.unlimited}
                        usedBytes={storageUsage.usedBytes}
                    />
                )}

                {content}
            </PageLoader>
        </LayoutContainer>
    );
};

export default KnowledgeBases2;
