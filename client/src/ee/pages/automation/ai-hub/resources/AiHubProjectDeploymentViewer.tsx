import Badge from '@/components/Badge/Badge';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AiHubReadOnlyWorkflowContent from '@/ee/pages/automation/ai-hub/resources/AiHubReadOnlyWorkflowContent';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import ProjectDeploymentTabs, {
    ProjectDeploymentListTabType,
} from '@/pages/automation/project-deployments/components/project-deployment-list/ProjectDeploymentTabs';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import EnvironmentBadge from '@/shared/components/EnvironmentBadge';
import {Project} from '@/shared/middleware/automation/configuration';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useState} from 'react';

const AiHubProjectDeploymentViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const [activeTab, setActiveTab] = useState<ProjectDeploymentListTabType>('workflows');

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

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const projectDeployment = projectDeployments?.find((deployment) => String(deployment.id) === resourceId);

    if (error && !projectDeployments) {
        return <AiHubViewerMessage message="Failed to load the project deployment." />;
    }

    if (isLoading || workspaceId == null) {
        return <AiHubViewerMessage message="Loading project deployment..." />;
    }

    if (!projectDeployment) {
        return <AiHubViewerMessage message="This project deployment no longer exists. It may have been deleted." />;
    }

    return (
        <AiHubReadOnlyWorkflowContent>
            <div className="flex items-center gap-2 pb-3">
                <span className="truncate text-sm font-semibold">{projectDeployment.name}</span>

                <Badge label={`V${projectDeployment.projectVersion}`} styleType="secondary-filled" weight="semibold" />

                <EnvironmentBadge environmentId={projectDeployment.environmentId!} />

                <Badge
                    label={projectDeployment.enabled ? 'Enabled' : 'Disabled'}
                    styleType={projectDeployment.enabled ? 'success-outline' : 'outline-outline'}
                    weight="semibold"
                />
            </div>

            <ProjectDeploymentTabs
                activeTab={activeTab}
                componentDefinitions={componentDefinitions}
                onActiveTabChange={setActiveTab}
                project={projectDeployment.project as Project}
                projectDeployment={projectDeployment}
                taskDispatcherDefinitions={taskDispatcherDefinitions}
            />
        </AiHubReadOnlyWorkflowContent>
    );
};

export default AiHubProjectDeploymentViewer;
