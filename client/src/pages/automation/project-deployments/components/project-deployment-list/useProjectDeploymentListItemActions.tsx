import AlertDialog from '@/components/AlertDialog';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import ProjectDeploymentListItemDropdownMenu from '@/pages/automation/project-deployments/components/project-deployment-list/ProjectDeploymentListItemDropdownMenu';
import {useProjectDeploymentsEnabledStore} from '@/pages/automation/project-deployments/stores/useProjectDeploymentsEnabledStore';
import EEVersion from '@/shared/edition/EEVersion';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {PromotionResourceType, useEnvironmentsQuery} from '@/shared/middleware/graphql';
import {useUpdateProjectDeploymentTagsMutation} from '@/shared/mutations/automation/projectDeploymentTags.mutations';
import {
    useDeleteProjectDeploymentMutation,
    useEnableProjectDeploymentMutation,
} from '@/shared/mutations/automation/projectDeployments.mutations';
import {ProjectDeploymentTagKeys} from '@/shared/queries/automation/projectDeploymentTags.queries';
import {ProjectDeploymentKeys} from '@/shared/queries/automation/projectDeployments.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {useQueryClient} from '@tanstack/react-query';
import {ReactNode, Suspense, lazy, useState} from 'react';

import ProjectDeploymentDialog from '../project-deployment-dialog/ProjectDeploymentDialog';

const EnvironmentPromotionDialog = lazy(
    () => import('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog')
);

interface ProjectDeploymentListItemActionsI {
    dialogs: ReactNode;
    enabledSwitch: ReactNode;
    menu: ReactNode;
    openChangeProjectVersion: () => void;
    openEdit: () => void;
    updateProjectDeploymentTagsMutation: ReturnType<typeof useUpdateProjectDeploymentTagsMutation>;
}

export const useProjectDeploymentListItemActions = (
    projectDeployment: ProjectDeployment,
    onChanged?: () => void
): ProjectDeploymentListItemActionsI => {
    const [showChangeProjectVersionDialog, setShowChangeProjectVersionDialog] = useState(false);
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const setProjectDeploymentEnabled = useProjectDeploymentsEnabledStore(
        ({setProjectDeploymentEnabled}) => setProjectDeploymentEnabled
    );

    const {captureProjectDeploymentEnabled} = useAnalytics();

    const queryClient = useQueryClient();

    const environmentsQuery = useEnvironmentsQuery();

    const deleteProjectDeploymentMutation = useDeleteProjectDeploymentMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
            void queryClient.invalidateQueries({queryKey: ['aiAgentDeployments']});
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentTagKeys.projectDeploymentTags});
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            onChanged?.();
        },
    });

    const updateProjectDeploymentTagsMutation = useUpdateProjectDeploymentTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentTagKeys.projectDeploymentTags});
        },
    });

    const enableProjectDeploymentMutation = useEnableProjectDeploymentMutation({
        onSuccess: (_, variables) => {
            if (variables.enable) {
                captureProjectDeploymentEnabled();
            }

            void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
            void queryClient.invalidateQueries({queryKey: ['aiAgentDeployments']});
        },
    });

    const handleOnCheckedChange = (value: boolean) => {
        enableProjectDeploymentMutation.mutate(
            {enable: value, id: projectDeployment.id!},
            {
                onSuccess: () => {
                    setProjectDeploymentEnabled(projectDeployment.id!, !projectDeployment.enabled);
                    projectDeployment!.enabled = !projectDeployment.enabled;

                    onChanged?.();
                },
            }
        );
    };

    const enabledWorkflowCount =
        projectDeployment.projectDeploymentWorkflows?.filter((workflow) => workflow.enabled).length ?? 0;

    const isDeploymentSwitchDisabled =
        enableProjectDeploymentMutation.isPending || (enabledWorkflowCount < 1 && !projectDeployment.enabled);

    const showPromoteToEnvironment = (environmentsQuery.data?.environments?.length ?? 0) >= 2;

    const enabledSwitch = (
        <div className="flex items-center">
            {enableProjectDeploymentMutation.isPending && <LoadingIcon />}

            <Switch
                aria-label={`Enable ${projectDeployment.name}`}
                checked={projectDeployment.enabled}
                disabled={isDeploymentSwitchDisabled}
                onCheckedChange={handleOnCheckedChange}
                onClick={(event) => event.stopPropagation()}
            />
        </div>
    );

    const menu = (
        <ProjectDeploymentListItemDropdownMenu
            onChangeProjectVersionClick={() => setShowChangeProjectVersionDialog(true)}
            onDeleteClick={() => setShowDeleteDialog(true)}
            onEditClick={() => setShowEditDialog(true)}
            onPromoteClick={() => setShowPromotionDialog(true)}
            showPromoteToEnvironment={showPromoteToEnvironment}
        />
    );

    const dialogs = (
        <>
            {showDeleteDialog && (
                <AlertDialog
                    description="This action cannot be undone. This will permanently delete the deployment. The project and its workflows are not affected."
                    isPending={deleteProjectDeploymentMutation.isPending}
                    onCancel={() => setShowDeleteDialog(false)}
                    onConfirm={() => {
                        if (projectDeployment.id) {
                            deleteProjectDeploymentMutation.mutate(projectDeployment.id);
                        }
                    }}
                    open
                />
            )}

            {showEditDialog && (
                <ProjectDeploymentDialog
                    onClose={() => setShowEditDialog(false)}
                    onSuccess={onChanged ? () => onChanged() : undefined}
                    projectDeployment={projectDeployment}
                    redirectOnSubmit={false}
                />
            )}

            {showChangeProjectVersionDialog && (
                <ProjectDeploymentDialog
                    changeProjectVersion={true}
                    onClose={() => setShowChangeProjectVersionDialog(false)}
                    onSuccess={onChanged ? () => onChanged() : undefined}
                    projectDeployment={projectDeployment}
                    redirectOnSubmit={false}
                />
            )}

            {showPromotionDialog && projectDeployment.id != null && projectDeployment.environmentId != null && (
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <EnvironmentPromotionDialog
                            onClose={() => setShowPromotionDialog(false)}
                            onPromoted={() => {
                                void queryClient.invalidateQueries({
                                    queryKey: ProjectDeploymentKeys.projectDeployments,
                                });
                                void queryClient.invalidateQueries({queryKey: ['aiAgentDeployments']});

                                onChanged?.();
                            }}
                            resourceType={PromotionResourceType.ProjectDeployment}
                            sourceEnvironmentId={projectDeployment.environmentId}
                            sourceId={String(projectDeployment.id)}
                            sourceName={projectDeployment.name}
                            targetListPath={`/automation/deployments?projectId=${projectDeployment.projectId}`}
                        />
                    </Suspense>
                </EEVersion>
            )}
        </>
    );

    return {
        dialogs,
        enabledSwitch,
        menu,
        openChangeProjectVersion: () => setShowChangeProjectVersionDialog(true),
        openEdit: () => setShowEditDialog(true),
        updateProjectDeploymentTagsMutation,
    };
};
