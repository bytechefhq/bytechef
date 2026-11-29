import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import TablePagination from '@/components/TablePagination';
import {Input} from '@/components/ui/input';
import ConnectedUserTriggerSubscriptionListItem from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/ConnectedUserTriggerSubscriptionListItem';
import {EMBEDDED_TRIGGER_SUBSCRIPTIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {
    TriggerSubscriptionStatus,
    TriggerSubscriptionsQuery,
    useTriggerSubscriptionComponentNamesQuery,
    useTriggerSubscriptionsQuery,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {SatelliteDishIcon} from 'lucide-react';
import {useEffect, useMemo, useState} from 'react';
import {useSearchParams} from 'react-router-dom';

type ConnectedUserType = TriggerSubscriptionsQuery['triggerSubscriptions']['content'][number]['connectedUser'];

const SEARCH_DEBOUNCE_MILLIS = 300;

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

const getConnectedUserLabel = (connectedUser: ConnectedUserType) => {
    if (!connectedUser) {
        return 'Deleted connected user';
    }

    return connectedUser.name ? `${connectedUser.name} (${connectedUser.externalId})` : connectedUser.externalId;
};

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

const parsePageNumber = (value: string | null) => {
    const pageNumber = Number(value);

    return Number.isInteger(pageNumber) && pageNumber > 0 ? pageNumber : 0;
};

export const TriggerSubscriptions = () => {
    const [searchParams, setSearchParams] = useSearchParams();

    const componentName = searchParams.get('componentName') || undefined;
    const search = searchParams.get('search') || undefined;
    const status = parseStatus(searchParams.get('status'));
    const pageNumber = parsePageNumber(searchParams.get('page'));

    const [searchValue, setSearchValue] = useState(search ?? '');

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const environmentScopeNote = useEnvironmentScopeNote('Trigger subscriptions');

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({connectionDefinitions: true});

    const {
        data: componentNamesData,
        error: componentNamesError,
        isLoading: componentNamesIsLoading,
    } = useTriggerSubscriptionComponentNamesQuery({environmentId: String(currentEnvironmentId)});

    const {data, error, isLoading} = useTriggerSubscriptionsQuery({
        componentName,
        environmentId: String(currentEnvironmentId),
        pageNumber,
        search,
        status,
    });

    const initialLoadComplete = useInitialLoadComplete(isLoading);

    const triggerSubscriptionPage = data?.triggerSubscriptions;
    const rows = triggerSubscriptionPage?.content ?? [];

    const hasActiveFilter = !!componentName || !!search || !!status;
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

    useEffect(() => {
        const trimmedSearchValue = searchValue.trim();

        if (trimmedSearchValue === (search ?? '')) {
            return;
        }

        const timeout = setTimeout(() => {
            setSearchParams((currentSearchParams) => {
                const nextSearchParams = new URLSearchParams(currentSearchParams);

                if (trimmedSearchValue) {
                    nextSearchParams.set('search', trimmedSearchValue);
                } else {
                    nextSearchParams.delete('search');
                }

                nextSearchParams.delete('page');

                return nextSearchParams;
            });
        }, SEARCH_DEBOUNCE_MILLIS);

        return () => clearTimeout(timeout);
    }, [search, searchValue, setSearchParams]);

    return (
        <LayoutContainer
            header={
                !isFirstRun && (
                    <Header
                        centerTitle={true}
                        position="main"
                        right={
                            <Input
                                aria-label="Search trigger subscriptions"
                                className="w-72"
                                onChange={(event) => setSearchValue(event.target.value)}
                                placeholder="Search by user, name or external ID"
                                type="search"
                                value={searchValue}
                            />
                        }
                        title={title}
                    />
                )
            }
            leftSidebarBody={
                <>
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
                        <ul className="flex flex-col gap-y-1">
                            {rows.map(({connectedUser, triggerSubscription}) => (
                                <ConnectedUserTriggerSubscriptionListItem
                                    componentDefinition={componentDefinitions?.find(
                                        (componentDefinition) =>
                                            componentDefinition.name === triggerSubscription.componentName
                                    )}
                                    connectedUserLabel={getConnectedUserLabel(connectedUser)}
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
