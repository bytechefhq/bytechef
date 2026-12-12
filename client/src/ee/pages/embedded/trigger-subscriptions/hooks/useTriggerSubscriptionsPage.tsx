import ComboBox, {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import {Label} from '@/components/ui/label';
import {ConnectedUser} from '@/ee/shared/middleware/embedded/connected-user';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useGetConnectedUserQuery, useGetConnectedUsersQuery} from '@/ee/shared/queries/embedded/connectedUsers.queries';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {
    TriggerSubscriptionStatus,
    useTriggerSubscriptionComponentNamesQuery,
    useTriggerSubscriptionsQuery,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo, useState} from 'react';
import {useSearchParams} from 'react-router-dom';
import {useDebouncedCallback} from 'use-debounce';

const ANY_CONNECTED_USER_OPTION = {label: 'Any', value: ''};

const CONNECTED_USER_SEARCH_DEBOUNCE_MILLIS = 300;

export const TRIGGER_SUBSCRIPTION_STATUS_LABELS: Record<TriggerSubscriptionStatus, string> = {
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

export const useTriggerSubscriptionsPage = () => {
    const [searchParams, setSearchParams] = useSearchParams();

    const [connectedUserSearch, setConnectedUserSearch] = useState('');

    const componentName = searchParams.get('componentName') || undefined;
    const connectedUserId = parseConnectedUserId(searchParams.get('connectedUserId'));
    const status = parseStatus(searchParams.get('status'));
    const pageNumber = parsePageNumber(searchParams.get('page'));

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const environmentScopeNote = useEnvironmentScopeNote();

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
        name: TRIGGER_SUBSCRIPTION_STATUS_LABELS[statusItem],
        toLink: buildFilterLink(filterLinkBase, 'status', statusItem),
    }));

    const filterTitleParts = useMemo(() => {
        const componentTitle = componentItems.find((componentItem) => componentItem.current)?.name;

        return [status && TRIGGER_SUBSCRIPTION_STATUS_LABELS[status], componentTitle].filter(
            (part): part is string => !!part
        );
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

    const sidebarBody = (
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
    );

    return {
        componentDefinitions,
        componentNamesError,
        environmentScopeNote,
        error,
        filterTitleParts,
        handlePaginationClick,
        hasActiveFilter,
        initialLoadComplete,
        isFirstRun,
        isLoading,
        rows,
        sidebarBody,
        triggerSubscriptionPage,
    };
};
