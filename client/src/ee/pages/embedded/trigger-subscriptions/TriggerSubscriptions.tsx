import ComboBox, {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import TablePagination from '@/components/TablePagination';
import {Label} from '@/components/ui/label';
import ConnectedUserTriggerSubscriptionListItem, {
    TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES,
} from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/ConnectedUserTriggerSubscriptionListItem';
import {EMBEDDED_TRIGGER_SUBSCRIPTIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import {ConnectedUser} from '@/ee/shared/middleware/embedded/connected-user';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useGetConnectedUserQuery, useGetConnectedUsersQuery} from '@/ee/shared/queries/embedded/connectedUsers.queries';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {
    TriggerSubscriptionStatus,
    useTriggerSubscriptionComponentNamesQuery,
    useTriggerSubscriptionsQuery,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {SatelliteDishIcon} from 'lucide-react';
import {useMemo, useState} from 'react';
import {useSearchParams} from 'react-router-dom';
import {useDebouncedCallback} from 'use-debounce';

const ANY_CONNECTED_USER_OPTION = {label: 'Any', value: ''};

const CONNECTED_USER_SEARCH_DEBOUNCE_MILLIS = 300;

const STATUS_LABELS: Record<TriggerSubscriptionStatus, string> = {
    [TriggerSubscriptionStatus.ConnectionError]: 'Connection Error',
    [TriggerSubscriptionStatus.Disabled]: 'Disabled',
    [TriggerSubscriptionStatus.Enabled]: 'Enabled',
    [TriggerSubscriptionStatus.Failed]: 'Failed',
};

const STATUSES = [
    TriggerSubscriptionStatus.Enabled,
    TriggerSubscriptionStatus.Disabled,
    TriggerSubscriptionStatus.ConnectionError,
    TriggerSubscriptionStatus.Failed,
];

const parseStatus = (value: string | null) =>
    STATUSES.find((status) => status === value) as TriggerSubscriptionStatus | undefined;

const buildFilterLink = (filterLinkBase: URLSearchParams, key: string, value?: string) => {
    const linkSearchParams = new URLSearchParams(filterLinkBase);

    if (value) {
        linkSearchParams.set(key, value);
    } else {
        linkSearchParams.delete(key);
    }

    const query = linkSearchParams.toString();

    return query ? `?${query}` : '?';
};

const parseConnectedUserId = (value: string | null) => {
    const connectedUserId = Number(value);

    return Number.isInteger(connectedUserId) && connectedUserId > 0 ? connectedUserId : undefined;
};

const parsePageNumber = (value: string | null) => {
    const pageNumber = Number(value);

    return Number.isInteger(pageNumber) && pageNumber > 0 ? pageNumber : 0;
};

export const TriggerSubscriptions = () => {
    const [searchParams, setSearchParams] = useSearchParams();

    const [connectedUserSearch, setConnectedUserSearch] = useState('');

    const componentName = searchParams.get('componentName') || undefined;
    const connectedUserId = parseConnectedUserId(searchParams.get('connectedUserId'));
    const status = parseStatus(searchParams.get('status'));
    const pageNumber = parsePageNumber(searchParams.get('page'));

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const environmentScopeNote = useEnvironmentScopeNote('Trigger subscriptions');

    const debouncedSetConnectedUserSearch = useDebouncedCallback(
        (connectedUserSearchValue: string) => setConnectedUserSearch(connectedUserSearchValue),
        CONNECTED_USER_SEARCH_DEBOUNCE_MILLIS
    );

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({connectionDefinitions: true});

    const {data: connectedUsersPage} = useGetConnectedUsersQuery({
        environmentId: currentEnvironmentId,
        ...(connectedUserSearch ? {search: connectedUserSearch} : {}),
    });

    const {data: selectedConnectedUser} = useGetConnectedUserQuery(connectedUserId!, !!connectedUserId);

    const {
        data: componentNamesData,
        error: componentNamesError,
        isLoading: componentNamesIsLoading,
    } = useTriggerSubscriptionComponentNamesQuery({environmentId: String(currentEnvironmentId)});

    const {data, error, isLoading} = useTriggerSubscriptionsQuery({
        componentName,
        connectedUserId: connectedUserId === undefined ? undefined : String(connectedUserId),
        environmentId: String(currentEnvironmentId),
        pageNumber,
        status,
    });

    const initialLoadComplete = useInitialLoadComplete(isLoading);

    const triggerSubscriptionPage = data?.triggerSubscriptions;
    const rows = triggerSubscriptionPage?.content ?? [];

    const hasActiveFilter = !!componentName || !!connectedUserId || !!status;
    const isFirstRun = !isLoading && !hasActiveFilter && triggerSubscriptionPage?.totalElements === 0;

    const filterLinkBase = useMemo(() => {
        const linkSearchParams = new URLSearchParams(searchParams);

        linkSearchParams.delete('page');

        return linkSearchParams;
    }, [searchParams]);

    const componentItems = useMemo(
        () =>
            (componentNamesData?.triggerSubscriptionComponentNames ?? []).map((name) => ({
                current: componentName === name,
                id: name,
                name:
                    componentDefinitions?.find((componentDefinition) => componentDefinition.name === name)?.title ||
                    name,
                toLink: buildFilterLink(filterLinkBase, 'componentName', name),
            })),
        [componentDefinitions, componentName, componentNamesData, filterLinkBase]
    );

    const connectedUserItems = useMemo(() => {
        const connectedUsers = (connectedUsersPage?.content ?? []) as ConnectedUser[];

        const listedConnectedUsers =
            !selectedConnectedUser ||
            connectedUsers.some((connectedUser) => connectedUser.id === selectedConnectedUser.id)
                ? connectedUsers
                : [selectedConnectedUser, ...connectedUsers];

        return [
            ANY_CONNECTED_USER_OPTION,
            ...listedConnectedUsers.map((connectedUser) => ({
                label: `User ${connectedUser.externalId}`,
                value: connectedUser.id,
            })),
        ];
    }, [connectedUsersPage, selectedConnectedUser]);

    const statusItems = STATUSES.map((statusItem) => ({
        current: status === statusItem,
        id: statusItem,
        name: STATUS_LABELS[statusItem],
        toLink: buildFilterLink(filterLinkBase, 'status', statusItem),
    }));

    const title = useMemo(() => {
        const componentTitle = componentItems.find((componentItem) => componentItem.current)?.name;

        const parts = [status && STATUS_LABELS[status], componentTitle].filter(Boolean);

        return parts.length ? `Trigger Subscriptions: ${parts.join(', ')}` : 'All Trigger Subscriptions';
    }, [componentItems, status]);

    const handlePaginationClick = (nextPageNumber: number) => {
        const nextSearchParams = new URLSearchParams(searchParams);

        nextSearchParams.set('page', String(nextPageNumber));

        setSearchParams(nextSearchParams);
    };

    const handleConnectedUserChange = (item?: ComboBoxItemType) => {
        const nextSearchParams = new URLSearchParams(searchParams);

        if (item?.value) {
            nextSearchParams.set('connectedUserId', String(item.value));
        } else {
            nextSearchParams.delete('connectedUserId');
        }

        nextSearchParams.delete('page');

        setSearchParams(nextSearchParams);
    };

    const handleConnectedUserSearchChange = (connectedUserSearchValue: string) => {
        if (connectedUserSearchValue) {
            debouncedSetConnectedUserSearch(connectedUserSearchValue);
        } else {
            debouncedSetConnectedUserSearch.cancel();

            setConnectedUserSearch('');
        }
    };

    return (
        <LayoutContainer
            header={!isFirstRun && <Header centerTitle={true} position="main" title={title} />}
            leftSidebarBody={
                <>
                    <fieldset className="mb-4 flex flex-col gap-y-2 border-0 px-2">
                        <Label>Connected User</Label>

                        <ComboBox
                            emptyMessage={!connectedUsersPage ? 'Loading...' : 'No item found.'}
                            items={connectedUserItems}
                            onChange={handleConnectedUserChange}
                            onSearchChange={handleConnectedUserSearchChange}
                            value={connectedUserId ?? ''}
                        />
                    </fieldset>

                    <LeftSidebarFilterNav
                        items={statusItems}
                        leadItem={{
                            current: !status,
                            name: 'All Statuses',
                            toLink: buildFilterLink(filterLinkBase, 'status'),
                        }}
                        title="Status"
                    />

                    <LeftSidebarFilterNav
                        emptyMessage="No components."
                        items={componentItems}
                        leadItem={{
                            current: !componentName,
                            name: 'All Components',
                            toLink: buildFilterLink(filterLinkBase, 'componentName'),
                        }}
                        loading={componentNamesIsLoading}
                        title="Components"
                    />
                </>
            }
            leftSidebarHeader={<Header position="sidebar" title="Trigger Subscriptions" />}
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error, componentNamesError]} loading={isLoading}>
                {rows.length > 0 && triggerSubscriptionPage ? (
                    <div className="flex w-full flex-col gap-y-2 px-4 3xl:mx-auto 3xl:w-4/5">
                        <div
                            className="flex items-center gap-x-4 border-b border-b-border/50 px-3 pb-2 text-xs font-medium text-content-neutral-secondary"
                            role="row"
                        >
                            <span className="flex-1 pl-7" role="columnheader">
                                Subscription
                            </span>

                            <span className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.connectedUser} role="columnheader">
                                Connected user
                            </span>

                            <span className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.lastEvent} role="columnheader">
                                Last event
                            </span>

                            <span className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.status} role="columnheader">
                                Status
                            </span>

                            <span aria-hidden="true" className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.actions} />
                        </div>

                        <ul className="flex flex-col gap-y-1">
                            {rows.map(({connectedUser, triggerSubscription}) => (
                                <ConnectedUserTriggerSubscriptionListItem
                                    componentDefinition={componentDefinitions?.find(
                                        (componentDefinition) =>
                                            componentDefinition.name === triggerSubscription.componentName
                                    )}
                                    connectedUser={connectedUser}
                                    key={triggerSubscription.id}
                                    triggerSubscription={triggerSubscription}
                                />
                            ))}
                        </ul>

                        <TablePagination
                            onClick={handlePaginationClick}
                            pageNumber={triggerSubscriptionPage.number}
                            pageSize={triggerSubscriptionPage.size}
                            totalElements={triggerSubscriptionPage.totalElements}
                            totalPages={triggerSubscriptionPage.totalPages}
                        />
                    </div>
                ) : hasActiveFilter ? (
                    <EmptyFilterResult entityName="trigger subscriptions" entityTitle="Trigger Subscriptions" />
                ) : (
                    <EmptyState
                        description="Your app subscribes its connected users to component triggers with the Trigger API. Every subscription in this environment shows up here, the ones that need attention first, so you can enable, disable or delete them."
                        docsLink={{
                            href: EMBEDDED_TRIGGER_SUBSCRIPTIONS_DOCUMENTATION_URL,
                            label: 'How trigger subscriptions work',
                        }}
                        icon={<SatelliteDishIcon />}
                        note={environmentScopeNote}
                        title="No trigger subscriptions yet"
                    />
                )}
            </PageLoader>
        </LayoutContainer>
    );
};
