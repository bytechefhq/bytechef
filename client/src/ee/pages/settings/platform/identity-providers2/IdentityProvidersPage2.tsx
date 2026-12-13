import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import DeleteIdentityProviderAlertDialog from '@/ee/pages/settings/platform/identity-providers/components/DeleteIdentityProviderAlertDialog';
import IdentityProviderDialog from '@/ee/pages/settings/platform/identity-providers/components/IdentityProviderDialog';
import useDeleteIdentityProviderAlertDialog from '@/ee/pages/settings/platform/identity-providers/components/hooks/useDeleteIdentityProviderAlertDialog';
import useIdentityProviderDialog from '@/ee/pages/settings/platform/identity-providers/components/hooks/useIdentityProviderDialog';
import useIdentityProvidersTable from '@/ee/pages/settings/platform/identity-providers/components/hooks/useIdentityProvidersTable';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListTable, {ListTableSkeleton} from '@/shared/components/list2/ListTable';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {parseListFilter} from '@/shared/components/list2/listSort';
import {useListControls} from '@/shared/components/list2/useListControls';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {PlusIcon, ShieldCheckIcon} from 'lucide-react';
import {useMemo} from 'react';

import IdentityProviderListColumnHeader, {
    IdentityProviderSkeletonRow,
} from './components/IdentityProviderListColumnHeader';
import IdentityProviderRow2 from './components/IdentityProviderRow2';
import {
    DEFAULT_IDENTITY_PROVIDER_SORT,
    DEFAULT_IDENTITY_PROVIDER_SORT_DIRECTIONS,
    IDENTITY_PROVIDER_PROTOCOL_FILTERS,
    IDENTITY_PROVIDER_PROTOCOL_FILTER_LABELS,
    IDENTITY_PROVIDER_ROW_GRID_CLASS_NAME,
    IDENTITY_PROVIDER_SORT_KEYS,
    IDENTITY_PROVIDER_SORT_KEY_LABELS,
    type IdentityProviderProtocolFilterType,
    compareIdentityProviders,
    getIdentityProviderSortDirectionLabel,
    matchesIdentityProviderProtocolFilter,
    matchesIdentityProviderSearch,
} from './utils/identityProviderList';

export default function IdentityProvidersPage2() {
    const {error, identityProviders, isLoading} = useIdentityProvidersTable();
    const {handleOpen: handleOpenDelete} = useDeleteIdentityProviderAlertDialog();
    const {handleOpenCreate, handleOpenEdit} = useIdentityProviderDialog();

    const {searchParams, updateListSearchParams} = useListSearchParams(identityProviders.length);

    const protocolFilter = parseListFilter<IdentityProviderProtocolFilterType>(
        searchParams.get('type'),
        IDENTITY_PROVIDER_PROTOCOL_FILTERS,
        'all'
    );

    const protocolFilteredIdentityProviders = useMemo(
        () =>
            identityProviders.filter((identityProvider) =>
                matchesIdentityProviderProtocolFilter(identityProvider, protocolFilter)
            ),
        [identityProviders, protocolFilter]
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
        compareItems: compareIdentityProviders,
        defaultSort: DEFAULT_IDENTITY_PROVIDER_SORT,
        defaultSortDirections: DEFAULT_IDENTITY_PROVIDER_SORT_DIRECTIONS,
        items: protocolFilteredIdentityProviders,
        matchesSearch: matchesIdentityProviderSearch,
        sortKeys: IDENTITY_PROVIDER_SORT_KEYS,
    });

    const protocolCounts = useMemo(
        () =>
            Object.fromEntries(
                IDENTITY_PROVIDER_PROTOCOL_FILTERS.map((filter) => [
                    filter,
                    identityProviders.filter((identityProvider) =>
                        matchesIdentityProviderProtocolFilter(identityProvider, filter)
                    ).length,
                ])
            ) as Record<IdentityProviderProtocolFilterType, number>,
        [identityProviders]
    );

    const isFirstRun = !isLoading && !error && identityProviders.length === 0;
    const showList = !isLoading && !error && identityProviders.length > 0;

    const handleProtocolFilterChange = (filter: IdentityProviderProtocolFilterType) =>
        updateListSearchParams({type: filter === 'all' ? undefined : filter});

    const handleClearSearch = () => {
        handleSearchTextChange('');

        updateListSearchParams({type: undefined});
    };

    const addIdentityProviderButton = (
        <Button icon={<PlusIcon />} label="Add Identity Provider" onClick={handleOpenCreate} />
    );

    let header = (
        <Header
            centerTitle
            description="Single sign-on for people in this account."
            position="main"
            right={
                showList && (
                    <div className="flex items-center gap-2">
                        <ListToolbar
                            counts={protocolCounts}
                            defaultSortDirections={DEFAULT_IDENTITY_PROVIDER_SORT_DIRECTIONS}
                            filterLabels={IDENTITY_PROVIDER_PROTOCOL_FILTER_LABELS}
                            filters={IDENTITY_PROVIDER_PROTOCOL_FILTERS}
                            onFilterChange={handleProtocolFilterChange}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search identity providers"
                            searchPlaceholder="Search identity providers"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getIdentityProviderSortDirectionLabel}
                            sortKeyLabels={IDENTITY_PROVIDER_SORT_KEY_LABELS}
                            sortKeys={IDENTITY_PROVIDER_SORT_KEYS}
                            statusFilter={protocolFilter}
                        />

                        {addIdentityProviderButton}
                    </div>
                )
            }
            title={
                <ListPageTitle
                    count={showList ? protocolFilteredIdentityProviders.length : undefined}
                    plural="identity providers"
                    singular="identity provider"
                    title="Identity Providers"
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
                columnHeader={<IdentityProviderListColumnHeader />}
                label="Loading identity providers"
                renderSkeletonRow={() => <IdentityProviderSkeletonRow />}
                rowGridClassName={IDENTITY_PROVIDER_ROW_GRID_CLASS_NAME}
            />
        );
    } else if (isFirstRun) {
        content = (
            <EmptyState
                actions={addIdentityProviderButton}
                description="Add an OIDC or SAML identity provider so people can sign in with their company account."
                icon={<ShieldCheckIcon />}
                title="No Identity Providers"
            />
        );
    } else if (showList) {
        content = (
            <ListTable
                columnHeader={
                    <IdentityProviderListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />
                }
                itemCount={visibleItems.length}
                label="Identity providers"
                listSearchText={listSearchText}
                onClearSearch={handleClearSearch}
                pluralLabel="identity providers"
            >
                {visibleItems.map((identityProvider) => (
                    <IdentityProviderRow2
                        identityProvider={identityProvider}
                        key={identityProvider.id}
                        onDeleteClick={handleOpenDelete}
                        onEditClick={handleOpenEdit}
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

            <DeleteIdentityProviderAlertDialog />

            <IdentityProviderDialog />
        </LayoutContainer>
    );
}
