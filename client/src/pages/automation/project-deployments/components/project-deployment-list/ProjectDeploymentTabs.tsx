import EmptyList from '@/components/EmptyList';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import ProjectDeploymentApps from '@/pages/automation/apps/components/ProjectDeploymentApps';
import useProjectDeploymentApps from '@/pages/automation/apps/hooks/useProjectDeploymentApps';
import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import useAgentDeployments from '@/pages/automation/project-deployments/hooks/useAgentDeployments';
import useDataSyncDeployments from '@/pages/automation/project-deployments/hooks/useDataSyncDeployments';
import {useProjectDeploymentsEnabledStore} from '@/pages/automation/project-deployments/stores/useProjectDeploymentsEnabledStore';
import {Project, ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {WorkflowIcon} from 'lucide-react';
import {useMemo} from 'react';

import ProjectDeploymentAgentList from '../project-deployment-agent-list/ProjectDeploymentAgentList';
import ProjectDeploymentDataSyncList from '../project-deployment-data-sync-list/ProjectDeploymentDataSyncList';
import ProjectDeploymentWorkflowList from '../project-deployment-workflow-list/ProjectDeploymentWorkflowList';

export type ProjectDeploymentListTabType = 'agents' | 'apps' | 'dataSyncs' | 'workflows';

interface ProjectDeploymentTabsProps {
    activeTab?: ProjectDeploymentListTabType;
    className?: string;
    componentDefinitions?: ComponentDefinitionBasic[];
    defaultActiveTab: ProjectDeploymentListTabType;
    hideOpenWorkflowInProject?: boolean;
    onActiveTabChange: (activeTab: ProjectDeploymentListTabType) => void;
    project: Project;
    projectDeployment: ProjectDeployment;
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}

const ProjectDeploymentTabs = ({
    activeTab,
    className,
    componentDefinitions,
    defaultActiveTab,
    hideOpenWorkflowInProject,
    onActiveTabChange,
    project,
    projectDeployment,
    taskDispatcherDefinitions,
}: ProjectDeploymentTabsProps) => {
    const projectDeploymentMap = useProjectDeploymentsEnabledStore(({projectDeploymentMap}) => projectDeploymentMap);

    const {agents} = useAgents();
    const {agentDeployments} = useAgentDeployments();
    const {dataSyncs} = useDataSyncs();
    const {dataSyncDeployments} = useDataSyncDeployments();
    const {appInstances, appsEnabled} = useProjectDeploymentApps(projectDeployment);

    const agentWorkflowUuids = useMemo(() => new Set(agents.map((agent) => agent.projectWorkflowUuid)), [agents]);

    const dataSyncWorkflowUuids = useMemo(
        () => new Set(dataSyncs.map((dataSync) => dataSync.projectWorkflowUuid)),
        [dataSyncs]
    );

    const projectDeploymentAgents = useMemo(
        () => agentDeployments.filter((agentDeployment) => +agentDeployment.id === projectDeployment.id),
        [agentDeployments, projectDeployment.id]
    );

    const projectDeploymentDataSyncs = useMemo(
        () => dataSyncDeployments.filter((dataSyncDeployment) => +dataSyncDeployment.id === projectDeployment.id),
        [dataSyncDeployments, projectDeployment.id]
    );

    const agentWorkflowIds = useMemo(
        () =>
            new Set(
                projectDeploymentAgents.flatMap((agentDeployment) =>
                    agentDeployment.workflows.map((workflow) => workflow.workflowId)
                )
            ),
        [projectDeploymentAgents]
    );

    const dataSyncWorkflowIds = useMemo(
        () => new Set(projectDeploymentDataSyncs.map((dataSyncDeployment) => dataSyncDeployment.workflowId)),
        [projectDeploymentDataSyncs]
    );

    const projectDeploymentEnabled = projectDeploymentMap.get(projectDeployment.id!) ?? projectDeployment.enabled!;
    const projectDeploymentWorkflows = projectDeployment.projectDeploymentWorkflows || [];

    const ordinaryProjectDeploymentWorkflows = projectDeploymentWorkflows.filter(
        (projectDeploymentWorkflow) =>
            !agentWorkflowIds.has(projectDeploymentWorkflow.workflowId!) &&
            !(
                projectDeploymentWorkflow.workflowUuid && agentWorkflowUuids.has(projectDeploymentWorkflow.workflowUuid)
            ) &&
            !dataSyncWorkflowIds.has(projectDeploymentWorkflow.workflowId!) &&
            !(
                projectDeploymentWorkflow.workflowUuid &&
                dataSyncWorkflowUuids.has(projectDeploymentWorkflow.workflowUuid)
            )
    );

    const opensOnApps =
        defaultActiveTab === 'workflows' && projectDeploymentWorkflows.length === 0 && appInstances.length > 0;

    return (
        <Tabs
            className={className}
            onValueChange={(value) => onActiveTabChange(value as ProjectDeploymentListTabType)}
            value={activeTab ?? (opensOnApps ? 'apps' : defaultActiveTab)}
        >
            <TabsList>
                <TabsTrigger value="workflows">Workflows ({ordinaryProjectDeploymentWorkflows.length})</TabsTrigger>

                <TabsTrigger value="agents">Agents ({projectDeploymentAgents.length})</TabsTrigger>

                <TabsTrigger value="dataSyncs">Data Syncs ({projectDeploymentDataSyncs.length})</TabsTrigger>

                {appsEnabled && <TabsTrigger value="apps">Apps ({appInstances.length})</TabsTrigger>}
            </TabsList>

            <TabsContent value="workflows">
                {ordinaryProjectDeploymentWorkflows.length > 0 ? (
                    <ProjectDeploymentWorkflowList
                        componentDefinitions={componentDefinitions}
                        environmentId={projectDeployment.environmentId!}
                        hideOpenInProject={hideOpenWorkflowInProject}
                        projectDeploymentEnabled={projectDeploymentEnabled}
                        projectDeploymentId={projectDeployment.id!}
                        projectDeploymentWorkflows={ordinaryProjectDeploymentWorkflows}
                        projectId={project.id!}
                        projectName={project.name}
                        projectVersion={projectDeployment.projectVersion!}
                        taskDispatcherDefinitions={taskDispatcherDefinitions}
                    />
                ) : (
                    <div className="flex justify-center py-8">
                        <EmptyList
                            icon={<WorkflowIcon className="size-24 text-stroke-neutral-tertiary" />}
                            message="This deployment has no workflows."
                            title="No Workflows"
                        />
                    </div>
                )}
            </TabsContent>

            <TabsContent value="agents">
                <ProjectDeploymentAgentList
                    agentDeployments={projectDeploymentAgents}
                    projectDeploymentWorkflows={projectDeploymentWorkflows}
                />
            </TabsContent>

            <TabsContent value="dataSyncs">
                <ProjectDeploymentDataSyncList
                    dataSyncDeployments={projectDeploymentDataSyncs}
                    projectDeploymentWorkflows={projectDeploymentWorkflows}
                />
            </TabsContent>

            {appsEnabled && (
                <TabsContent value="apps">
                    <ProjectDeploymentApps
                        projectDeployment={{...projectDeployment, enabled: projectDeploymentEnabled}}
                    />
                </TabsContent>
            )}
        </Tabs>
    );
};

export default ProjectDeploymentTabs;
