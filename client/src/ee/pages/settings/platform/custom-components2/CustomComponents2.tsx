import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import CreateCustomComponentDialog from '@/ee/pages/settings/platform/custom-components/components/CreateCustomComponentDialog';
import UploadCustomComponentDialog from '@/ee/pages/settings/platform/custom-components/components/UploadCustomComponentDialog';
import {CUSTOM_COMPONENTS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListTable, {ListTableSkeleton} from '@/shared/components/list2/ListTable';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {parseListFilter} from '@/shared/components/list2/listSort';
import {useListControls} from '@/shared/components/list2/useListControls';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {CustomComponent, useCustomComponentsQuery} from '@/shared/middleware/graphql';
import {ChevronDownIcon, Link2Icon, PlusIcon, UploadIcon} from 'lucide-react';
import {useMemo} from 'react';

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

const preventMenuClose = (event: Event) => event.preventDefault();

interface NewCustomComponentMenuProps {
    align?: 'end' | 'start';
}

const NewCustomComponentMenu = ({align = 'end'}: NewCustomComponentMenuProps) => (
    <DropdownMenu>
        <DropdownMenuTrigger asChild>
            <Button>
                New Component
                <ChevronDownIcon />
            </Button>
        </DropdownMenuTrigger>

        <DropdownMenuContent align={align}>
            <CreateCustomComponentDialog
                trigger={<DropdownMenuItem icon={<PlusIcon />} label="New Component" onSelect={preventMenuClose} />}
            />

            <UploadCustomComponentDialog
                trigger={
                    <DropdownMenuItem icon={<UploadIcon />} label="Import Component" onSelect={preventMenuClose} />
                }
            />
        </DropdownMenuContent>
    </DropdownMenu>
);

const CustomComponents2 = () => {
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

    let header = (
        <Header
            centerTitle
            description="Add your own components to the catalog."
            position="main"
            right={
                <div className="flex items-center gap-2">
                    {showList && (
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
                    )}

                    {showList && <NewCustomComponentMenu />}
                </div>
            }
            title={
                <ListPageTitle
                    count={showList ? statusFilteredCustomComponents.length : undefined}
                    plural="custom components"
                    singular="custom component"
                    title="Custom Components"
                />
            }
        />
    );

    if (isLoading) {
        header = <ListHeaderSkeleton />;
    }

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
                actions={<NewCustomComponentMenu align="start" />}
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
        <LayoutContainer header={header} leftSidebarOpen={false}>
            <PageLoader errors={[error]} loading={false}>
                {content}
            </PageLoader>
        </LayoutContainer>
    );
};

export default CustomComponents2;
