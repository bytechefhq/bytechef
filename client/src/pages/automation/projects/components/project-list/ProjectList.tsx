import {Collapsible} from '@/components/ui/collapsible';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import getProjectAgentSummaries from '@/pages/automation/agents/utils/getProjectAgentSummaries';
import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import getDataSyncPath from '@/pages/automation/data-syncs/utils/getDataSyncPath';
import ProjectDeploymentsPanel from '@/pages/automation/project/components/ProjectDeploymentsPanel';
import ProjectListItem from '@/pages/automation/projects/components/project-list/ProjectListItem';
import {ProjectListItemTabType} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import {ProjectGitConfigurationI} from '@/shared/edition/project-git/projectGitApi';
import {useRetainedListState} from '@/shared/hooks/useRetainedListState';
import {Project, Tag} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useLocation, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import ProjectAgentCreationActions from '../project-agent-list/ProjectAgentCreationActions';
import ProjectAgentList from '../project-agent-list/ProjectAgentList';
import ProjectDataSyncCreationActions from '../project-data-sync-list/ProjectDataSyncCreationActions';
import ProjectDataSyncList from '../project-data-sync-list/ProjectDataSyncList';
import ProjectWorkflowList from '../project-workflow-list/ProjectWorkflowList';

// How long a newly created project stays marked in the list before the mark fades out.
const ARRIVAL_HIGHLIGHT_MS = 1600;

interface OpenProjectI {
    expandedProjectDeploymentId?: number;
    tab: ProjectListItemTabType;
}

const getInitialOpenProjects = (
    searchParams: URLSearchParams,
    locationState: unknown,
    retainedOpenProjects?: Map<number, OpenProjectI>
) => {
    const openProjects = new Map<number, OpenProjectI>(retainedOpenProjects);

    const projectId = Number(searchParams.get('projectId'));

    if (projectId && searchParams.get('tab') === 'deployments') {
        openProjects.set(projectId, {
            expandedProjectDeploymentId: (locationState as {projectDeploymentId?: number} | null)?.projectDeploymentId,
            tab: 'deployments',
        });
    }

    return openProjects;
};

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

    const location = useLocation();

    const [openProjects, setOpenProjects] = useRetainedListState<Map<number, OpenProjectI>>(
        'automationProjects',
        (retainedOpenProjects) => getInitialOpenProjects(searchParams, location.state, retainedOpenProjects)
    );

    const [arrivedProjectId, setArrivedProjectId] = useState<number | undefined>();

    const defaultActiveTabRef = useRef(defaultActiveTab);
    const scrollToProjectIdRef = useRef<number | undefined>(
        searchParams.get('tab') === 'deployments' ? Number(searchParams.get('projectId')) || undefined : undefined
    );
    const markedArrivalProjectIdRef = useRef<number | undefined>(undefined);

    const {agents} = useAgents();
    const {dataSyncs} = useDataSyncs();

    const agentSummariesByProjectId = useMemo(() => getProjectAgentSummaries(agents), [agents]);

    const dataSyncSummariesByProjectId = useMemo(() => {
        const summaries = new Map<number, {count: number; firstDataSyncPath: string}>();

        for (const dataSync of dataSyncs) {
            const dataSyncProjectId = +dataSync.projectId;
            const summary = summaries.get(dataSyncProjectId);

            if (summary) {
                summary.count += 1;
            } else {
                summaries.set(dataSyncProjectId, {count: 1, firstDataSyncPath: getDataSyncPath(dataSync)});
            }
        }

        return summaries;
    }, [dataSyncs]);

    const handleTabChange = useCallback(
        (projectId: number, tab?: ProjectListItemTabType, expandedProjectDeploymentId?: number) => {
            setOpenProjects((previousOpenProjects) => {
                const newOpenProjects = new Map(previousOpenProjects);

                if (tab) {
                    newOpenProjects.set(projectId, {expandedProjectDeploymentId, tab});
                } else {
                    newOpenProjects.delete(projectId);
                }

                return newOpenProjects;
            });
        },
        [setOpenProjects]
    );

    useEffect(() => {
        if (defaultActiveTabRef.current === defaultActiveTab) {
            return;
        }

        defaultActiveTabRef.current = defaultActiveTab;

        setOpenProjects(
            (previousOpenProjects) =>
                new Map([...previousOpenProjects.keys()].map((projectId) => [projectId, {tab: defaultActiveTab}]))
        );
    }, [defaultActiveTab, setOpenProjects]);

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
                            agentsContent={<ProjectAgentList project={project} />}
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
