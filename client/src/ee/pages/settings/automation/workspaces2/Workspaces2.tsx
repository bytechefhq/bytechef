import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import WorkspaceDialog from '@/ee/pages/settings/automation/workspaces/components/WorkspaceDialog';
import useOpenWorkspaceProjects from '@/ee/pages/settings/automation/workspaces/hooks/useOpenWorkspaceProjects';
import {useGetWorkspacesQuery} from '@/ee/shared/queries/automation/workspaces.queries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WORKSPACES_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListTable from '@/shared/components/list2/ListTable';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {useListControls} from '@/shared/components/list2/useListControls';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {Workspace} from '@/shared/middleware/automation/configuration';
import {ZapIcon} from 'lucide-react';
import {useState} from 'react';

import WorkspaceListSkeleton, {WorkspaceListColumnHeader} from './components/WorkspaceListSkeleton';
import WorkspaceRow2 from './components/WorkspaceRow2';
import {
    DEFAULT_WORKSPACE_SORT,
    DEFAULT_WORKSPACE_SORT_DIRECTIONS,
    WORKSPACE_SORT_KEYS,
    WORKSPACE_SORT_KEY_LABELS,
    compareWorkspaces,
    getWorkspaceSortDirectionLabel,
    matchesWorkspaceSearch,
} from './components/workspaceRowGrid';

const EMPTY_WORKSPACES: Workspace[] = [];

const Workspaces2 = () => {
    const [previousCurrentWorkspaceId, setPreviousCurrentWorkspaceId] = useState<number | null>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data, error, isLoading} = useGetWorkspacesQuery();

    const openWorkspaceProjects = useOpenWorkspaceProjects();

    const workspaces = data ?? EMPTY_WORKSPACES;

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems: visibleWorkspaces,
    } = useListControls({
        compareItems: compareWorkspaces,
        defaultSort: DEFAULT_WORKSPACE_SORT,
        defaultSortDirections: DEFAULT_WORKSPACE_SORT_DIRECTIONS,
        items: workspaces,
        matchesSearch: matchesWorkspaceSearch,
        sortKeys: WORKSPACE_SORT_KEYS,
    });

    const displayedCurrentWorkspaceId = previousCurrentWorkspaceId ?? currentWorkspaceId;

    const isFirstRun = !isLoading && !error && workspaces.length === 0;
    const showList = !isLoading && !error && workspaces.length > 0;

    const handleWorkspaceOpen = (workspaceId: number) => {
        setPreviousCurrentWorkspaceId(currentWorkspaceId ?? null);

        openWorkspaceProjects(workspaceId);
    };

    let header = (
        <Header
            centerTitle
            description="Group projects and control who can see them."
            position="main"
            right={
                showList && (
                    <div className="flex items-center gap-2">
                        <ListToolbar
                            counts={{all: workspaces.length}}
                            defaultSortDirections={DEFAULT_WORKSPACE_SORT_DIRECTIONS}
                            filterLabels={{all: 'All'}}
                            filters={['all']}
                            onFilterChange={() => undefined}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search workspaces"
                            searchPlaceholder="Search workspaces"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getWorkspaceSortDirectionLabel}
                            sortKeyLabels={WORKSPACE_SORT_KEY_LABELS}
                            sortKeys={WORKSPACE_SORT_KEYS}
                            statusFilter="all"
                        />

                        <WorkspaceDialog triggerNode={<Button>New Workspace</Button>} />
                    </div>
                )
            }
            title={
                <ListPageTitle
                    count={showList ? workspaces.length : undefined}
                    plural="workspaces"
                    singular="workspace"
                    title="Workspaces"
                />
            }
        />
    );

    if (isLoading) {
        header = <ListHeaderSkeleton />;
    }

    let content = null;

    if (isLoading) {
        content = <WorkspaceListSkeleton />;
    } else if (isFirstRun) {
        content = (
            <EmptyState
                actions={<WorkspaceDialog triggerNode={<Button>New Workspace</Button>} />}
                description="A workspace groups projects, connections, data tables and knowledge bases, and controls who can see them."
                docsLink={{href: WORKSPACES_DOCUMENTATION_URL, label: 'How workspaces work'}}
                icon={<ZapIcon />}
                title="No Workspaces"
            />
        );
    } else if (showList) {
        content = (
            <ListTable
                columnHeader={<WorkspaceListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />}
                itemCount={visibleWorkspaces.length}
                label="Workspaces"
                listSearchText={listSearchText}
                onClearSearch={() => handleSearchTextChange('')}
                pluralLabel="workspaces"
            >
                {visibleWorkspaces.map((workspace) => (
                    <WorkspaceRow2
                        isCurrentWorkspace={workspace.id === displayedCurrentWorkspaceId}
                        key={workspace.id}
                        onOpen={handleWorkspaceOpen}
                        workspace={workspace}
                    />
                ))}
            </ListTable>
        );
    }

    return (
        <LayoutContainer header={header} leftSidebarOpen={false}>
            <PageLoader errors={[error]} loading={false}>
                {content}
            </PageLoader>
        </LayoutContainer>
    );
};

export default Workspaces2;
