import {Collapsible} from '@/components/ui/collapsible';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import getProjectAgentSummaries from '@/pages/automation/agents/utils/getProjectAgentSummaries';
import ProjectAppCreationActions from '@/pages/automation/apps/components/ProjectAppCreationActions';
import ProjectApps from '@/pages/automation/apps/components/ProjectApps';
import useWorkspaceApps from '@/pages/automation/apps/hooks/useWorkspaceApps';
import getProjectAppSummaries from '@/pages/automation/apps/utils/getProjectAppSummaries';
import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import getProjectDataSyncSummaries from '@/pages/automation/data-syncs/utils/getProjectDataSyncSummaries';
import ProjectDeploymentsPanel from '@/pages/automation/project/components/ProjectDeploymentsPanel';
import ProjectListItem from '@/pages/automation/projects/components/project-list/ProjectListItem';
import {useOpenProjects} from '@/pages/automation/projects/hooks/useOpenProjects';
import {ProjectGitConfigurationI} from '@/shared/edition/project-git/projectGitApi';
import {Project, Tag} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {useEffect, useMemo, useRef, useState} from 'react';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import ProjectAgentCreationActions from '../project-agent-list/ProjectAgentCreationActions';
import ProjectAgentList from '../project-agent-list/ProjectAgentList';
import ProjectDataSyncCreationActions from '../project-data-sync-list/ProjectDataSyncCreationActions';
import ProjectDataSyncList from '../project-data-sync-list/ProjectDataSyncList';
import ProjectWorkflowList from '../project-workflow-list/ProjectWorkflowList';

// How long a newly created project stays marked in the list before the mark fades out.
const ARRIVAL_HIGHLIGHT_MS = 1600;

export type ProjectListTabType = 'agents' | 'dataSyncs' | 'workflows';

const ProjectList = ({
    componentDefinitions,
    defaultActiveTab = 'workflows',
    isRefetchingProjects,
    newlyCreatedProjectId,
    projectGitConfigurations,
    projects,
    tags,
    taskDispatcherDefinitions,
}: {
    componentDefinitions?: ComponentDefinitionBasic[];
    defaultActiveTab?: ProjectListTabType;
    isRefetchingProjects?: boolean;
    newlyCreatedProjectId?: number;
    projectGitConfigurations: ProjectGitConfigurationI[];
    projects: Project[];
    tags: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}) => {
    const [searchParams, setSearchParams] = useSearchParams();

    const {handleTabChange, openProjects} = useOpenProjects(defaultActiveTab);

    const [arrivedProjectId, setArrivedProjectId] = useState<number | undefined>();

    const scrollToProjectIdRef = useRef<number | undefined>(
        searchParams.get('tab') === 'deployments' ? Number(searchParams.get('projectId')) || undefined : undefined
    );
    const markedArrivalProjectIdRef = useRef<number | undefined>(undefined);

    const {agents} = useAgents();
    const {dataSyncs} = useDataSyncs();

    const {apps, appsEnabled} = useWorkspaceApps();

    const agentSummariesByProjectId = useMemo(() => getProjectAgentSummaries(agents), [agents]);

    const dataSyncSummariesByProjectId = useMemo(() => getProjectDataSyncSummaries(dataSyncs), [dataSyncs]);

    const appSummariesByProjectId = useMemo(() => getProjectAppSummaries(apps), [apps]);

    useEffect(() => {
        if (!searchParams.has('projectId') && !searchParams.has('tab')) {
            return;
        }

        const remainingSearchParams = new URLSearchParams(searchParams);

        remainingSearchParams.delete('projectId');
        remainingSearchParams.delete('tab');

        setSearchParams(remainingSearchParams, {replace: true});
    }, [searchParams, setSearchParams]);

    useEffect(() => {
        const scrollToProjectId = scrollToProjectIdRef.current;

        if (scrollToProjectId === undefined || !projects.some((project) => project.id === scrollToProjectId)) {
            return;
        }

        scrollToProjectIdRef.current = undefined;

        document.querySelector(`[data-project-id="${scrollToProjectId}"]`)?.scrollIntoView({block: 'start'});
    }, [projects]);

    useEffect(() => {
        if (newlyCreatedProjectId) {
            handleTabChange(newlyCreatedProjectId, 'workflows');
        }
    }, [handleTabChange, newlyCreatedProjectId]);

    // A project just made (here or from a template) may land anywhere in a long list, next to others with its name:
    // bring it into view once it is listed and mark it briefly, so the builder sees which one is new.
    useEffect(() => {
        if (
            !newlyCreatedProjectId ||
            markedArrivalProjectIdRef.current === newlyCreatedProjectId ||
            !projects.some((project) => project.id === newlyCreatedProjectId)
        ) {
            return;
        }

        markedArrivalProjectIdRef.current = newlyCreatedProjectId;

        setArrivedProjectId(newlyCreatedProjectId);

        const prefersReducedMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;

        document
            .querySelector(`[data-project-id="${newlyCreatedProjectId}"]`)
            ?.scrollIntoView({behavior: prefersReducedMotion ? 'auto' : 'smooth', block: 'start'});
    }, [newlyCreatedProjectId, projects]);

    useEffect(() => {
        if (arrivedProjectId === undefined) {
            return;
        }

        const fadeTimeout = setTimeout(() => setArrivedProjectId(undefined), ARRIVAL_HIGHLIGHT_MS);

        return () => clearTimeout(fadeTimeout);
    }, [arrivedProjectId]);

    return (
        <div className="w-full divide-y divide-border/50 self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
            {projects.map((project) => {
                const openProject = openProjects.get(project.id!);
                const projectTagIds = project.tags?.map((tag) => tag.id);
                const agentSummary = agentSummariesByProjectId.get(project.id!);
                const agentCount = agentSummary?.count || 0;
                const dataSyncSummary = dataSyncSummariesByProjectId.get(project.id!);
                const dataSyncCount = dataSyncSummary?.count || 0;
                const appSummary = appSummariesByProjectId.get(project.id!);
                const appCount = appsEnabled ? (appSummary?.count ?? 0) : undefined;

                return (
                    <Collapsible
                        className={twMerge(
                            'group/project mb-2 rounded border border-border/50 motion-safe:transition-[background-color,border-color] motion-safe:duration-700 motion-safe:ease-[cubic-bezier(0.16,1,0.3,1)]',
                            project.id === arrivedProjectId &&
                                'border-stroke-brand-secondary bg-surface-brand-secondary'
                        )}
                        data-arrived={project.id === arrivedProjectId || undefined}
                        data-project-id={project.id}
                        key={project.id}
                        onOpenChange={(open) => handleTabChange(project.id!, open ? defaultActiveTab : undefined)}
                        open={!!openProject}
                    >
                        <ProjectListItem
                            activeTab={openProject?.tab}
                            agentCount={agentCount}
                            agentsActions={
                                agentCount > 0 ? (
                                    <ProjectAgentCreationActions placement="tabRow" project={project} />
                                ) : undefined
                            }
                            agentsContent={
                                <ProjectAgentList componentDefinitions={componentDefinitions} project={project} />
                            }
                            appCount={appCount}
                            appsActions={
                                appCount ? (
                                    <ProjectAppCreationActions placement="tabRow" project={project} />
                                ) : undefined
                            }
                            appsContent={appsEnabled ? <ProjectApps project={project} /> : undefined}
                            dataSyncCount={dataSyncCount}
                            dataSyncsActions={
                                dataSyncCount > 0 ? (
                                    <ProjectDataSyncCreationActions placement="tabRow" project={project} />
                                ) : undefined
                            }
                            dataSyncsContent={<ProjectDataSyncList project={project} />}
                            defaultTab={defaultActiveTab}
                            deploymentsContent={
                                <ProjectDeploymentsPanel
                                    enabled
                                    expandAll
                                    expandedProjectDeploymentId={openProject?.expandedProjectDeploymentId}
                                    onProjectDeploymentSaved={(projectDeploymentId) =>
                                        handleTabChange(project.id!, 'deployments', projectDeploymentId)
                                    }
                                    project={project}
                                />
                            }
                            firstAgentPath={agentSummary?.firstAgentPath}
                            firstAppPath={appSummary?.firstAppPath}
                            firstDataSyncPath={dataSyncSummary?.firstDataSyncPath}
                            key={project.id}
                            onTabChange={(tab, expandedProjectDeploymentId) =>
                                handleTabChange(project.id!, tab, expandedProjectDeploymentId)
                            }
                            project={project}
                            projectGitConfiguration={projectGitConfigurations.find(
                                (projectGitConfiguration) => projectGitConfiguration.projectId === project.id
                            )}
                            remainingTags={tags?.filter((tag) => !projectTagIds?.includes(tag.id))}
                            workflowsContent={
                                <ProjectWorkflowList
                                    componentDefinitions={componentDefinitions}
                                    project={project}
                                    queryEnabled={!isRefetchingProjects}
                                    taskDispatcherDefinitions={taskDispatcherDefinitions}
                                />
                            }
                        />
                    </Collapsible>
                );
            })}
        </div>
    );
};

export default ProjectList;
