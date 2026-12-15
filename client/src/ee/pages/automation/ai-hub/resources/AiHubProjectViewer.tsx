import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AiHubResourceRowList from '@/ee/pages/automation/ai-hub/resources/AiHubResourceRowList';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import ProjectDeploymentsPanel from '@/pages/automation/project/components/ProjectDeploymentsPanel';
import ProjectAgentCreationActions from '@/pages/automation/projects/components/project-agent-list/ProjectAgentCreationActions';
import ProjectAgentList from '@/pages/automation/projects/components/project-agent-list/ProjectAgentList';
import ProjectDataSyncCreationActions from '@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncCreationActions';
import ProjectDataSyncList from '@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncList';
import {ProjectListItemTabType} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import ProjectWorkflowList from '@/pages/automation/projects/components/project-workflow-list/ProjectWorkflowList';
import ProjectDeploymentRows from '@/pages/automation/projects2/components/ProjectDeploymentRows';
import ProjectRow from '@/pages/automation/projects2/components/ProjectRow';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {getProjectGitApi} from '@/shared/edition/project-git/projectGitApi';
import {Workflow} from '@/shared/middleware/automation/configuration';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetProjectTagsQuery} from '@/shared/queries/automation/projectTags.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useState} from 'react';

interface OpenedProjectTabI {
    expandedProjectDeploymentId?: number;
    tab: ProjectListItemTabType;
}

const AiHubProjectViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const [openedTab, setOpenedTab] = useState<OpenedProjectTabI | undefined>({tab: 'workflows'});

    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const ff_1039 = useFeatureFlagsStore()('ff-1039');

    const {agents} = useAgents();
    const {dataSyncs} = useDataSyncs();

    const {data: projects, error, isLoading} = useGetWorkspaceProjectsQuery({id: workspaceId!}, workspaceId != null);

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        triggerDefinitions: true,
    });

    const {data: projectGitConfigurations} = getProjectGitApi().useWorkspaceProjectGitConfigurationsQuery(
        workspaceId!,
        ff_1039 && workspaceId != null
    );

    const {data: tags} = useGetProjectTagsQuery();

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const project = projects?.find((workspaceProject) => String(workspaceProject.id) === resourceId);

    if (error && !projects) {
        return <AiHubViewerMessage message="Failed to load the project." />;
    }

    if (isLoading || workspaceId == null) {
        return <AiHubViewerLoading label="Loading project..." />;
    }

    if (!project) {
        return <AiHubViewerMessage message="This project no longer exists. It may have been deleted." />;
    }

    const agentCount = agents.filter((agent) => String(agent.projectId) === resourceId).length;
    const dataSyncCount = dataSyncs.filter((dataSync) => String(dataSync.projectId) === resourceId).length;
    const projectTagIds = project.tags?.map((tag) => tag.id);

    const handleTabChange = (tab?: ProjectListItemTabType, expandedProjectDeploymentId?: number) =>
        setOpenedTab(tab && {expandedProjectDeploymentId, tab});

    const handleWorkflowOpen = (workflow: Workflow) => {
        const {openCodeWorkflowTab, openWorkflowTab} = aiHubTabsStore.getState();
        const name = workflow.label || workflow.id!;

        if (project.codeWorkflow && project.codeWorkflowLanguage) {
            openCodeWorkflowTab({language: project.codeWorkflowLanguage, name, projectId: resourceId});

            return;
        }

        openWorkflowTab({
            name,
            projectId: resourceId,
            projectWorkflowId: workflow.projectWorkflowId!,
            workflowId: workflow.id!,
        });
    };

    return (
        <div className="flex size-full flex-col overflow-y-auto p-3">
            <AiHubResourceRowList label="Project">
                <ProjectRow
                    activeTab={openedTab?.tab}
                    agentCount={agentCount}
                    agentsActions={
                        agentCount > 0 ? (
                            <ProjectAgentCreationActions placement="tabRow" project={project} />
                        ) : undefined
                    }
                    agentsContent={
                        <ProjectAgentList
                            onAgentOpen={({id, title}) =>
                                aiHubTabsStore.getState().openAiAgentTab({aiAgentId: id, name: title})
                            }
                            project={project}
                        />
                    }
                    dataSyncCount={dataSyncCount}
                    dataSyncsActions={
                        dataSyncCount > 0 ? (
                            <ProjectDataSyncCreationActions placement="tabRow" project={project} />
                        ) : undefined
                    }
                    dataSyncsContent={
                        <ProjectDataSyncList
                            onDataSyncOpen={({id, title}) =>
                                aiHubTabsStore
                                    .getState()
                                    .openResourceTab({kind: 'dataSync', name: title, resourceId: id})
                            }
                            project={project}
                        />
                    }
                    dateKind="modified"
                    deploymentsContent={
                        <ProjectDeploymentsPanel
                            enabled
                            expandAll
                            expandedProjectDeploymentId={openedTab?.expandedProjectDeploymentId}
                            onProjectDeploymentSaved={(projectDeploymentId) =>
                                handleTabChange('deployments', projectDeploymentId)
                            }
                            project={project}
                            renderDeployments={(projectDeployments, deploymentContext) => (
                                <ProjectDeploymentRows
                                    {...deploymentContext}
                                    expandAll
                                    expandedProjectDeploymentId={openedTab?.expandedProjectDeploymentId}
                                    project={project}
                                    projectDeployments={projectDeployments}
                                />
                            )}
                        />
                    }
                    onTabChange={handleTabChange}
                    project={project}
                    projectGitConfiguration={projectGitConfigurations?.find(
                        (projectGitConfiguration) => projectGitConfiguration.projectId === project.id
                    )}
                    remainingTags={tags?.filter((tag) => !projectTagIds?.includes(tag.id))}
                    titleLinked={false}
                    workflowsContent={
                        <ProjectWorkflowList
                            componentDefinitions={componentDefinitions}
                            onWorkflowOpen={handleWorkflowOpen}
                            project={project}
                            queryEnabled
                            taskDispatcherDefinitions={taskDispatcherDefinitions}
                        />
                    }
                />
            </AiHubResourceRowList>
        </div>
    );
};

export default AiHubProjectViewer;
