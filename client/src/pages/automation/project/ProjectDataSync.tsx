import DataSyncDetailHeader from '@/pages/automation/data-syncs/components/detail/DataSyncDetailHeader';
import DataSyncWizard from '@/pages/automation/data-syncs/components/wizard/DataSyncWizard';
import invalidateDataSyncQueries from '@/pages/automation/data-syncs/utils/invalidateDataSyncQueries';
import ProjectBreadcrumb from '@/pages/automation/project/components/project-header/components/ProjectBreadcrumb';
import ProjectItemSelect from '@/pages/automation/project/components/project-header/components/ProjectItemSelect';
import ProjectsLeftSidebar from '@/pages/automation/project/components/projects-sidebar/ProjectsLeftSidebar';
import useProjectOfItem from '@/pages/automation/project/hooks/useProjectOfItem';
import useProjectsLeftSidebarStore from '@/pages/automation/project/stores/useProjectsLeftSidebarStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import LeftSidebarButton from '@/shared/layout/LeftSidebarButton';
import {DataSync, useDataSyncQuery} from '@/shared/middleware/graphql';
import {useGetProjectWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useLayoutEffect} from 'react';
import {useNavigate, useParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const ProjectDataSync = () => {
    const {projectLeftSidebarOpen, setProjectLeftSidebarOpen} = useProjectsLeftSidebarStore(
        useShallow((state) => ({
            projectLeftSidebarOpen: state.projectLeftSidebarOpen,
            setProjectLeftSidebarOpen: state.setProjectLeftSidebarOpen,
        }))
    );

    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const navigate = useNavigate();
    const {dataSyncId, projectId} = useParams<{dataSyncId: string; projectId: string}>();

    const queryClient = useQueryClient();

    const {data, dataUpdatedAt} = useDataSyncQuery({id: dataSyncId ?? ''}, {enabled: !!dataSyncId});

    const dataSync = data?.dataSync;

    const project = useProjectOfItem({itemUpdatedAt: dataUpdatedAt, projectId: dataSync?.projectId});

    const {data: projectWorkflows} = useGetProjectWorkflowsQuery(+(dataSync?.projectId ?? 0), !!dataSync);

    useLayoutEffect(() => {
        useWorkflowNodeDetailsPanelStore.getState().reset();
    }, []);

    useEffect(
        () => registerPostTurn(Source.DATA_SYNC, () => invalidateDataSyncQueries(queryClient, {projects: true})),
        [queryClient, registerPostTurn]
    );

    return (
        <div className="flex size-full">
            <div
                className={twMerge(
                    'h-full w-[355px] shrink-0 transition-[margin-left,opacity] duration-300 ease-[cubic-bezier(0.33,1,0.68,1)]',
                    projectLeftSidebarOpen ? 'ml-0 opacity-100' : 'ml-[-355px] opacity-0'
                )}
            >
                <ProjectsLeftSidebar
                    currentDataSyncId={dataSyncId}
                    currentWorkflowId=""
                    onProjectClick={(clickedProjectId, projectWorkflowId) =>
                        navigate(`/automation/projects/${clickedProjectId}/project-workflows/${projectWorkflowId}`)
                    }
                    projectId={+(projectId ?? 0)}
                />
            </div>

            <div className="flex min-w-0 flex-1 flex-col">
                {dataSync && (
                    <DataSyncDetailHeader
                        description={dataSync.description}
                        id={dataSync.id}
                        leading={
                            <div className="flex items-center gap-2">
                                <LeftSidebarButton
                                    onLeftSidebarOpenClick={() => setProjectLeftSidebarOpen(!projectLeftSidebarOpen)}
                                />

                                {project && (
                                    <ProjectBreadcrumb
                                        itemSelect={
                                            <ProjectItemSelect
                                                currentDataSyncId={dataSync.id}
                                                currentLabel={dataSync.title}
                                                onWorkflowValueChange={(projectWorkflowId) =>
                                                    navigate(
                                                        `/automation/projects/${project.id}/project-workflows/${projectWorkflowId}`
                                                    )
                                                }
                                                projectId={project.id!}
                                                projectWorkflows={projectWorkflows ?? []}
                                            />
                                        }
                                        project={project}
                                    />
                                )}
                            </div>
                        }
                        project={project}
                        projectId={dataSync.projectId}
                        title={dataSync.title}
                    />
                )}

                <div className="flex min-h-0 flex-1">
                    {dataSync && (
                        <div className="min-w-0 flex-1 overflow-y-auto">
                            <DataSyncWizard dataSync={dataSync as DataSync} key={dataSync.id} />
                        </div>
                    )}
                </div>
            </div>
        </div>
    );
};

export default ProjectDataSync;
