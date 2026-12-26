import Button from '@/components/Button/Button';
import {DropdownMenuItem, DropdownMenuSeparator} from '@/components/DropdownMenu/DropdownMenu';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import ApiPlatformLeftSidebarHeader from '@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarHeader';
import ApiPlatformLeftSidebarNav from '@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarNav';
import ApiClientDeleteDialog from '@/ee/pages/automation/api-platform/api-clients/components/ApiClientDeleteDialog';
import ApiClientDialog from '@/ee/pages/automation/api-platform/api-clients/components/ApiClientDialog';
import {ApiClient} from '@/ee/shared/middleware/automation/api-platform';
import {useGetApiCollectionTagsQuery} from '@/ee/shared/mutations/automation/apiCollectionTags.queries';
import {useGetApiClientsQuery} from '@/ee/shared/queries/platform/apiClients.queries';
import {API_PLATFORM_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import KeyList from '@/shared/components/api-keys2/components/KeyList';
import KeyListSkeleton from '@/shared/components/api-keys2/components/KeyListSkeleton';
import KeyListToolbar from '@/shared/components/api-keys2/components/KeyListToolbar';
import useKeyListControls from '@/shared/components/api-keys2/hooks/useKeyListControls';
import {type KeyListItemI, toOptionalDate} from '@/shared/components/api-keys2/utils/keyList';
import ListFooter from '@/shared/components/list2/ListFooter';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {EditIcon, KeyIcon, Trash2Icon} from 'lucide-react';
import {useCallback, useMemo, useState} from 'react';

const SECRET_KEY_COLUMN_LABEL = 'Secret key';

interface ApiClientListItemI extends KeyListItemI {
    apiClient: ApiClient;
}

const ApiClients2 = () => {
    const [currentApiClient, setCurrentApiClient] = useState<ApiClient>();
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data: apiClients, error: apiClientsError, isLoading: apiClientsLoading} = useGetApiClientsQuery();

    const {data: projects, isLoading: projectsIsLoading} = useGetWorkspaceProjectsQuery({
        apiCollections: true,
        id: currentWorkspaceId!,
        includeAllFields: false,
        projectDeployments: true,
    });

    const {data: tags, isLoading: tagsIsLoading} = useGetApiCollectionTagsQuery(currentWorkspaceId!);

    const apiClientItems = useMemo(
        () =>
            (apiClients ?? []).map((apiClient): ApiClientListItemI => ({
                apiClient,
                createdBy: apiClient.createdBy,
                createdDate: toOptionalDate(apiClient.createdDate),
                id: String(apiClient.id),
                keyValue: apiClient.secretKey ?? '',
                lastUsedDate: toOptionalDate(apiClient.lastUsedDate),
                name: apiClient.name ?? '',
            })),
        [apiClients]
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
    } = useKeyListControls(apiClientItems);

    const showList = !apiClientsLoading && apiClientItems.length > 0;

    const openApiClientDialog = useCallback((apiClient: ApiClient | undefined, dialog: 'delete' | 'edit') => {
        setCurrentApiClient(apiClient);

        if (dialog === 'delete') {
            setShowDeleteDialog(true);
        } else {
            setShowEditDialog(true);
        }
    }, []);

    const renderMenuItems = useCallback(
        (item: ApiClientListItemI) => (
            <>
                <DropdownMenuItem
                    icon={<EditIcon />}
                    label="Edit"
                    onClick={() => openApiClientDialog(item.apiClient, 'edit')}
                />

                <DropdownMenuSeparator />

                <DropdownMenuItem
                    icon={<Trash2Icon />}
                    label="Delete"
                    onClick={() => openApiClientDialog(item.apiClient, 'delete')}
                    variant="destructive"
                />
            </>
        ),
        [openApiClientDialog]
    );

    let header = <ListHeaderSkeleton />;

    if (!apiClientsLoading) {
        header = (
            <Header
                centerTitle
                description="Let your applications call your API collections."
                position="main"
                right={
                    showList && (
                        <div className="flex items-center gap-2">
                            <KeyListToolbar
                                itemCount={apiClientItems.length}
                                onSearchTextChange={handleSearchTextChange}
                                onSortChange={handleSortChange}
                                searchInputRef={searchInputRef}
                                searchLabel="Search API clients"
                                searchText={searchText}
                                sort={sort}
                            />

                            <ApiClientDialog triggerNode={<Button label="New API Client" />} />
                        </div>
                    )
                }
                title={
                    <ListPageTitle
                        count={showList ? apiClientItems.length : undefined}
                        plural="API clients"
                        singular="API client"
                        title="API Clients"
                    />
                }
            />
        );
    }

    let content = (
        <EmptyState
            actions={<Button label="Create API Client" onClick={() => openApiClientDialog(undefined, 'edit')} />}
            description="An API client is the credential an application uses to call your API collections. Create one per consuming application, so you can revoke access for each separately."
            docsLink={{href: API_PLATFORM_DOCUMENTATION_URL, label: 'How the API Platform works'}}
            icon={<KeyIcon />}
            title="Create your first API client"
        />
    );

    if (apiClientsLoading) {
        content = <KeyListSkeleton keyColumnLabel={SECRET_KEY_COLUMN_LABEL} label="Loading API clients" />;
    } else if (showList) {
        content = (
            <KeyList<ApiClientListItemI>
                items={visibleItems}
                keyColumnLabel={SECRET_KEY_COLUMN_LABEL}
                label="API clients"
                listSearchText={listSearchText}
                onClearSearch={() => handleSearchTextChange('')}
                onColumnSortClick={handleColumnSortClick}
                pluralLabel="API clients"
                renderMenuItems={renderMenuItems}
                sort={sort}
                viewTransitionPrefix="api-client"
            />
        );
    }

    const footer = showList && (
        <ListFooter>
            <p className="text-sm text-content-neutral-secondary">
                We do not show a secret key again after it is generated. Do not expose it in the browser or other
                client-side code.
            </p>
        </ListFooter>
    );

    return (
        <LayoutContainer
            footer={footer}
            header={header}
            leftSidebarBody={
                <ApiPlatformLeftSidebarNav
                    listPath="api-collections2"
                    projects={projects}
                    projectsIsLoading={projectsIsLoading}
                    tags={tags}
                    tagsIsLoading={tagsIsLoading}
                />
            }
            leftSidebarHeader={<ApiPlatformLeftSidebarHeader />}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[apiClientsError]} loading={false}>
                {content}
            </PageLoader>

            {showDeleteDialog && currentApiClient?.id !== undefined && (
                <ApiClientDeleteDialog apiClientId={currentApiClient.id} onClose={() => setShowDeleteDialog(false)} />
            )}

            {showEditDialog && (
                <ApiClientDialog apiClient={currentApiClient} onClose={() => setShowEditDialog(false)} />
            )}
        </LayoutContainer>
    );
};

export default ApiClients2;
