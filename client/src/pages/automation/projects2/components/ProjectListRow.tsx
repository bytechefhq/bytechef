import {type ProjectAgentSummaryI} from '@/pages/automation/agents/utils/getProjectAgentSummaries';
import ProjectAppCreationActions from '@/pages/automation/apps/components/ProjectAppCreationActions';
import ProjectApps from '@/pages/automation/apps/components/ProjectApps';
import {type ProjectAppSummaryI} from '@/pages/automation/apps/utils/getProjectAppSummaries';
import {type ProjectDataSyncSummaryI} from '@/pages/automation/data-syncs/utils/getProjectDataSyncSummaries';
import ProjectDeploymentsPanel from '@/pages/automation/project/components/ProjectDeploymentsPanel';
import ProjectAgentCreationActions from '@/pages/automation/projects/components/project-agent-list/ProjectAgentCreationActions';
import ProjectAgentList from '@/pages/automation/projects/components/project-agent-list/ProjectAgentList';
import ProjectDataSyncCreationActions from '@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncCreationActions';
import ProjectDataSyncList from '@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncList';
import {type ProjectListItemTabType} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import ProjectWorkflowList from '@/pages/automation/projects/components/project-workflow-list/ProjectWorkflowList';
import {type ProjectGitConfigurationI} from '@/shared/edition/project-git/projectGitApi';
import {type Project, type Tag} from '@/shared/middleware/automation/configuration';
import {type ComponentDefinitionBasic, type TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {memo, useMemo} from 'react';

import ProjectDeploymentRows from './ProjectDeploymentRows';
import ProjectRow, {type ProjectRowDateKindType} from './ProjectRow';

interface OpenProjectI {
    expandedProjectDeploymentId?: number;
    tab: ProjectListItemTabType;
}

interface ProjectListRowProps {
    agentSummary?: ProjectAgentSummaryI;
    appSummary?: ProjectAppSummaryI;
    appsEnabled: boolean;
    componentDefinitions?: ComponentDefinitionBasic[];
    dataSyncSummary?: ProjectDataSyncSummaryI;
    dateKind: ProjectRowDateKindType;
    defaultTab: ProjectListItemTabType;
    onTabChange: (projectId: number, tab?: ProjectListItemTabType, expandedProjectDeploymentId?: number) => void;
    openProject?: OpenProjectI;
    project: Project;
    projectGitConfiguration?: ProjectGitConfigurationI;
    tags?: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
    workflowsQueryEnabled: boolean;
}

const ProjectListRow = ({
    agentSummary,
    appSummary,
    appsEnabled,
    componentDefinitions,
    dataSyncSummary,
    dateKind,
    defaultTab,
    onTabChange,
    openProject,
    project,
    projectGitConfiguration,
    tags,
    taskDispatcherDefinitions,
    workflowsQueryEnabled,
}: ProjectListRowProps) => {
    const agentCount = agentSummary?.count ?? 0;
    const appCount = appSummary?.count ?? 0;
    const dataSyncCount = dataSyncSummary?.count ?? 0;
    const expandedProjectDeploymentId = openProject?.expandedProjectDeploymentId;

    const remainingTags = useMemo(() => {
        const projectTagIds = project.tags?.map((tag) => tag.id);

        return tags?.filter((tag) => !projectTagIds?.includes(tag.id));
    }, [project.tags, tags]);

    return (
        <ProjectRow
            activeTab={openProject?.tab}
            agentCount={agentCount}
            agentsActions={
                agentCount > 0 ? <ProjectAgentCreationActions placement="tabRow" project={project} /> : undefined
            }
            agentsContent={<ProjectAgentList componentDefinitions={componentDefinitions} project={project} />}
            appCount={appsEnabled ? appCount : undefined}
            appsActions={appCount > 0 ? <ProjectAppCreationActions placement="tabRow" project={project} /> : undefined}
            appsContent={appsEnabled ? <ProjectApps project={project} /> : undefined}
            dataSyncCount={dataSyncCount}
            dataSyncsActions={
                dataSyncCount > 0 ? <ProjectDataSyncCreationActions placement="tabRow" project={project} /> : undefined
            }
            dataSyncsContent={<ProjectDataSyncList project={project} />}
            dateKind={dateKind}
            defaultTab={defaultTab}
            deploymentsContent={
                <ProjectDeploymentsPanel
                    enabled
                    expandAll
                    expandedProjectDeploymentId={expandedProjectDeploymentId}
                    onProjectDeploymentSaved={(projectDeploymentId) =>
                        onTabChange(project.id!, 'deployments', projectDeploymentId)
                    }
                    project={project}
                    renderDeployments={(projectDeployments, deploymentContext) => (
                        <ProjectDeploymentRows
                            componentDefinitions={deploymentContext.componentDefinitions}
                            expandAll
                            expandedProjectDeploymentId={expandedProjectDeploymentId}
                            project={project}
                            projectDeployments={projectDeployments}
                            tags={deploymentContext.tags}
                            taskDispatcherDefinitions={deploymentContext.taskDispatcherDefinitions}
                        />
                    )}
                />
            }
            firstAgentPath={agentSummary?.firstAgentPath}
            firstAppPath={appSummary?.firstAppPath}
            firstDataSyncPath={dataSyncSummary?.firstDataSyncPath}
            onTabChange={(tab, nextExpandedProjectDeploymentId) =>
                onTabChange(project.id!, tab, nextExpandedProjectDeploymentId)
            }
            project={project}
            projectGitConfiguration={projectGitConfiguration}
            remainingTags={remainingTags}
            workflowsContent={
                <ProjectWorkflowList
                    componentDefinitions={componentDefinitions}
                    project={project}
                    queryEnabled={workflowsQueryEnabled}
                    taskDispatcherDefinitions={taskDispatcherDefinitions}
                />
            }
        />
    );
};

export default memo(ProjectListRow);
