import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {Breadcrumb, BreadcrumbItem, BreadcrumbList} from '@/components/ui/breadcrumb';
import {ToggleGroup, ToggleGroupItem} from '@/components/ui/toggle-group';
import KnowledgeBaseDropdownMenu from '@/pages/automation/knowledge-base/components/KnowledgeBaseDropdownMenu';
import KnowledgeBaseSearchInterface from '@/pages/automation/knowledge-base/components/KnowledgeBaseSearchInterface';
import UploadKnowledgeBaseDocumentDialog from '@/pages/automation/knowledge-base/components/UploadKnowledgeBaseDocumentDialog';
import useKnowledgeBasesListPath from '@/pages/automation/knowledge-base/components/hooks/useKnowledgeBasesListPath';
import useKnowledgeBase from '@/pages/automation/knowledge-base/hooks/useKnowledgeBase';
import useKnowledgeBaseCopilotRefresh from '@/pages/automation/knowledge-base/hooks/useKnowledgeBaseCopilotRefresh';
import CreateKnowledgeBaseDialog from '@/pages/automation/knowledge-bases/components/CreateKnowledgeBaseDialog';
import KnowledgeBaseEmbeddingInactiveEmptyState from '@/pages/automation/knowledge-bases/components/KnowledgeBaseEmbeddingInactiveEmptyState';
import useKnowledgeBaseEmbeddingActive from '@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBaseEmbeddingActive';
import useServerList from '@/pages/automation/servers2/hooks/useServerList';
import {SERVER_SORT_KEYS, type ServerListEntryI} from '@/pages/automation/servers2/utils/serverStatus';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ListPageBreadcrumbItem from '@/shared/components/ListPageBreadcrumbItem';
import CopilotButton from '@/shared/components/copilot/CopilotButton';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {KnowledgeBaseDocument} from '@/shared/middleware/graphql';
import {FileTextIcon, PlusIcon, UploadIcon} from 'lucide-react';
import {useMemo} from 'react';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import DocumentListSkeleton from './components/DocumentListSkeleton';
import KnowledgeBase2LeftSidebarNav from './components/KnowledgeBase2LeftSidebarNav';
import KnowledgeBaseDocumentList2 from './components/KnowledgeBaseDocumentList2';
import {DOCUMENT_SORT_KEY_LABELS, getDocumentSortDirectionLabel} from './components/documentRowGrid';

type KnowledgeBaseViewType = 'documents' | 'search';

interface DocumentEntryI extends ServerListEntryI {
    document: KnowledgeBaseDocument;
}

const KnowledgeBase2 = () => {
    const [searchParams, setSearchParams] = useSearchParams();

    const currentWorkspaceId = String(useWorkspaceStore((state) => state.currentWorkspaceId));

    const {documents, error, isLoading, knowledgeBase, knowledgeBaseId} = useKnowledgeBase();

    const {embeddingActive, isLoading: embeddingActiveLoading} = useKnowledgeBaseEmbeddingActive();

    const listPath = useKnowledgeBasesListPath();

    useKnowledgeBaseCopilotRefresh();

    const documentEntries = useMemo(
        () =>
            documents.map((document): DocumentEntryI => ({
                document,
                enabled: true,
                id: document.id,
                lastModifiedDate: document.createdDate ? new Date(document.createdDate) : undefined,
                name: document.document?.name || document.name,
                toolCount: document.chunks?.length || 0,
            })),
        [documents]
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
    } = useServerList(documentEntries);

    const view: KnowledgeBaseViewType = searchParams.get('view') === 'search' ? 'search' : 'documents';
    const loading = isLoading || embeddingActiveLoading;
    const embeddingMissing = !loading && !embeddingActive;
    const hasDocuments = documents.length > 0;

    const handleViewChange = (nextView: string) => {
        if (nextView !== 'documents' && nextView !== 'search') {
            return;
        }

        setSearchParams(
            (previousSearchParams) => {
                const nextSearchParams = new URLSearchParams(previousSearchParams);

                if (nextView === 'search') {
                    nextSearchParams.set('view', 'search');
                } else {
                    nextSearchParams.delete('view');
                }

                return nextSearchParams;
            },
            {replace: true}
        );
    };

    const uploadButton = <Button icon={<UploadIcon />} label="Upload" />;

    let header = <ListHeaderSkeleton />;

    if (!loading && knowledgeBase) {
        const documentCount = knowledgeBase.documents.length;

        header = (
            <Header
                centerTitle
                position="main"
                right={
                    !embeddingMissing && (
                        <div className="flex items-center gap-2">
                            {view === 'documents' && hasDocuments && (
                                <ListToolbar
                                    counts={{all: documents.length}}
                                    defaultSortDirections={{modified: 'desc', name: 'asc', tools: 'desc'}}
                                    filterLabels={{all: 'All'}}
                                    filters={['all']}
                                    onFilterChange={() => undefined}
                                    onSearchTextChange={handleSearchTextChange}
                                    onSortChange={handleSortChange}
                                    searchInputRef={searchInputRef}
                                    searchLabel="Search documents"
                                    searchPlaceholder="Search documents"
                                    searchText={searchText}
                                    sort={sort}
                                    sortDirectionLabel={getDocumentSortDirectionLabel}
                                    sortKeyLabels={DOCUMENT_SORT_KEY_LABELS}
                                    sortKeys={SERVER_SORT_KEYS}
                                    statusFilter="all"
                                />
                            )}

                            <ToggleGroup
                                aria-label="View"
                                onValueChange={handleViewChange}
                                size="sm"
                                type="single"
                                value={view}
                                variant="outline"
                            >
                                <ToggleGroupItem value="documents">Documents</ToggleGroupItem>

                                <ToggleGroupItem value="search">Search</ToggleGroupItem>
                            </ToggleGroup>

                            <UploadKnowledgeBaseDocumentDialog
                                knowledgeBaseId={knowledgeBaseId}
                                trigger={uploadButton}
                            />

                            <CopilotButton parameters={{knowledgeBaseId}} source={Source.KNOWLEDGE_BASE} />

                            <KnowledgeBaseDropdownMenu knowledgeBase={knowledgeBase} />
                        </div>
                    )
                }
                title={
                    <div className="flex min-w-0 items-baseline gap-3">
                        <Breadcrumb className="max-w-full min-w-0 flex-none">
                            <BreadcrumbList className="flex-nowrap">
                                <ListPageBreadcrumbItem label="Knowledge Bases" to={listPath} />

                                <BreadcrumbItem className="min-w-0 text-content-neutral-primary">
                                    <h1
                                        className="truncate font-semibold"
                                        title={knowledgeBase.description || undefined}
                                    >
                                        {knowledgeBase.name}
                                    </h1>
                                </BreadcrumbItem>
                            </BreadcrumbList>
                        </Breadcrumb>

                        <span className="hidden min-w-0 truncate text-sm text-content-neutral-secondary tabular-nums lg:block">
                            {`${documentCount} ${documentCount === 1 ? 'document' : 'documents'} · ${knowledgeBase.maxChunkSize} chunk size · ${knowledgeBase.overlap} overlap`}
                        </span>
                    </div>
                }
            />
        );
    }

    let content = <DocumentListSkeleton />;

    if (embeddingMissing) {
        content = <KnowledgeBaseEmbeddingInactiveEmptyState />;
    } else if (!loading && knowledgeBase) {
        if (view === 'search') {
            content = (
                <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
                    <KnowledgeBaseSearchInterface knowledgeBaseId={knowledgeBaseId} />
                </div>
            );
        } else if (!hasDocuments) {
            content = (
                <EmptyState
                    actions={
                        <UploadKnowledgeBaseDocumentDialog knowledgeBaseId={knowledgeBaseId} trigger={uploadButton} />
                    }
                    description="Upload files and they are split into chunks your agents can search."
                    icon={<FileTextIcon />}
                    title="No documents yet"
                />
            );
        } else {
            content = (
                <KnowledgeBaseDocumentList2
                    documents={visibleServers.map((entry) => entry.document)}
                    knowledgeBaseId={knowledgeBaseId}
                    listSearchText={listSearchText}
                    onClearSearch={() => handleSearchTextChange('')}
                    onColumnSortClick={handleColumnSortClick}
                    sort={sort}
                />
            );
        }
    }

    return (
        <LayoutContainer
            header={header}
            leftSidebarBody={<KnowledgeBase2LeftSidebarNav />}
            leftSidebarHeader={
                <Header
                    position="sidebar"
                    right={
                        <CreateKnowledgeBaseDialog
                            trigger={
                                <Button
                                    aria-label="Create knowledge base"
                                    className="hover:bg-surface-neutral-secondary-hover dark:hover:bg-surface-neutral-secondary-hover"
                                    icon={<PlusIcon className="size-4" />}
                                    size="icon"
                                    variant="ghost"
                                />
                            }
                            workspaceId={currentWorkspaceId}
                        />
                    }
                    title="Knowledge Bases"
                />
            }
            leftSidebarHidden={embeddingMissing}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error]} loading={false}>
                {content}
            </PageLoader>
        </LayoutContainer>
    );
};

export default KnowledgeBase2;
