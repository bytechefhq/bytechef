import AlertDialog from '@/components/AlertDialog';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import RegisteredClientScopeFilterChip from '@/ee/pages/settings/platform/registered-clients/components/RegisteredClientScopeFilterChip';
import {OAUTH2_CLIENTS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import {toOptionalDate} from '@/shared/components/api-keys2/utils/keyList';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListTable from '@/shared/components/list2/ListTable';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {useListControls} from '@/shared/components/list2/useListControls';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    useDeleteRegisteredClientMutation,
    useRegisteredClientsQuery,
    useRevokeRegisteredClientGrantsMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {KeyIcon} from 'lucide-react';
import {useCallback, useMemo, useState} from 'react';
import {useSearchParams} from 'react-router-dom';

import RegisteredClientListColumnHeader from './components/RegisteredClientListColumnHeader';
import RegisteredClientListRows from './components/RegisteredClientListRows';
import RegisteredClientListSkeleton from './components/RegisteredClientListSkeleton';
import useRegisteredClientListTable from './hooks/useRegisteredClientListTable';
import {
    DEFAULT_REGISTERED_CLIENT_SORT,
    DEFAULT_REGISTERED_CLIENT_SORT_DIRECTIONS,
    REGISTERED_CLIENT_SORT_KEYS,
    REGISTERED_CLIENT_SORT_KEY_LABELS,
    type RegisteredClientListItemI,
    type RegisteredClientType,
    compareRegisteredClients,
    getRegisteredClientSortDirectionLabel,
    matchesRegisteredClientSearch,
} from './utils/registeredClientList';

const RegisteredClients2 = () => {
    const [clientToDelete, setClientToDelete] = useState<RegisteredClientListItemI | undefined>(undefined);
    const [clientToRevoke, setClientToRevoke] = useState<RegisteredClientListItemI | undefined>(undefined);

    const queryClient = useQueryClient();

    const [searchParams, setSearchParams] = useSearchParams();

    const {data, error, isLoading} = useRegisteredClientsQuery();

    const scope = searchParams.get('scope');

    const deleteRegisteredClientMutation = useDeleteRegisteredClientMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['registeredClients']});

            setClientToDelete(undefined);
        },
    });

    const revokeRegisteredClientGrantsMutation = useRevokeRegisteredClientGrantsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['registeredClientGrants']});
            void queryClient.invalidateQueries({queryKey: ['registeredClients']});

            setClientToRevoke(undefined);
        },
    });

    const registeredClientItems = useMemo(
        () =>
            (data?.registeredClients ?? [])
                .filter(
                    (registeredClient): registeredClient is RegisteredClientType =>
                        registeredClient != null && (!scope || (registeredClient.grantedScopes ?? []).includes(scope))
                )
                .map((registeredClient): RegisteredClientListItemI => ({
                    clientId: registeredClient.clientId ?? '',
                    grantCount: registeredClient.grantCount ?? 0,
                    id: registeredClient.id as string,
                    issuedDate: toOptionalDate(registeredClient.clientIdIssuedAt),
                    name: registeredClient.clientName || registeredClient.clientId || 'Unnamed client',
                    registeredClient,
                    scopes: (registeredClient.scopes ?? []).filter((scope): scope is string => scope != null),
                })),
        [data, scope]
    );

    const clearScopeFilter = useCallback(() => {
        setSearchParams((currentSearchParams) => {
            const nextSearchParams = new URLSearchParams(currentSearchParams);

            nextSearchParams.delete('scope');

            return nextSearchParams;
        });
    }, [setSearchParams]);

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
        compareItems: compareRegisteredClients,
        defaultSort: DEFAULT_REGISTERED_CLIENT_SORT,
        defaultSortDirections: DEFAULT_REGISTERED_CLIENT_SORT_DIRECTIONS,
        items: registeredClientItems,
        matchesSearch: matchesRegisteredClientSearch,
        sortKeys: REGISTERED_CLIENT_SORT_KEYS,
    });

    const registeredClientListTable = useRegisteredClientListTable({
        items: visibleItems,
        onColumnSortClick: handleColumnSortClick,
        onDeleteClick: setClientToDelete,
        onRevokeClick: setClientToRevoke,
        sort,
    });

    const showList = !isLoading && registeredClientItems.length > 0;

    let header = <ListHeaderSkeleton />;

    if (!isLoading) {
        header = (
            <Header
                centerTitle
                description="AI assistants that connect to your MCP servers."
                position="main"
                right={
                    showList && (
                        <ListToolbar
                            counts={{all: registeredClientItems.length}}
                            defaultSortDirections={DEFAULT_REGISTERED_CLIENT_SORT_DIRECTIONS}
                            filterLabels={{all: 'All'}}
                            filters={['all']}
                            onFilterChange={() => undefined}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search OAuth2 clients"
                            searchPlaceholder="Search OAuth2 clients"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getRegisteredClientSortDirectionLabel}
                            sortKeyLabels={REGISTERED_CLIENT_SORT_KEY_LABELS}
                            sortKeys={REGISTERED_CLIENT_SORT_KEYS}
                            statusFilter="all"
                        />
                    )
                }
                title={
                    <ListPageTitle
                        count={showList ? registeredClientItems.length : undefined}
                        plural="OAuth2 clients"
                        singular="OAuth2 client"
                        title="OAuth2 Clients"
                    />
                }
            />
        );
    }

    let content = (
        <EmptyState
            description={
                scope && data?.registeredClients?.length
                    ? 'No registered client has been granted the access this filter looks for. Clear the filter to see every client.'
                    : 'AI assistants such as Claude or Cursor register here on their own when a user connects them to an MCP server. You can see who has access and revoke it.'
            }
            docsLink={{href: OAUTH2_CLIENTS_DOCUMENTATION_URL, label: 'How OAuth2 clients work'}}
            icon={<KeyIcon />}
            title={scope && data?.registeredClients?.length ? 'No Matching OAuth2 Clients' : 'No OAuth2 Clients'}
        />
    );

    if (isLoading) {
        content = <RegisteredClientListSkeleton />;
    } else if (showList) {
        content = (
            <ListTable
                columnHeader={<RegisteredClientListColumnHeader table={registeredClientListTable} />}
                itemCount={visibleItems.length}
                label="OAuth2 clients"
                listSearchText={listSearchText}
                onClearSearch={() => handleSearchTextChange('')}
                pluralLabel="OAuth2 clients"
            >
                <RegisteredClientListRows table={registeredClientListTable} />
            </ListTable>
        );
    }

    return (
        <LayoutContainer header={header} leftSidebarOpen={false}>
            <div className="flex w-full flex-col">
                {scope && (
                    <div className="px-4 pb-2">
                        <RegisteredClientScopeFilterChip onClear={clearScopeFilter} scope={scope} />
                    </div>
                )}

                <PageLoader errors={[error]} loading={false}>
                    {content}
                </PageLoader>
            </div>

            {clientToDelete && (
                <AlertDialog
                    description="This action cannot be undone. This will permanently delete the OAuth2 client and revoke its authorizations."
                    isPending={deleteRegisteredClientMutation.isPending}
                    onCancel={() => setClientToDelete(undefined)}
                    onConfirm={() => deleteRegisteredClientMutation.mutate({id: clientToDelete.id})}
                    open={true}
                />
            )}

            {clientToRevoke && (
                <AlertDialog
                    confirmLabel="Revoke"
                    description="This signs every user out of every MCP server connected through this client. They must approve access again to reconnect."
                    isPending={revokeRegisteredClientGrantsMutation.isPending}
                    onCancel={() => setClientToRevoke(undefined)}
                    onConfirm={() =>
                        revokeRegisteredClientGrantsMutation.mutate({registeredClientId: clientToRevoke.id})
                    }
                    open={true}
                />
            )}
        </LayoutContainer>
    );
};

export default RegisteredClients2;
