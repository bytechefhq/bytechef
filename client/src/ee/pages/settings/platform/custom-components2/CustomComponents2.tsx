import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {CUSTOM_COMPONENTS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import ListTable, {ListTableSkeleton} from '@/shared/components/list2/ListTable';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {parseListFilter} from '@/shared/components/list2/listSort';
import {useListControls} from '@/shared/components/list2/useListControls';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {CustomComponent, useCustomComponentsQuery} from '@/shared/middleware/graphql';
import {Link2Icon} from 'lucide-react';
import {ReactNode, useMemo} from 'react';

import CustomComponentListColumnHeader, {
    CustomComponentSkeletonRow,
} from './components/CustomComponentListColumnHeader';
import CustomComponentRow2 from './components/CustomComponentRow2';
import {
    CUSTOM_COMPONENT_ROW_GRID_CLASS_NAME,
    CUSTOM_COMPONENT_SORT_KEYS,
    CUSTOM_COMPONENT_SORT_KEY_LABELS,
    CUSTOM_COMPONENT_STATUS_FILTERS,
    CUSTOM_COMPONENT_STATUS_FILTER_LABELS,
    type CustomComponentStatusFilterType,
    DEFAULT_CUSTOM_COMPONENT_SORT,
    DEFAULT_CUSTOM_COMPONENT_SORT_DIRECTIONS,
    compareCustomComponents,
    getCustomComponentSortDirectionLabel,
    matchesCustomComponentSearch,
    matchesCustomComponentStatusFilter,
} from './components/customComponentRowGrid';

const EMPTY_CUSTOM_COMPONENTS: CustomComponent[] = [];

interface CustomComponents2Props {
    emptyStateActions?: ReactNode;
}

const CustomComponents2 = ({emptyStateActions}: CustomComponents2Props) => {
    const {data, error, isLoading} = useCustomComponentsQuery();

    const customComponents = data?.customComponents ?? EMPTY_CUSTOM_COMPONENTS;

    const {searchParams, updateListSearchParams} = useListSearchParams(customComponents.length);

    const statusFilter = parseListFilter<CustomComponentStatusFilterType>(
        searchParams.get('status'),
        CUSTOM_COMPONENT_STATUS_FILTERS,
        'all'
    );

    const statusFilteredCustomComponents = useMemo(
        () =>
            customComponents.filter((customComponent) =>
                matchesCustomComponentStatusFilter(customComponent, statusFilter)
            ),
        [customComponents, statusFilter]
    );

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
        compareItems: compareCustomComponents,
        defaultSort: DEFAULT_CUSTOM_COMPONENT_SORT,
        defaultSortDirections: DEFAULT_CUSTOM_COMPONENT_SORT_DIRECTIONS,
        items: statusFilteredCustomComponents,
        matchesSearch: matchesCustomComponentSearch,
        sortKeys: CUSTOM_COMPONENT_SORT_KEYS,
    });

    const statusCounts = useMemo(
        () =>
            Object.fromEntries(
                CUSTOM_COMPONENT_STATUS_FILTERS.map((filter) => [
                    filter,
                    customComponents.filter((customComponent) =>
                        matchesCustomComponentStatusFilter(customComponent, filter)
                    ).length,
                ])
            ) as Record<CustomComponentStatusFilterType, number>,
        [customComponents]
    );

    const isFirstRun = !isLoading && !error && customComponents.length === 0;
    const showList = !isLoading && !error && customComponents.length > 0;

    const handleStatusFilterChange = (filter: CustomComponentStatusFilterType) =>
        updateListSearchParams({status: filter === 'all' ? undefined : filter});

    const handleClearSearch = () => {
        handleSearchTextChange('');

        updateListSearchParams({status: undefined});
    };

    let content = null;

    if (isLoading) {
        content = (
            <ListTableSkeleton
                columnHeader={<CustomComponentListColumnHeader />}
                label="Loading custom components"
                renderSkeletonRow={() => <CustomComponentSkeletonRow />}
                rowGridClassName={CUSTOM_COMPONENT_ROW_GRID_CLASS_NAME}
            />
        );
    } else if (isFirstRun) {
        content = (
            <EmptyState
                actions={emptyStateActions}
                description="Upload a JavaScript or Python file, or a Java jar, to add your own component to the catalog."
                docsLink={{href: CUSTOM_COMPONENTS_DOCUMENTATION_URL, label: 'How custom components work'}}
                icon={<Link2Icon />}
                title="No Custom Components"
            />
        );
    } else if (showList) {
        content = (
            <ListTable
                columnHeader={<CustomComponentListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />}
                itemCount={visibleItems.length}
                label="Custom components"
                listSearchText={listSearchText}
                onClearSearch={handleClearSearch}
                pluralLabel="custom components"
            >
                {visibleItems.map((customComponent) => (
                    <CustomComponentRow2 customComponent={customComponent} key={customComponent.id} />
                ))}
            </ListTable>
        );
    }

    return (
        <PageLoader errors={[error]} loading={false}>
            {showList && (
                <div className="flex items-center justify-between gap-2 px-6 pb-2">
                    <span
                        aria-label={`${statusFilteredCustomComponents.length} ${statusFilteredCustomComponents.length === 1 ? 'custom component' : 'custom components'}`}
                        className="text-sm font-medium text-content-neutral-secondary tabular-nums"
                    >
                        {statusFilteredCustomComponents.length}
                    </span>

                    <ListToolbar
                        counts={statusCounts}
                        defaultSortDirections={DEFAULT_CUSTOM_COMPONENT_SORT_DIRECTIONS}
                        filterLabels={CUSTOM_COMPONENT_STATUS_FILTER_LABELS}
                        filters={CUSTOM_COMPONENT_STATUS_FILTERS}
                        onFilterChange={handleStatusFilterChange}
                        onSearchTextChange={handleSearchTextChange}
                        onSortChange={handleSortChange}
                        searchInputRef={searchInputRef}
                        searchLabel="Search custom components"
                        searchPlaceholder="Search custom components"
                        searchText={searchText}
                        sort={sort}
                        sortDirectionLabel={getCustomComponentSortDirectionLabel}
                        sortKeyLabels={CUSTOM_COMPONENT_SORT_KEY_LABELS}
                        sortKeys={CUSTOM_COMPONENT_SORT_KEYS}
                        statusFilter={statusFilter}
                    />
                </div>
            )}

            {content}
        </PageLoader>
    );
};

export default CustomComponents2;
