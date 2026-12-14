import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import TablePagination from '@/components/TablePagination';
import {ButtonGroup} from '@/components/ui/button-group';
import {Label} from '@/components/ui/label';
import {CONNECTED_USER_STEPS, DatePickerWithRange} from '@/ee/pages/embedded/connected-users/ConnectedUsers';
import ConnectedUserCreateDialog from '@/ee/pages/embedded/connected-users/components/ConnectedUserCreateDialog';
import ConnectedUserImportDialog from '@/ee/pages/embedded/connected-users/components/ConnectedUserImportDialog';
import ConnectedUsersSelectionBar from '@/ee/pages/embedded/connected-users/components/ConnectedUsersSelectionBar';
import ConnectedUserSheet from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheet';
import UpgradeConnectedUsersDialog from '@/ee/pages/embedded/connected-users/components/upgrade-connected-users-dialog/UpgradeConnectedUsersDialog';
import {useConnectedUserArrival} from '@/ee/pages/embedded/connected-users/hooks/useConnectedUserArrival';
import useConnectedUserSheetStore from '@/ee/pages/embedded/connected-users/stores/useConnectedUserSheetStore';
import {EMBEDDED_CONNECTED_USERS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import {ConnectedUserFromJSON, CredentialStatus} from '@/ee/shared/middleware/embedded/connected-user';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {ConnectedUserKeys, useGetConnectedUsersQuery} from '@/ee/shared/queries/embedded/connectedUsers.queries';
import {IntegrationInstanceConfigurationKeys} from '@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries';
import {useGetIntegrationsQuery} from '@/ee/shared/queries/embedded/integrations.queries';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListSearchInput from '@/shared/components/list2/ListSearchInput';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {ChevronDownIcon, PlusIcon, UploadIcon, UsersIcon} from 'lucide-react';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {useDebouncedCallback} from 'use-debounce';
import {useShallow} from 'zustand/react/shallow';

import ConnectedUserListColumnHeader from './components/ConnectedUserListColumnHeader';
import ConnectedUserListRows from './components/ConnectedUserListRows';
import ConnectedUserListSkeleton from './components/ConnectedUserListSkeleton';
import {ConnectedUserListContext, type ConnectedUserListItemI} from './components/connectedUserListColumns';
import useConnectedUserListTable from './hooks/useConnectedUserListTable';
import {
    CONNECTED_USER_CREDENTIAL_STATUS_LABELS,
    parseConnectedUsersSearchParams,
    toConnectedUsersFilterLink,
    withConnectedUsersFilter,
} from './utils/connectedUsersSearchParams';

const SEARCH_DEBOUNCE_MILLIS = 300;

const CREDENTIAL_STATUSES = [CredentialStatus.Valid, CredentialStatus.Invalid];

const ConnectedUsers2 = () => {
    const [searchParams, setSearchParams] = useSearchParams();

    const [createDialogOpen, setCreateDialogOpen] = useState(false);
    const [importDialogOpen, setImportDialogOpen] = useState(false);
    const [searchText, setSearchText] = useState(searchParams.get('search') ?? '');
    const [selectedConnectedUserIds, setSelectedConnectedUserIds] = useState<number[]>([]);
    const [upgradeKind, setUpgradeKind] = useState<'automation' | 'integration' | undefined>();

    const searchInputRef = useRef<HTMLInputElement>(null);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {setConnectedUserId, setConnectedUserSheetOpen} = useConnectedUserSheetStore(
        useShallow((state) => ({
            setConnectedUserId: state.setConnectedUserId,
            setConnectedUserSheetOpen: state.setConnectedUserSheetOpen,
        }))
    );

    const environmentScopeNote = useEnvironmentScopeNote();

    useConnectedUserArrival();

    const queryClient = useQueryClient();

    const filters = useMemo(() => parseConnectedUsersSearchParams(searchParams), [searchParams]);

    const {
        data: connectedUsersPage,
        error: connectedUsersError,
        isLoading: connectedUsersIsLoading,
    } = useGetConnectedUsersQuery({...filters, environmentId: currentEnvironmentId});

    const {data: integrations} = useGetIntegrationsQuery({includeAllFields: false});

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({connectionDefinitions: true});

    const debouncedSetSearchParam = useDebouncedCallback((nextSearchText: string) => {
        setSearchParams((currentSearchParams) =>
            withConnectedUsersFilter(currentSearchParams, {search: nextSearchText.trim()})
        );
    }, SEARCH_DEBOUNCE_MILLIS);

    useSlashToSearch(searchInputRef);

    const connectedUsers = useMemo(
        () => (connectedUsersPage?.content ?? []).map((connectedUser: object) => ConnectedUserFromJSON(connectedUser)),
        [connectedUsersPage]
    );

    const visibleSelectedConnectedUserIds = useMemo(() => {
        const visibleConnectedUserIds = new Set(connectedUsers.map((connectedUser) => connectedUser.id));

        return selectedConnectedUserIds.filter((connectedUserId) => visibleConnectedUserIds.has(connectedUserId));
    }, [connectedUsers, selectedConnectedUserIds]);

    const selectedConnectedUsers = useMemo(
        () => connectedUsers.filter((connectedUser) => visibleSelectedConnectedUserIds.includes(connectedUser.id!)),
        [connectedUsers, visibleSelectedConnectedUserIds]
    );

    const integrationItems = useMemo(
        () =>
            (integrations ?? [])
                .filter((integration) => integration.id != null)
                .map((integration) => ({
                    current: filters.integrationId === integration.id,
                    id: integration.id!,
                    name:
                        integration.name ||
                        componentDefinitions?.find(
                            (componentDefinition) => componentDefinition.name === integration.componentName
                        )?.title ||
                        integration.componentName,
                    toLink: toConnectedUsersFilterLink(searchParams, {integrationId: String(integration.id)}),
                })),
        [componentDefinitions, filters.integrationId, integrations, searchParams]
    );

    const filterTitleParts = useMemo(
        () =>
            [
                filters.credentialStatus && CONNECTED_USER_CREDENTIAL_STATUS_LABELS[filters.credentialStatus],
                integrationItems.find((integrationItem) => integrationItem.current)?.name,
            ].filter((part): part is string => !!part),
        [filters.credentialStatus, integrationItems]
    );

    const totalElements = connectedUsersPage?.totalElements ?? 0;

    const hasActiveFilter =
        !!filters.createDateFrom ||
        !!filters.createDateTo ||
        !!filters.credentialStatus ||
        !!filters.integrationId ||
        !!filters.pageNumber ||
        !!filters.search;

    const isFirstRun = !connectedUsersIsLoading && !connectedUsersError && !hasActiveFilter && totalElements === 0;

    const searchParamsKey = searchParams.toString();

    const handleOpenConnectedUser = useCallback(
        (connectedUserId?: number) => {
            if (connectedUserId) {
                setConnectedUserId(connectedUserId);

                setConnectedUserSheetOpen(true);
            }
        },
        [setConnectedUserId, setConnectedUserSheetOpen]
    );

    const handleSearchTextChange = (nextSearchText: string) => {
        setSearchText(nextSearchText);

        debouncedSetSearchParam(nextSearchText);
    };

    const handleSelectedChange = useCallback(
        (connectedUserId: number, selected: boolean) =>
            setSelectedConnectedUserIds((previousIds) =>
                selected
                    ? [...previousIds.filter((previousId) => previousId !== connectedUserId), connectedUserId]
                    : previousIds.filter((previousId) => previousId !== connectedUserId)
            ),
        []
    );

    const handleSelectAllChange = useCallback(
        (selected: boolean) =>
            setSelectedConnectedUserIds(
                selected
                    ? connectedUsers
                          .map((connectedUser) => connectedUser.id)
                          .filter((connectedUserId): connectedUserId is number => Number.isInteger(connectedUserId))
                    : []
            ),
        [connectedUsers]
    );

    const connectedUserListItems = useMemo<ConnectedUserListItemI[]>(
        () =>
            connectedUsers.map((connectedUser) => ({
                connectedUser,
                displayName: connectedUser.name || connectedUser.externalId,
                id: String(connectedUser.id),
                onOpen: () => handleOpenConnectedUser(connectedUser.id),
                onSelectedChange: (selected: boolean) => handleSelectedChange(connectedUser.id!, selected),
                selected: visibleSelectedConnectedUserIds.includes(connectedUser.id!),
            })),
        [connectedUsers, handleOpenConnectedUser, handleSelectedChange, visibleSelectedConnectedUserIds]
    );

    const connectedUserListContextValue = useMemo(
        () => ({componentDefinitions, onSelectAllChange: handleSelectAllChange}),
        [componentDefinitions, handleSelectAllChange]
    );

    const connectedUserListTable = useConnectedUserListTable(connectedUserListItems);

    const handleUpgraded = () => {
        void queryClient.invalidateQueries({queryKey: ConnectedUserKeys.connectedUsers});
        void queryClient.invalidateQueries({
            queryKey: IntegrationInstanceConfigurationKeys.integrationInstanceConfigurations,
        });
        void queryClient.invalidateQueries({queryKey: ['automationProjectConfigurations']});
        void queryClient.invalidateQueries({queryKey: ['automationProjectConfigurationConnectedUsers']});
        void queryClient.invalidateQueries({queryKey: ['automationProjects']});
        void queryClient.invalidateQueries({queryKey: ['connectedUserProjects']});

        setSelectedConnectedUserIds([]);
    };

    const handlePaginationClick = (nextPageNumber: number) => {
        const nextSearchParams = new URLSearchParams(searchParams);

        if (nextPageNumber > 0) {
            nextSearchParams.set('pageNumber', String(nextPageNumber));
        } else {
            nextSearchParams.delete('pageNumber');
        }

        setSearchParams(nextSearchParams);
    };

    useEffect(() => {
        setSelectedConnectedUserIds((previousIds) => (previousIds.length ? [] : previousIds));
    }, [currentEnvironmentId, searchParamsKey]);

    return (
        <LayoutContainer
            header={
                connectedUsersIsLoading ? (
                    <ListHeaderSkeleton />
                ) : isFirstRun ? (
                    <Header centerTitle position="main" title="Connected Users" />
                ) : (
                    <Header
                        centerTitle
                        position="main"
                        right={
                            <div className="flex items-center gap-2">
                                <ListSearchInput
                                    onSearchTextChange={handleSearchTextChange}
                                    searchInputRef={searchInputRef}
                                    searchLabel="Search connected users"
                                    searchPlaceholder="Search name, email or external ID"
                                    searchText={searchText}
                                />

                                <ButtonGroup>
                                    <Button label="New connected user" onClick={() => setCreateDialogOpen(true)} />

                                    <DropdownMenu>
                                        <DropdownMenuTrigger asChild>
                                            <Button aria-label="More create options">
                                                <ChevronDownIcon />
                                            </Button>
                                        </DropdownMenuTrigger>

                                        <DropdownMenuContent align="end">
                                            <DropdownMenuItem
                                                icon={<PlusIcon />}
                                                label="New connected user"
                                                onClick={() => setCreateDialogOpen(true)}
                                            />

                                            <DropdownMenuItem
                                                icon={<UploadIcon />}
                                                label="Import"
                                                onClick={() => setImportDialogOpen(true)}
                                            />
                                        </DropdownMenuContent>
                                    </DropdownMenu>
                                </ButtonGroup>
                            </div>
                        }
                        title={
                            <h1 className="flex items-baseline gap-2">
                                <span className="truncate font-semibold">
                                    {filterTitleParts.length ? filterTitleParts.join(', ') : 'All connected users'}
                                </span>

                                <span
                                    aria-label={`${totalElements} ${totalElements === 1 ? 'connected user' : 'connected users'}`}
                                    className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                >
                                    {totalElements}
                                </span>
                            </h1>
                        }
                    />
                )
            }
            leftSidebarBody={
                <>
                    <LeftSidebarFilterNav
                        items={CREDENTIAL_STATUSES.map((credentialStatus) => ({
                            current: filters.credentialStatus === credentialStatus,
                            id: credentialStatus,
                            name: CONNECTED_USER_CREDENTIAL_STATUS_LABELS[credentialStatus],
                            toLink: toConnectedUsersFilterLink(searchParams, {credentialStatus}),
                        }))}
                        leadItem={{
                            current: !filters.credentialStatus,
                            name: 'All statuses',
                            toLink: toConnectedUsersFilterLink(searchParams, {credentialStatus: undefined}),
                        }}
                        title="Connections"
                    />

                    <LeftSidebarFilterNav
                        emptyMessage="No integrations."
                        items={integrationItems}
                        leadItem={{
                            current: !filters.integrationId,
                            name: 'All integrations',
                            toLink: toConnectedUsersFilterLink(searchParams, {integrationId: undefined}),
                        }}
                        title="Integrations"
                    />

                    <fieldset className="mt-4 flex flex-col gap-y-2 border-0 px-2">
                        <Label className="text-sm font-medium tracking-tight text-muted-foreground">Created</Label>

                        <DatePickerWithRange
                            onSelect={(dateRange) =>
                                setSearchParams(
                                    withConnectedUsersFilter(searchParams, {
                                        createDateFrom: dateRange?.from ? String(dateRange.from.getTime()) : undefined,
                                        createDateTo: dateRange?.to ? String(dateRange.to.getTime()) : undefined,
                                    })
                                )
                            }
                            value={{from: filters.createDateFrom, to: filters.createDateTo}}
                        />
                    </fieldset>
                </>
            }
            leftSidebarHeader={<Header position="sidebar" title="Connected Users" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[connectedUsersError]} loading={false}>
                {connectedUsersIsLoading ? (
                    <ConnectedUserListSkeleton />
                ) : connectedUsers.length > 0 && connectedUsersPage ? (
                    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, 'w-full self-start')}>
                        <div className="w-full 3xl:mx-auto 3xl:w-4/5">
                            <ConnectedUsersSelectionBar
                                count={visibleSelectedConnectedUserIds.length}
                                onClear={() => setSelectedConnectedUserIds([])}
                                onUpgradeAutomation={() => setUpgradeKind('automation')}
                                onUpgradeIntegration={() => setUpgradeKind('integration')}
                            />
                        </div>

                        <div className={LIST_BODY_CLASS_NAME}>
                            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                                <ConnectedUserListContext.Provider value={connectedUserListContextValue}>
                                    <ConnectedUserListColumnHeader table={connectedUserListTable} />

                                    <ul aria-label="Connected users">
                                        <ConnectedUserListRows table={connectedUserListTable} />
                                    </ul>
                                </ConnectedUserListContext.Provider>
                            </div>

                            <TablePagination
                                onClick={handlePaginationClick}
                                pageNumber={filters.pageNumber ?? 0}
                                pageSize={connectedUsersPage.size!}
                                totalElements={totalElements}
                                totalPages={connectedUsersPage.totalPages!}
                            />
                        </div>
                    </div>
                ) : hasActiveFilter ? (
                    <EmptyFilterResult entityName="connected users" entityTitle="Connected Users" />
                ) : (
                    <EmptyState
                        actions={
                            <>
                                <Button label="Add Connected User" onClick={() => setCreateDialogOpen(true)} />

                                <Button
                                    icon={<UploadIcon />}
                                    label="Import"
                                    onClick={() => setImportDialogOpen(true)}
                                    variant="outline"
                                />
                            </>
                        }
                        description="A connected user is one of your product's users, linked to the integrations they turn on and the connections they authorize. A user is added the first time they sign in through your embedded integrations, or you can add or import users here ahead of time."
                        docsLink={{href: EMBEDDED_CONNECTED_USERS_DOCUMENTATION_URL, label: 'How connected users work'}}
                        icon={<UsersIcon />}
                        note={environmentScopeNote}
                        title="No connected users yet"
                    >
                        <JourneySteps aria-label="Getting started" steps={CONNECTED_USER_STEPS} />
                    </EmptyState>
                )}
            </PageLoader>

            <ConnectedUserSheet />

            {upgradeKind && selectedConnectedUsers.length > 0 && (
                <UpgradeConnectedUsersDialog
                    connectedUsers={selectedConnectedUsers}
                    kind={upgradeKind}
                    onClose={() => setUpgradeKind(undefined)}
                    onUpgraded={handleUpgraded}
                />
            )}

            {createDialogOpen && <ConnectedUserCreateDialog onClose={() => setCreateDialogOpen(false)} />}

            {importDialogOpen && <ConnectedUserImportDialog onClose={() => setImportDialogOpen(false)} />}
        </LayoutContainer>
    );
};

export default ConnectedUsers2;
