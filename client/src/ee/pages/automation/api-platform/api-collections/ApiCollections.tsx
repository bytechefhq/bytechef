import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import ApiPlatformLeftSidebarHeader from '@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarHeader';
import ApiPlatformLeftSidebarNav from '@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarNav';
import ApiCollectionDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionDialog';
import ApiCollectionsFilterTitle from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionsFilterTitle';
import {useGetApiCollectionTagsQuery} from '@/ee/shared/mutations/automation/apiCollectionTags.queries';
import {useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import {API_PLATFORM_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import ProjectDeploymentWorkflowExecutionsSheet from '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {Link2Icon} from 'lucide-react';
import {useMemo} from 'react';
import {useLocation, useSearchParams} from 'react-router-dom';

import ApiCollectionList from './components/ApiCollectionList';

export const API_COLLECTION_STEPS = [
    {
        id: 'createApiCollection',
        label: 'Create an API collection',
        status: 'current' as const,
    },
    {id: 'addEndpoints', label: 'Add endpoints', status: 'upcoming' as const},
    {id: 'callEndpoints', label: 'Call them with an API client key', status: 'upcoming' as const},
];

export enum Type {
    ApiKeys,
    Project,
    Tag,
}

const ApiCollections = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const location = useLocation();
    const [searchParams] = useSearchParams();

    const filterData = location.pathname.includes('api-keys')
        ? {
              type: Type.ApiKeys,
          }
        : searchParams.get('projectId') || searchParams.get('tagId')
          ? {
                id: searchParams.get('projectId')
                    ? parseInt(searchParams.get('projectId')!)
                    : parseInt(searchParams.get('tagId')!),
                type: searchParams.get('tagId') ? Type.Tag : Type.Project,
            }
          : {type: Type.Project};

    const isFiltered = 'id' in filterData && filterData.id !== undefined;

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
        data: apiCollections,
        error: apiCollectionsError,
        isLoading: apiCollectionsIsLoading,
    } = useGetApiCollectionsQuery({
        environmentId: currentEnvironmentId,
        id: currentWorkspaceId!,
        projectId: searchParams.get('projectId') ? parseInt(searchParams.get('projectId')!) : undefined,
        tagId: searchParams.get('tagId') ? parseInt(searchParams.get('tagId')!) : undefined,
    });

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetApiCollectionTagsQuery();

    const listIsLoading = apiCollectionsIsLoading || projectsIsLoading || tagsIsLoading;

    const apiCollectionIds = useMemo(
        () => (listIsLoading ? undefined : (apiCollections ?? []).map((apiCollection) => apiCollection.id)),
        [apiCollections, listIsLoading]
    );

    const apiEndpointIds = useMemo(
        () =>
            listIsLoading
                ? undefined
                : (apiCollections ?? []).flatMap((apiCollection) =>
                      (apiCollection.endpoints ?? []).map((endpoint) => endpoint.id)
                  ),
        [apiCollections, listIsLoading]
    );

    const {arrivedId: arrivedApiCollectionId} = useListArrival({
        itemIds: apiCollectionIds,
        itemName: 'API collection',
        paramName: 'apiCollectionId',
    });

    const {arrivedId: arrivedApiEndpointId} = useListArrival({
        itemIds: apiEndpointIds,
        itemName: 'API endpoint',
        paramName: 'apiEndpointId',
    });

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    position="main"
                    right={
                        apiCollections &&
                        apiCollections.length > 0 && (
                            <ApiCollectionDialog triggerNode={<Button label="New API Collection" />} />
                        )
                    }
                    title={
                        (apiCollections && apiCollections.length > 0) || isFiltered ? (
                            <ApiCollectionsFilterTitle filterData={filterData} projects={projects} tags={tags} />
                        ) : (
                            ''
                        )
                    }
                />
            }
            leftSidebarBody={
                <ApiPlatformLeftSidebarNav
                    environment={currentEnvironmentId}
                    filterData={filterData}
                    projects={projects}
                    projectsIsLoading={projectsIsLoading}
                    tags={tags}
                    tagsIsLoading={tagsIsLoading}
                />
            }
            leftSidebarHeader={<ApiPlatformLeftSidebarHeader />}
            leftSidebarWidth="64"
        >
            <PageLoader
                errors={[apiCollectionsError, projectsError, tagsError]}
                loading={apiCollectionsIsLoading || projectsIsLoading || tagsIsLoading}
            >
                {apiCollections && apiCollections?.length > 0 ? (
                    <div className="w-full divide-y divide-border/50 self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
                        <WorkflowReadOnlyProvider
                            value={{
                                useGetComponentDefinitionsQuery: useGetComponentDefinitionsQuery,
                            }}
                        >
                            <ApiCollectionList
                                apiCollections={apiCollections}
                                arrivedApiCollectionId={arrivedApiCollectionId}
                                arrivedEndpointId={arrivedApiEndpointId ? +arrivedApiEndpointId : undefined}
                                tags={tags}
                            />

                            <ProjectDeploymentWorkflowExecutionsSheet />
                        </WorkflowReadOnlyProvider>
                    </div>
                ) : isFiltered ? (
                    <EmptyFilterResult entityName="API collections" entityTitle="API Collections" />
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

export default ApiCollections;
