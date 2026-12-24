import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AiHubReadOnlyWorkflowContent from '@/ee/pages/automation/ai-hub/resources/AiHubReadOnlyWorkflowContent';
import AiHubResourceRowList from '@/ee/pages/automation/ai-hub/resources/AiHubResourceRowList';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import DeploymentRow from '@/pages/automation/project-deployments2/components/DeploymentRow';
import {useLatestPublishedVersions} from '@/pages/automation/project-deployments2/hooks/useLatestPublishedVersions';
import {getDeploymentAttention} from '@/pages/automation/project-deployments2/utils/deploymentStatus';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import EnvironmentBadge from '@/shared/components/EnvironmentBadge';
import {Project} from '@/shared/middleware/automation/configuration';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetProjectDeploymentTagsQuery} from '@/shared/queries/automation/projectDeploymentTags.queries';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo, useState} from 'react';

const AiHubProjectDeploymentViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const [open, setOpen] = useState(true);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {
        data: projectDeployments,
        error,
        isLoading,
    } = useGetWorkspaceProjectDeploymentsQuery({id: workspaceId!}, workspaceId != null);

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        triggerDefinitions: true,
    });

    const {data: tags} = useGetProjectDeploymentTagsQuery({
        environmentId: currentEnvironmentId,
        id: workspaceId!,
    });

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const projectDeployment = projectDeployments?.find((deployment) => String(deployment.id) === resourceId);

    const openedProjectDeployments = useMemo(() => (projectDeployment ? [projectDeployment] : []), [projectDeployment]);

    const latestPublishedVersions = useLatestPublishedVersions(openedProjectDeployments);

    if (error && !projectDeployments) {
        return <AiHubViewerMessage message="Failed to load the project deployment." />;
    }

    if (isLoading || workspaceId == null) {
        return <AiHubViewerLoading label="Loading project deployment..." />;
    }

    if (!projectDeployment) {
        return <AiHubViewerMessage message="This project deployment no longer exists. It may have been deleted." />;
    }

    const {environmentId, projectId} = projectDeployment;
    const projectTagIds = projectDeployment.tags?.map((tag) => tag.id);

    return (
        <AiHubReadOnlyWorkflowContent>
            {environmentId !== undefined && environmentId !== currentEnvironmentId && (
                <div className="pb-3">
                    <EnvironmentBadge environmentId={environmentId} />
                </div>
            )}

            <AiHubResourceRowList label="Deployment">
                <DeploymentRow
                    attention={getDeploymentAttention(projectDeployment)}
                    componentDefinitions={componentDefinitions}
                    latestPublishedVersion={
                        projectId !== undefined ? latestPublishedVersions.get(projectId) : undefined
                    }
                    onOpenChange={setOpen}
                    open={open}
                    project={projectDeployment.project as Project | undefined}
                    projectDeployment={projectDeployment}
                    remainingTags={tags?.filter((tag) => !projectTagIds?.includes(tag.id))}
                    taskDispatcherDefinitions={taskDispatcherDefinitions}
                />
            </AiHubResourceRowList>
        </AiHubReadOnlyWorkflowContent>
    );
};

export default AiHubProjectDeploymentViewer;
