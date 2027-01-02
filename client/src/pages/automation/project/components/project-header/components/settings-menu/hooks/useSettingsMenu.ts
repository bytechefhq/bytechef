import resetAgentQueries from '@/pages/automation/agents/utils/resetAgentQueries';
import resetAppQueries from '@/pages/automation/apps/utils/resetAppQueries';
import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import resetDataSyncQueries from '@/pages/automation/data-syncs/utils/resetDataSyncQueries';
import showProjectPullResult from '@/pages/automation/projects/utils/showProjectPullResult';
import {clearWorkflowHistory} from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {getProjectGitApi} from '@/shared/edition/project-git/projectGitApi';
import {discardPendingSaves} from '@/shared/hooks/useDebouncedSave';
import {Project, ProjectApi, Workflow} from '@/shared/middleware/automation/configuration';
import {
    useDeleteProjectMutation,
    useDeleteProjectVersionMutation,
    useDuplicateProjectMutation,
    useRestoreProjectVersionMutation,
} from '@/shared/mutations/automation/projects.mutations';
import {
    useDeleteWorkflowMutation,
    useDuplicateWorkflowMutation,
} from '@/shared/mutations/automation/workflows.mutations';
import {ProjectCategoryKeys} from '@/shared/queries/automation/projectCategories.queries';
import {ProjectTagKeys} from '@/shared/queries/automation/projectTags.queries';
import {ProjectVersionKeys, useGetProjectVersionsQuery} from '@/shared/queries/automation/projectVersions.queries';
import {ProjectWorkflowKeys} from '@/shared/queries/automation/projectWorkflows.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {WorkflowKeys} from '@/shared/queries/automation/workflows.queries';
import {useQueryClient} from '@tanstack/react-query';
import {useNavigate, useSearchParams} from 'react-router-dom';
import {toast} from 'sonner';

interface UseSettingsMenuProps {
    onProjectRestored?: (restoredProject: Project, projectVersion: number) => Promise<void> | void;
    project: Project;
    workflow?: Workflow;
}

export const useSettingsMenu = ({onProjectRestored, project, workflow}: UseSettingsMenuProps) => {
    const {data: projectGitConfiguration} = getProjectGitApi().useProjectGitConfigurationQuery(project.id!);

    const projectId = project.id;

    const navigate = useNavigate();
    const [searchParams] = useSearchParams();

    const {data: projectVersions} = useGetProjectVersionsQuery(project.id!);

    const queryClient = useQueryClient();

    const deleteProjectMutation = useDeleteProjectMutation({
        onSuccess: async (_, projectId) => {
            await navigate('/automation/projects');

            void queryClient.cancelQueries({queryKey: ProjectKeys.project(projectId)});
            queryClient.removeQueries({queryKey: ProjectKeys.project(projectId)});

            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
            void queryClient.invalidateQueries({
                queryKey: ProjectCategoryKeys.projectCategories(project.workspaceId!),
            });
            void queryClient.invalidateQueries({
                queryKey: ProjectTagKeys.projectTags,
            });

            resetAppQueries(queryClient);
        },
    });

    const duplicateProjectMutation = useDuplicateProjectMutation({
        onSuccess: (duplicatedProject) => {
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            resetAppQueries(queryClient);

            const duplicatedProjectFirstWorkflowId = duplicatedProject.projectWorkflowIds?.[0];

            void navigate(
                duplicatedProjectFirstWorkflowId
                    ? `/automation/projects/${duplicatedProject.id}/project-workflows/${duplicatedProjectFirstWorkflowId}?${searchParams}`
                    : '/automation/projects'
            );

            toast('Project duplicated successfully.');
        },
    });

    const duplicateWorkflowMutation = useDuplicateWorkflowMutation({
        onError: () => {
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
        },
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            toast('Workflow duplicated successfully.');
        },
    });

    const pullProjectFromGitMutation = getProjectGitApi().usePullProjectFromGitMutation({
        onSuccess: (projectPullResult) => {
            void queryClient.invalidateQueries({queryKey: ProjectKeys.project(project.id!)});

            void queryClient.invalidateQueries({
                queryKey: ProjectVersionKeys.projectProjectVersions(project.id!),
            });

            resetAgentQueries(queryClient);

            discardPendingSaves();
            useDataSyncSaveStateStore.getState().clearDataSyncSaveTargets();
            resetDataSyncQueries(queryClient);
            resetAppQueries(queryClient);

            showProjectPullResult(projectPullResult);
        },
    });

    const updateProjectGitConfigurationMutation = getProjectGitApi().useUpdateProjectGitConfigurationMutation({});

    const deleteProjectVersionMutation = useDeleteProjectVersionMutation({
        onSuccess: (_, {projectVersion}) => {
            void queryClient.invalidateQueries({
                queryKey: ProjectVersionKeys.projectProjectVersions(project.id!),
            });

            toast(`Version V${projectVersion} deleted.`);
        },
    });

    const restoreProjectVersionMutation = useRestoreProjectVersionMutation({
        onSuccess: async (_, {id, projectVersion}) => {
            const restoredProject = await queryClient.query({
                queryFn: () => new ProjectApi().getProject({id}),
                queryKey: ProjectKeys.project(id),
                staleTime: 0,
            });

            await onProjectRestored?.(restoredProject, projectVersion);

            const currentProjectWorkflowId = workflow?.projectWorkflowId;
            const restoredProjectWorkflowIds = restoredProject.projectWorkflowIds ?? [];

            if (currentProjectWorkflowId && !restoredProjectWorkflowIds.includes(currentProjectWorkflowId)) {
                const firstProjectWorkflowId = restoredProjectWorkflowIds[0];

                void navigate(
                    firstProjectWorkflowId
                        ? `/automation/projects/${id}/project-workflows/${firstProjectWorkflowId}?${searchParams}`
                        : '/automation/projects'
                );

                queryClient.removeQueries({
                    queryKey: ProjectWorkflowKeys.projectWorkflow(id, currentProjectWorkflowId),
                });
            } else if (currentProjectWorkflowId) {
                void queryClient.invalidateQueries({
                    queryKey: ProjectWorkflowKeys.projectWorkflow(id, currentProjectWorkflowId),
                });
            }

            clearWorkflowHistory();

            useWorkflowNodeDetailsPanelStore.getState().reset();

            void queryClient.invalidateQueries({queryKey: ProjectKeys.project(id)});
            void queryClient.invalidateQueries({queryKey: ProjectVersionKeys.projectProjectVersions(id)});
            void queryClient.invalidateQueries({queryKey: ['codeWorkflowSource', {projectId: String(id)}]});

            resetAgentQueries(queryClient);
            resetDataSyncQueries(queryClient);
            resetAppQueries(queryClient);

            toast(`Version V${projectVersion} applied to the draft.`);
        },
    });

    const handleDeleteProjectAlertDialogClick = () => {
        if (project.id) {
            deleteProjectMutation.mutate(project.id);

            void navigate('/automation/projects');
        }
    };

    const deleteWorkflowMutation = useDeleteWorkflowMutation({
        onSuccess: () => {
            const deletedWorkflowId = workflow?.projectWorkflowId;

            const firstRemainingWorkflowId = project?.projectWorkflowIds?.find(
                (projectWorkflowId) => projectWorkflowId !== deletedWorkflowId
            );

            if (!projectId || !deletedWorkflowId || !workflow?.id) {
                return;
            }

            queryClient.removeQueries({
                queryKey: ProjectWorkflowKeys.projectWorkflow(projectId, deletedWorkflowId),
            });

            queryClient.removeQueries({queryKey: WorkflowKeys.workflow(workflow.id)});

            void queryClient.invalidateQueries({
                queryKey: ProjectWorkflowKeys.projectWorkflows(projectId),
            });

            void queryClient.invalidateQueries({
                exact: true,
                queryKey: ProjectKeys.project(projectId),
            });

            const baseUrl = '/automation/projects';
            let firstRemainingWorkflowUrlSuffix = '';

            if (firstRemainingWorkflowId) {
                firstRemainingWorkflowUrlSuffix = `/${projectId}/project-workflows/${firstRemainingWorkflowId}?${searchParams}`;
            }

            void navigate(baseUrl + firstRemainingWorkflowUrlSuffix);
        },
    });

    const handleDeleteWorkflowAlertDialogClick = () => {
        if (project.id && workflow?.id) {
            deleteWorkflowMutation.mutate({
                id: workflow.id,
            });
        }
    };

    const handleDeleteProjectVersion = (projectVersion: number, onSuccess: () => void) => {
        deleteProjectVersionMutation.mutate({id: project.id!, projectVersion}, {onSuccess});
    };

    const handleDuplicateProjectClick = () => {
        duplicateProjectMutation.mutate(project.id!);
    };

    const handleDuplicateWorkflowClick = () => {
        if (!workflow?.id) {
            return;
        }

        duplicateWorkflowMutation.mutate({
            id: project.id!,
            workflowId: workflow.id,
        });
    };

    const handlePullProjectFromGitClick = () => {
        pullProjectFromGitMutation.mutate({id: project.id!});
    };

    const handleRestoreProjectVersion = (projectVersion: number, onSuccess: () => void) => {
        restoreProjectVersionMutation.mutate({id: project.id!, projectVersion}, {onSuccess});
    };

    const handleUpdateProjectGitConfigurationSubmit = ({
        onSuccess,
        projectGitConfiguration,
    }: {
        projectGitConfiguration: {branch: string; enabled: boolean};
        onSuccess: () => void;
    }) => {
        updateProjectGitConfigurationMutation.mutate(
            {
                id: project.id!,
                projectGitConfiguration,
            },
            {
                onSuccess,
            }
        );
    };

    return {
        deleteProjectVersionPending: deleteProjectVersionMutation.isPending,
        handleDeleteProjectAlertDialogClick,
        handleDeleteProjectVersion,
        handleDeleteWorkflowAlertDialogClick,
        handleDuplicateProjectClick,
        handleDuplicateWorkflowClick,
        handlePullProjectFromGitClick,
        handleRestoreProjectVersion,
        handleUpdateProjectGitConfigurationSubmit,
        projectGitConfiguration,
        projectVersions,
        restoreProjectVersionPending: restoreProjectVersionMutation.isPending,
    };
};
