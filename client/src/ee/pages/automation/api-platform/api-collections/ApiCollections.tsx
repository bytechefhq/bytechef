import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import ApiPlatformLeftSidebarNav from '@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarNav';
import ApiCollectionDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionDialog';
import ApiCollectionsFilterTitle from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionsFilterTitle';
import {useGetApiCollectionTagsQuery} from '@/ee/shared/mutations/automation/apiCollectionTags.queries';
import {ApiCollectionKeys, useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import ProjectDeploymentWorkflowExecutionsSheet from '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import CopilotButton from '@/shared/components/copilot/CopilotButton';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {Link2Icon} from 'lucide-react';
import {useEffect} from 'react';
import {useLocation, useSearchParams} from 'react-router-dom';

import ApiCollectionList from './components/ApiCollectionList';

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

    const canCreateApiCollection = useHasWorkspaceScope(currentWorkspaceId, 'API_PLATFORM_CREATE');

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

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetApiCollectionTagsQuery(currentWorkspaceId!);

    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const queryClient = useQueryClient();

    useEffect(() => {
        return registerPostTurn(Source.API_COLLECTION, () => {
            void queryClient.invalidateQueries({queryKey: ApiCollectionKeys.apiCollections});
        });
    }, [queryClient, registerPostTurn]);

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    position="main"
                    right={
                        ((apiCollections && apiCollections.length > 0) ||
                            !(apiCollectionsIsLoading || projectsIsLoading || tagsIsLoading)) && (
                            <div className="flex items-center gap-1">
                                <CopilotButton source={Source.API_COLLECTION} />

                                {canCreateApiCollection && apiCollections && apiCollections.length > 0 && (
                                    <ApiCollectionDialog triggerNode={<Button label="New API Collection" />} />
                                )}
                            </div>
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
            leftSidebarHeader={<Header title="API Collections" />}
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
                            <ApiCollectionList apiCollections={apiCollections} tags={tags} />

                            <ProjectDeploymentWorkflowExecutionsSheet />
                        </WorkflowReadOnlyProvider>
                    </div>
                ) : isFiltered ? (
                    <EmptyFilterResult entityName="API collections" entityTitle="API Collections" />
                ) : (
                    <EmptyList
                        button={
                            canCreateApiCollection ? (
                                <ApiCollectionDialog triggerNode={<Button label="New API Collection" />} />
                            ) : undefined
                        }
                        icon={<Link2Icon className="size-12 text-content-neutral-tertiary" />}
                        message="You do not have any API Collections created yet."
                        title="No API Collections"
                    />
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default ApiCollections;
