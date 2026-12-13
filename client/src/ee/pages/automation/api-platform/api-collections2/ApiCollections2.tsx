import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import ApiPlatformLeftSidebarHeader from '@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarHeader';
import ApiPlatformLeftSidebarNav from '@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarNav';
import {API_COLLECTION_STEPS, Type} from '@/ee/pages/automation/api-platform/api-collections/ApiCollections';
import ApiCollectionDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionDialog';
import {ApiCollection} from '@/ee/shared/middleware/automation/api-platform';
import {useGetApiCollectionTagsQuery} from '@/ee/shared/mutations/automation/apiCollectionTags.queries';
import {useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import {API_PLATFORM_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import ProjectDeploymentWorkflowExecutionsSheet from '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet';
import ServerList from '@/pages/automation/servers2/components/ServerList';
import ServerListSkeleton from '@/pages/automation/servers2/components/ServerListSkeleton';
import ServerListToolbar from '@/pages/automation/servers2/components/ServerListToolbar';
import useServerList from '@/pages/automation/servers2/hooks/useServerList';
import {
    type ServerListEntryI,
    type ServerStatusFilterType,
    needsAttention,
} from '@/pages/automation/servers2/utils/serverStatus';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {FilterXIcon, Link2Icon} from 'lucide-react';
import {useMemo} from 'react';
import {useSearchParams} from 'react-router-dom';

import ApiCollectionRow2 from './components/ApiCollectionRow2';

const EMPTY_STATUS_MESSAGES: Record<ServerStatusFilterType, string> = {
    all: 'No API collections.',
    attention: 'Every enabled API collection has endpoints.',
    disabled: 'No API collection is disabled.',
    enabled: 'No API collection is enabled.',
};

interface ApiCollectionEntryI extends ServerListEntryI {
    apiCollection: ApiCollection;
}

const parseIdParam = (value: string | null) => (value ? Number.parseInt(value) : undefined);

const ApiCollections2 = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const [searchParams] = useSearchParams();

    const projectId = parseIdParam(searchParams.get('projectId'));
    const tagId = parseIdParam(searchParams.get('tagId'));

    const filterData = useMemo(
        () => (tagId !== undefined ? {id: tagId, type: Type.Tag} : {id: projectId, type: Type.Project}),
        [projectId, tagId]
    );

    const {
        data: projects,
        error: projectsError,
        isLoading: projectsIsLoading,
    } = useGetWorkspaceProjectsQuery({
        apiCollections: true,
        id: currentWorkspaceId!,
        includeAllFields: false,
        projectDeployments: true,
    });

    const {
        data: apiCollectionsData,
        error: apiCollectionsError,
        isLoading: apiCollectionsIsLoading,
    } = useGetApiCollectionsQuery({
        environmentId: currentEnvironmentId,
        id: currentWorkspaceId!,
        projectId,
        tagId,
    });

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetApiCollectionTagsQuery();

    const apiCollections = useMemo(() => apiCollectionsData ?? [], [apiCollectionsData]);

    const collectionEntries = useMemo(
        () =>
            apiCollections.map((apiCollection): ApiCollectionEntryI => ({
                apiCollection,
                enabled: apiCollection.enabled,
                id: String(apiCollection.id),
                lastModifiedDate: apiCollection.lastModifiedDate,
                name: apiCollection.name,
                toolCount: apiCollection.endpoints?.length ?? 0,
            })),
        [apiCollections]
    );

    const {
        handleClearListFilters,
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        handleStatusFilterChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        statusCounts,
        statusFilter,
        visibleServers,
    } = useServerList(collectionEntries);

    const workflowReadOnlyValue = useMemo(() => ({useGetComponentDefinitionsQuery}), []);

    const hasSidebarFilter = filterData.id !== undefined;
    const listIsLoading = apiCollectionsIsLoading || tagsIsLoading;
    const isFirstRun = !listIsLoading && !apiCollectionsError && !hasSidebarFilter && apiCollections.length === 0;
    const showList = !listIsLoading && apiCollections.length > 0;

    const visibleCollectionIds = useMemo(
        () => (listIsLoading ? undefined : visibleServers.map((collectionEntry) => collectionEntry.id)),
        [listIsLoading, visibleServers]
    );

    const visibleEndpointIds = useMemo(
        () =>
            listIsLoading
                ? undefined
                : visibleServers.flatMap((collectionEntry) =>
                      (collectionEntry.apiCollection.endpoints ?? []).map((endpoint) => endpoint.id)
                  ),
        [listIsLoading, visibleServers]
    );

    const {arrivedId: arrivedApiCollectionId} = useListArrival({
        itemIds: visibleCollectionIds,
        itemName: 'API collection',
        paramName: 'apiCollectionId',
    });

    const {arrivedId: arrivedApiEndpointId} = useListArrival({
        itemIds: visibleEndpointIds,
        itemName: 'API endpoint',
        paramName: 'apiEndpointId',
    });

    const pageTitle = useMemo(() => {
        if (filterData.id !== undefined && filterData.type === Type.Project) {
            return projects?.find((project) => project.id === filterData.id)?.name ?? 'Project';
        }

        if (filterData.id !== undefined && filterData.type === Type.Tag) {
            const tagName = tags?.find((tag) => tag.id === filterData.id)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All API collections';
    }, [filterData.id, filterData.type, projects, tags]);

    return (
        <LayoutContainer
            header={
                listIsLoading ? (
                    <ListHeaderSkeleton />
                ) : isFirstRun ? (
                    <Header centerTitle position="main" title="API Collections" />
                ) : (
                    <Header
                        centerTitle={true}
                        position="main"
                        right={
                            <div className="flex items-center gap-2">
                                {showList && (
                                    <ServerListToolbar
                                        onSearchTextChange={handleSearchTextChange}
                                        onSortChange={handleSortChange}
                                        onStatusFilterChange={handleStatusFilterChange}
                                        searchInputRef={searchInputRef}
                                        searchLabel="Search API collections"
                                        searchText={searchText}
                                        sort={sort}
                                        statusCounts={statusCounts}
                                        statusFilter={statusFilter}
                                        toolsLabel="Endpoints"
                                    />
                                )}

                                <ApiCollectionDialog triggerNode={<Button label="New API Collection" />} />
                            </div>
                        }
                        title={
                            <h1 className="flex items-baseline gap-2">
                                <span className="truncate font-semibold">{pageTitle}</span>

                                <span
                                    aria-label={`${apiCollections.length} ${apiCollections.length === 1 ? 'API collection' : 'API collections'}`}
                                    className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                >
                                    {apiCollections.length}
                                </span>
                            </h1>
                        }
                    />
                )
            }
            leftSidebarBody={
                <ApiPlatformLeftSidebarNav
                    environment={currentEnvironmentId}
                    filterData={filterData}
                    listPath="api-collections2"
                    projects={projects}
                    projectsIsLoading={projectsIsLoading}
                    tags={tags}
                    tagsIsLoading={tagsIsLoading}
                />
            }
            leftSidebarHeader={<ApiPlatformLeftSidebarHeader />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[apiCollectionsError, projectsError, tagsError]} loading={false}>
                {listIsLoading ? (
                    <ServerListSkeleton label="Loading API collections" toolsLabel="Endpoints" />
                ) : showList ? (
                    <WorkflowReadOnlyProvider value={workflowReadOnlyValue}>
                        <ServerList
                            emptyStatusMessages={EMPTY_STATUS_MESSAGES}
                            listLabel="API collections"
                            listSearchText={listSearchText}
                            onClearListFilters={handleClearListFilters}
                            onColumnSortClick={handleColumnSortClick}
                            renderServer={(collectionEntry: ApiCollectionEntryI) => (
                                <ApiCollectionRow2
                                    apiCollection={collectionEntry.apiCollection}
                                    arrived={collectionEntry.id === arrivedApiCollectionId}
                                    arrivedEndpointId={arrivedApiEndpointId ? +arrivedApiEndpointId : undefined}
                                    key={collectionEntry.id}
                                    needsAttention={needsAttention(collectionEntry)}
                                    tags={tags}
                                />
                            )}
                            servers={visibleServers}
                            sort={sort}
                            statusFilter={statusFilter}
                            toolsLabel="Endpoints"
                        />

                        <ProjectDeploymentWorkflowExecutionsSheet />
                    </WorkflowReadOnlyProvider>
                ) : hasSidebarFilter ? (
                    <EmptyState
                        description="Try a different filter."
                        icon={<FilterXIcon />}
                        title="No matching API collections"
                    />
                ) : (
                    <EmptyState
                        actions={<ApiCollectionDialog triggerNode={<Button label="Create API Collection" />} />}
                        description="An API collection publishes workflows of one project deployment as REST endpoints under a shared context path. Each endpoint runs its workflow when it is called."
                        docsLink={{href: API_PLATFORM_DOCUMENTATION_URL, label: 'How the API Platform works'}}
                        icon={<Link2Icon />}
                        title="Create your first API collection"
                    >
                        <JourneySteps aria-label="Getting started" steps={API_COLLECTION_STEPS} />
                    </EmptyState>
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default ApiCollections2;
