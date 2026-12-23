import {DropdownMenuItem} from '@/components/DropdownMenu/DropdownMenu';
import PublishToOrganizationMenuItem from '@/pages/automation/project/components/PublishToOrganizationMenuItem';
import {WorkflowShareDialog} from '@/pages/automation/project/components/WorkflowShareDialog';
import WorkflowDialog from '@/shared/components/workflow/WorkflowDialog';
import WorkflowListItemDropdownMenu from '@/shared/components/workflow/WorkflowListItemDropdownMenu';
import EEVersion from '@/shared/edition/EEVersion';
import {Project, Workflow} from '@/shared/middleware/automation/configuration';
import {OrganizationTemplateType} from '@/shared/middleware/graphql';
import {
    useDeleteWorkflowMutation,
    useDuplicateWorkflowMutation,
    useUpdateWorkflowMutation,
} from '@/shared/mutations/automation/workflows.mutations';
import {ProjectWorkflowKeys} from '@/shared/queries/automation/projectWorkflows.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {WorkflowKeys, useGetWorkflowQuery} from '@/shared/queries/automation/workflows.queries';
import {WorkflowTestConfigurationKeys} from '@/shared/queries/platform/workflowTestConfigurations.queries';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useQueryClient} from '@tanstack/react-query';
import {CopyPlusIcon, DownloadIcon, Share2Icon} from 'lucide-react';
import {Suspense, lazy, useState} from 'react';
import {useNavigate, useSearchParams} from 'react-router-dom';
import {toast} from 'sonner';

const OrganizationTemplatePublishDialog = lazy(
    () => import('@/ee/pages/automation/project/components/OrganizationTemplatePublishDialog')
);

interface WorkflowsListItemDropdownMenuProps {
    currentWorkflowId: string;
    project: Project;
    workflow: Workflow;
}

const WorkflowsListItemDropdownMenu = ({currentWorkflowId, project, workflow}: WorkflowsListItemDropdownMenuProps) => {
    const [showEditWorkflowDialog, setShowEditWorkflowDialog] = useState(false);
    const [showOrganizationTemplateDialog, setShowOrganizationTemplateDialog] = useState(false);
    const [showWorkflowShareDialog, setShowWorkflowShareDialog] = useState(false);

    const templatesSubmissionForm = useApplicationInfoStore((state) => state.templatesSubmissionForm.workflows);

    const navigate = useNavigate();
    const [searchParams] = useSearchParams();

    const queryClient = useQueryClient();

    const projectId = project.id!;

    const deleteWorkflowMutation = useDeleteWorkflowMutation({
        onSuccess: () => {
            const deletedProjectWorkflowId = workflow.projectWorkflowId;

            queryClient.removeQueries({queryKey: WorkflowKeys.workflow(workflow.id!)});

            if (deletedProjectWorkflowId) {
                queryClient.removeQueries({
                    queryKey: ProjectWorkflowKeys.projectWorkflow(projectId, deletedProjectWorkflowId),
                });
            }

            void queryClient.invalidateQueries({queryKey: ProjectWorkflowKeys.projectWorkflows(projectId)});
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
            void queryClient.invalidateQueries({exact: true, queryKey: ProjectKeys.project(projectId)});

            if (workflow.id !== currentWorkflowId) {
                return;
            }

            const firstRemainingProjectWorkflowId = project.projectWorkflowIds?.find(
                (projectWorkflowId) => projectWorkflowId !== deletedProjectWorkflowId
            );

            if (firstRemainingProjectWorkflowId) {
                void navigate(
                    `/automation/projects/${projectId}/project-workflows/${firstRemainingProjectWorkflowId}?${searchParams}`
                );
            } else {
                void navigate('/automation/projects');
            }
        },
    });

    const duplicateWorkflowMutation = useDuplicateWorkflowMutation({
        onError: () => {
            void queryClient.invalidateQueries({queryKey: ProjectWorkflowKeys.projectWorkflows(projectId)});
        },
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectWorkflowKeys.projectWorkflows(projectId)});
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            toast('Workflow duplicated successfully.');
        },
    });

    const updateWorkflowMutation = useUpdateWorkflowMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectWorkflowKeys.projectWorkflows(projectId)});
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
            void queryClient.invalidateQueries({
                queryKey: WorkflowTestConfigurationKeys.workflowTestConfiguration(workflow.id!),
            });
            void queryClient.invalidateQueries({queryKey: WorkflowKeys.workflow(workflow.id!)});

            setShowEditWorkflowDialog(false);
        },
    });

    return (
        <WorkflowListItemDropdownMenu
            dialogs={
                <>
                    {showEditWorkflowDialog && (
                        <WorkflowDialog
                            onClose={() => setShowEditWorkflowDialog(false)}
                            onSave={() => {
                                if (workflow.projectWorkflowId) {
                                    void queryClient.invalidateQueries({
                                        queryKey: ProjectWorkflowKeys.projectWorkflow(
                                            projectId,
                                            workflow.projectWorkflowId
                                        ),
                                    });
                                }
                            }}
                            updateWorkflowMutation={updateWorkflowMutation}
                            useGetWorkflowQuery={useGetWorkflowQuery}
                            workflowId={workflow.id!}
                        />
                    )}

                    {showOrganizationTemplateDialog && (
                        <EEVersion hidden={true}>
                            <Suspense fallback={null}>
                                <OrganizationTemplatePublishDialog
                                    defaultName={workflow.label ?? ''}
                                    onClose={() => setShowOrganizationTemplateDialog(false)}
                                    projectId={projectId}
                                    type={OrganizationTemplateType.Workflow}
                                    workflowUuid={workflow.workflowUuid!}
                                />
                            </Suspense>
                        </EEVersion>
                    )}

                    {showWorkflowShareDialog && (
                        <WorkflowShareDialog
                            onOpenChange={() => setShowWorkflowShareDialog(false)}
                            open={showWorkflowShareDialog}
                            projectVersion={project.lastProjectVersion!}
                            workflowId={workflow.id!}
                            workflowUuid={workflow.workflowUuid!}
                        />
                    )}
                </>
            }
            onDelete={() => deleteWorkflowMutation.mutate({id: workflow.id!})}
            onEditClick={() => setShowEditWorkflowDialog(true)}
            workflowLabel={workflow.label}
        >
            <DropdownMenuItem
                icon={<CopyPlusIcon />}
                label="Duplicate"
                onClick={() =>
                    duplicateWorkflowMutation.mutate({
                        id: projectId,
                        workflowId: workflow.id!,
                    })
                }
            />

            <DropdownMenuItem icon={<Share2Icon />} label="Share" onClick={() => setShowWorkflowShareDialog(true)} />

            {!project.codeWorkflow && (
                <PublishToOrganizationMenuItem onSelect={() => setShowOrganizationTemplateDialog(true)} />
            )}

            {templatesSubmissionForm && (
                <DropdownMenuItem
                    icon={<Share2Icon />}
                    label="Share with Community"
                    onClick={() => window.open(templatesSubmissionForm, '_blank')}
                />
            )}

            <DropdownMenuItem
                icon={<DownloadIcon />}
                label="Export"
                onClick={() => (window.location.href = `/api/automation/internal/workflows/${workflow.id}/export`)}
            />
        </WorkflowListItemDropdownMenu>
    );
};

export default WorkflowsListItemDropdownMenu;
