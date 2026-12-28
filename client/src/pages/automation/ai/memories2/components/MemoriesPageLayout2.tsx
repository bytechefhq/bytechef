import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import EmptyState from '@/components/EmptyState/EmptyState';
import ComponentsTabToolbar from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import {AiAutoMemoryI} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {MEMORIES_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import FilterBadges from '@/shared/components/filters/FilterBadges';
import FilterMenu, {
    type FilterGroupI,
    hasActiveFilters,
    resetFilterGroups,
} from '@/shared/components/filters/FilterMenu';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListTable from '@/shared/components/list2/ListTable';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {useListControls} from '@/shared/components/list2/useListControls';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {BrainIcon, FilterXIcon, TriangleAlertIcon} from 'lucide-react';
import {ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import MemoriesListSkeleton, {MemoriesListColumnHeader, type MemoryColumnI} from './MemoriesListSkeleton';
import {
    DEFAULT_MEMORY_SORT,
    DEFAULT_MEMORY_SORT_DIRECTIONS,
    MEMORY_SORT_KEYS,
    MEMORY_SORT_KEY_LABELS,
    compareMemories,
    getMemorySortDirectionLabel,
    matchesMemorySearch,
} from './memoryRowGrid';

interface LoadErrorI {
    message: string;
    onRetry: () => void;
}

interface MemoriesPageLayout2Props<MemoryType extends AiAutoMemoryI> {
    children: ReactNode;
    columns: MemoryColumnI[];
    description: string;
    emptyStateDescription: string;
    filterGroups: FilterGroupI[];
    filterLoadError?: LoadErrorI;
    gridClassName: string;
    isLoading: boolean;
    loadError?: LoadErrorI;
    memories: MemoryType[] | undefined;
    renderRow: (memory: MemoryType) => ReactNode;
    tabbed?: boolean;
}

const NO_MEMORIES: AiAutoMemoryI[] = [];

const getCountLabel = (count: number) => (count === 1 ? 'memory' : 'memories');

const MemoriesNotices = ({
    filterGroups,
    filterLoadError,
}: Pick<MemoriesPageLayout2Props<AiAutoMemoryI>, 'filterGroups' | 'filterLoadError'>) => (
    <>
        {hasActiveFilters(filterGroups) && (
            <div className="flex flex-wrap items-center gap-2">
                <FilterBadges groups={filterGroups} />
            </div>
        )}

        {filterLoadError && (
            <div
                className="flex items-center gap-3 rounded-md border border-stroke-neutral-secondary px-4 py-2 text-sm text-content-neutral-secondary"
                role="alert"
            >
                <TriangleAlertIcon className="size-4 shrink-0" />

                <span className="flex-1">{filterLoadError.message}</span>

                <Button label="Retry" onClick={filterLoadError.onRetry} size="sm" variant="outline" />
            </div>
        )}
    </>
);

const MemoriesPageLayout2 = <MemoryType extends AiAutoMemoryI>({
    children,
    columns,
    description,
    emptyStateDescription,
    filterGroups,
    filterLoadError,
    gridClassName,
    isLoading,
    loadError,
    memories,
    renderRow,
    tabbed = false,
}: MemoriesPageLayout2Props<MemoryType>) => {
    const items = memories || (NO_MEMORIES as MemoryType[]);

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems,
    } = useListControls({
        compareItems: compareMemories,
        defaultSort: DEFAULT_MEMORY_SORT,
        defaultSortDirections: DEFAULT_MEMORY_SORT_DIRECTIONS,
        items,
        matchesSearch: matchesMemorySearch,
        sortKeys: MEMORY_SORT_KEYS,
    });

    const filtersActive = hasActiveFilters(filterGroups);
    const showList = !isLoading && !loadError && items.length > 0;

    const notices = (filtersActive || filterLoadError) && (
        <MemoriesNotices filterGroups={filterGroups} filterLoadError={filterLoadError} />
    );

    const toolbar = (
        <>
            {filterGroups.length > 0 && (items.length > 0 || filtersActive) && (
                <FilterMenu groups={filterGroups} title="Filter Memories" />
            )}

            {showList && (
                <ListToolbar
                    counts={{all: items.length}}
                    defaultSortDirections={DEFAULT_MEMORY_SORT_DIRECTIONS}
                    filterLabels={{all: 'All'}}
                    filters={['all']}
                    onFilterChange={() => undefined}
                    onSearchTextChange={handleSearchTextChange}
                    onSortChange={handleSortChange}
                    searchInputRef={searchInputRef}
                    searchLabel="Search memories"
                    searchPlaceholder="Search memories"
                    searchText={searchText}
                    sort={sort}
                    sortDirectionLabel={getMemorySortDirectionLabel}
                    sortKeyLabels={MEMORY_SORT_KEY_LABELS}
                    sortKeys={MEMORY_SORT_KEYS}
                    statusFilter="all"
                />
            )}
        </>
    );

    let header = (
        <Header
            centerTitle
            description={description}
            position="main"
            right={<div className="flex items-center gap-2">{toolbar}</div>}
            title={
                <ListPageTitle
                    count={loadError ? undefined : items.length}
                    plural="memories"
                    singular="memory"
                    title="AI Memories"
                />
            }
        />
    );

    if (isLoading) {
        header = <ListHeaderSkeleton />;
    }

    let content = (
        <EmptyState
            actions={<Button label="Clear filters" onClick={() => resetFilterGroups(filterGroups)} variant="outline" />}
            description="No memories match the selected filters."
            icon={<FilterXIcon />}
            title="No matching memories"
        />
    );

    if (isLoading) {
        content = <MemoriesListSkeleton columns={columns} gridClassName={gridClassName} />;
    } else if (loadError) {
        content = (
            <EmptyList
                button={<Button label="Retry" onClick={loadError.onRetry} variant="outline" />}
                className="mx-auto max-w-2xl px-6"
                icon={<TriangleAlertIcon className="size-24 text-stroke-neutral-tertiary" />}
                message={loadError.message}
                title="Could not load memories"
            />
        );
    } else if (showList) {
        content = (
            <ListTable
                columnHeader={
                    <MemoriesListColumnHeader
                        columns={columns}
                        gridClassName={gridClassName}
                        onColumnSortClick={handleColumnSortClick}
                        sort={sort}
                    />
                }
                itemCount={visibleItems.length}
                label="Memories"
                listSearchText={listSearchText}
                onClearSearch={() => handleSearchTextChange('')}
                pluralLabel="memories"
                top={notices}
            >
                {visibleItems.map((memory) => renderRow(memory))}
            </ListTable>
        );
    } else if (!filtersActive) {
        content = (
            <EmptyState
                description={emptyStateDescription}
                docsLink={{href: MEMORIES_DOCUMENTATION_URL, label: 'How memories work'}}
                icon={<BrainIcon />}
                title="No memories yet"
            />
        );
    }

    const body = (
        <>
            <div className="flex w-full flex-1 flex-col">
                {!showList && !isLoading && notices && (
                    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME, 'pb-0')}>{notices}</div>
                )}

                {showList || isLoading ? (
                    content
                ) : (
                    <div className="flex flex-1 items-center justify-center">{content}</div>
                )}
            </div>

            {children}
        </>
    );

    if (tabbed) {
        return (
            <>
                <ComponentsTabToolbar
                    count={showList ? items.length : undefined}
                    countLabel={getCountLabel(items.length)}
                >
                    {!isLoading && toolbar}
                </ComponentsTabToolbar>

                {body}
            </>
        );
    }

    return (
        <LayoutContainer header={header} leftSidebarOpen={false}>
            {body}
        </LayoutContainer>
    );
};

export default MemoriesPageLayout2;
