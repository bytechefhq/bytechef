import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import ApiCollectionEndpointDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionEndpointDialog';
import {ApiCollectionEndpoint} from '@/ee/shared/middleware/automation/api-platform';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {useGetProjectDeploymentQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetProjectVersionWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {WorkflowIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import ApiCollectionEndpointListItem from './ApiCollectionEndpointListItem';

const ApiCollectionEndpointList = ({
    apiCollectionEndpoints,
    apiCollectionId,
    arrivedEndpointId,
    collectionVersion,
    contextPath,
    projectDeploymentId,
    projectId,
    projectVersion,
}: {
    apiCollectionEndpoints?: Array<ApiCollectionEndpoint>;
    arrivedEndpointId?: number;
    apiCollectionId: number;
    collectionVersion: number;
    contextPath: string;
    projectId: number;
    projectDeploymentId: number;
    projectVersion: number;
}) => {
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
                                className={twMerge(
                                    'group/open-in flex items-center justify-between rounded-md p-2 px-3 transition-colors hover:bg-surface-neutral-primary-hover',
                                    apiCollectionEndpoint.id === arrivedEndpointId && LIST_ROW_ARRIVED_CLASS_NAME
                                )}
                                data-list-arrival={apiCollectionEndpoint.id === arrivedEndpointId || undefined}
                                key={apiCollectionEndpoint.id}
                                ref={
                                    apiCollectionEndpoint.id === arrivedEndpointId
                                        ? (element) => element?.scrollIntoView?.({block: 'nearest'})
                                        : undefined
                                }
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
                            <ApiCollectionEndpointDialog
                                apiCollectionId={apiCollectionId}
                                collectionVersion={collectionVersion}
                                contextPath={contextPath}
                                projectId={projectId}
                                projectVersion={projectVersion}
                                triggerNode={<Button label="Create API Endpoint" />}
                            />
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
