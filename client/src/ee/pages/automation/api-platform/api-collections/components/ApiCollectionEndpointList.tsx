import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import ApiCollectionEndpointDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionEndpointDialog';
import {ApiCollectionEndpoint} from '@/ee/shared/middleware/automation/api-platform';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useGetProjectDeploymentQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetProjectVersionWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {WorkflowIcon} from 'lucide-react';

import ApiCollectionEndpointListItem from './ApiCollectionEndpointListItem';

const ApiCollectionEndpointList = ({
    apiCollectionEndpoints,
    apiCollectionId,
    collectionVersion,
    contextPath,
    projectDeploymentId,
    projectId,
    projectVersion,
}: {
    apiCollectionEndpoints?: Array<ApiCollectionEndpoint>;
    apiCollectionId: number;
    collectionVersion: number;
    contextPath: string;
    projectId: number;
    projectDeploymentId: number;
    projectVersion: number;
}) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canEditApiCollection = useHasWorkspaceScope(currentWorkspaceId, 'API_PLATFORM_EDIT');

    const {data: workflows} = useGetProjectVersionWorkflowsQuery(projectId, projectVersion);

    const {data: projectDeployment} = useGetProjectDeploymentQuery(projectDeploymentId);

    return (
        <div className="flex flex-1 flex-col">
            {apiCollectionEndpoints && apiCollectionEndpoints.length > 0 ? (
                <>
                    <div className="mb-1 flex items-center justify-between">
                        <h3 className="flex justify-start pl-3 text-sm font-semibold text-content-neutral-tertiary uppercase">
                            Endpoints
                        </h3>
                    </div>

                    <ul className="divide-y divide-stroke-neutral-primary">
                        {apiCollectionEndpoints?.map((apiCollectionEndpoint) => (
                            <li
                                className="group/open-in flex items-center justify-between rounded-md p-2 px-3 transition-colors hover:bg-surface-neutral-primary-hover"
                                key={apiCollectionEndpoint.id}
                            >
                                {apiCollectionEndpoint &&
                                    projectDeployment?.projectDeploymentWorkflows &&
                                    workflows && (
                                        <ApiCollectionEndpointListItem
                                            apiCollectionEndpoint={apiCollectionEndpoint}
                                            collectionVersion={collectionVersion}
                                            contextPath={contextPath}
                                            projectDeploymentId={projectDeploymentId}
                                            projectDeploymentWorkflow={projectDeployment.projectDeploymentWorkflows.find(
                                                (projectDeploymentWorkflow) =>
                                                    projectDeploymentWorkflow.workflowUuid ===
                                                    apiCollectionEndpoint.workflowUuid
                                            )!}
                                            projectId={projectId}
                                            projectVersion={projectVersion}
                                            workflows={workflows}
                                        />
                                    )}
                            </li>
                        ))}
                    </ul>
                </>
            ) : (
                <div className="flex flex-1 items-center justify-center py-8">
                    <EmptyList
                        button={
                            canEditApiCollection ? (
                                <ApiCollectionEndpointDialog
                                    apiCollectionId={apiCollectionId}
                                    collectionVersion={collectionVersion}
                                    contextPath={contextPath}
                                    projectId={projectId}
                                    projectVersion={projectVersion}
                                    triggerNode={<Button label="Create API Endpoint" />}
                                />
                            ) : undefined
                        }
                        icon={<WorkflowIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message="Get started by creating an API endpoint."
                        title="No API Endpoints"
                    />
                </div>
            )}
        </div>
    );
};

export default ApiCollectionEndpointList;
