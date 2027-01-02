import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {
    NO_CONNECTED_USERS_REASON,
    NO_OTHER_CONFIGURATION_REASON,
} from '@/ee/pages/embedded/connected-users/components/move-connected-users-dialog/moveConnectedUsersReasons';
import EnvironmentPromotionDialogLoader from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialogLoader';
import PromoteToEnvironmentMenuItem from '@/ee/shared/components/environment-promotion/PromoteToEnvironmentMenuItem';
import {
    AutomationProjectConfigurationsQuery,
    AutomationProjectsQuery,
    PromotionResourceType,
    useAutomationProjectConfigurationDeleteImpactQuery,
    useDeleteAutomationProjectConfigurationMutation,
    useEnableAutomationProjectConfigurationMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {EditIcon, EllipsisVerticalIcon, RefreshCcwIcon, Trash2Icon, UsersIcon} from 'lucide-react';
import {ReactNode, useState} from 'react';

import AutomationProjectConfigurationMoveUsersDialog from './AutomationProjectConfigurationMoveUsersDialog';

type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];
type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];

interface UseAutomationProjectConfigurationListItemActionsProps {
    configuration: AutomationProjectConfigurationType;
    configurations: AutomationProjectConfigurationType[];
    onEdit: (configuration: AutomationProjectConfigurationType) => void;
    onUpdateVersion: (configuration: AutomationProjectConfigurationType) => void;
    project: AutomationProjectType;
}

interface AutomationProjectConfigurationListItemActionsI {
    dialogs: ReactNode;
    enabledSwitch: ReactNode;
    menu: ReactNode;
    newerVersionAvailable: boolean;
}

const formatCount = (count: number, noun: string): string => `${count} ${count === 1 ? noun : `${noun}s`}`;

export const useAutomationProjectConfigurationListItemActions = ({
    configuration,
    configurations,
    onEdit,
    onUpdateVersion,
    project,
}: UseAutomationProjectConfigurationListItemActionsProps): AutomationProjectConfigurationListItemActionsI => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showMoveUsersDialog, setShowMoveUsersDialog] = useState(false);
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const queryClient = useQueryClient();

    const deleteConfigurationMutation = useDeleteAutomationProjectConfigurationMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['automationProjectConfigurations']});
            void queryClient.invalidateQueries({queryKey: ['automationProjects']});

            setShowDeleteDialog(false);
        },
    });

    const enableConfigurationMutation = useEnableAutomationProjectConfigurationMutation();

    const {data: deleteImpactData, isError: deleteImpactError} = useAutomationProjectConfigurationDeleteImpactQuery(
        {id: configuration.id},
        {enabled: showDeleteDialog}
    );

    const deleteImpact = deleteImpactData?.automationProjectConfigurationDeleteImpact;

    const moveTargetConfigurations = configurations.filter(
        (otherConfiguration) =>
            otherConfiguration.id !== configuration.id &&
            otherConfiguration.projectId === configuration.projectId &&
            otherConfiguration.environmentId === configuration.environmentId
    );

    let deleteDescription = 'Checking what this deletes...';

    if (deleteImpact) {
        deleteDescription = `This deletes ${formatCount(deleteImpact.referenceWorkflowCount, 'workflow')} of ${formatCount(deleteImpact.connectedUserCount, 'user')}. Copies keep working. This cannot be undone.`;
    } else if (deleteImpactError) {
        deleteDescription = 'Could not load what this deletes.';
    }

    const moveUsersDisabledReason =
        moveTargetConfigurations.length === 0
            ? NO_OTHER_CONFIGURATION_REASON
            : configuration.connectedUserCount === 0
              ? NO_CONNECTED_USERS_REASON
              : undefined;

    const newerVersionAvailable =
        project.lastPublishedVersion != null && project.lastPublishedVersion > configuration.projectVersion;

    const enabledSwitch = (
        <Switch
            aria-label="Enable Configuration"
            checked={configuration.enabled}
            disabled={enableConfigurationMutation.isPending}
            onCheckedChange={(enable) =>
                enableConfigurationMutation.mutate(
                    {enable, id: configuration.id},
                    {
                        onSuccess: () => {
                            void queryClient.invalidateQueries({
                                queryKey: ['automationProjectConfigurations'],
                            });
                            void queryClient.invalidateQueries({
                                queryKey: ['automationProjects'],
                            });
                        },
                    }
                )
            }
        />
    );

    const menu = (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button
                    aria-label="Configuration Actions"
                    icon={<EllipsisVerticalIcon />}
                    size="icon"
                    variant="ghost"
                />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                <DropdownMenuItem
                    aria-label="Edit Configuration"
                    icon={<EditIcon />}
                    label="Edit"
                    onClick={() => onEdit(configuration)}
                />

                <DropdownMenuItem
                    aria-label="Change Project Version"
                    icon={<RefreshCcwIcon />}
                    label="Change Project Version"
                    onClick={() => onUpdateVersion(configuration)}
                />

                <Tooltip>
                    <TooltipTrigger asChild>
                        <span className="block">
                            <DropdownMenuItem
                                aria-label="Move Users"
                                disabled={!!moveUsersDisabledReason}
                                icon={<UsersIcon />}
                                label="Move Users…"
                                onClick={() => setShowMoveUsersDialog(true)}
                            />
                        </span>
                    </TooltipTrigger>

                    {moveUsersDisabledReason && <TooltipContent side="left">{moveUsersDisabledReason}</TooltipContent>}
                </Tooltip>

                <PromoteToEnvironmentMenuItem onClick={() => setShowPromotionDialog(true)} />

                <DropdownMenuSeparator />

                <DropdownMenuItem
                    aria-label="Delete Configuration"
                    icon={<Trash2Icon />}
                    label="Delete"
                    onClick={() => setShowDeleteDialog(true)}
                    variant="destructive"
                />
            </DropdownMenuContent>
        </DropdownMenu>
    );

    const dialogs = (
        <>
            <AlertDialog
                confirmDisabled={!deleteImpact}
                description={deleteDescription}
                isPending={deleteConfigurationMutation.isPending}
                onCancel={() => setShowDeleteDialog(false)}
                onConfirm={() => deleteConfigurationMutation.mutate({id: configuration.id})}
                open={showDeleteDialog}
            />

            {showMoveUsersDialog && (
                <AutomationProjectConfigurationMoveUsersDialog
                    configuration={configuration}
                    onClose={() => setShowMoveUsersDialog(false)}
                    targetConfigurations={moveTargetConfigurations}
                />
            )}

            {showPromotionDialog && (
                <EnvironmentPromotionDialogLoader
                    onClose={() => setShowPromotionDialog(false)}
                    onPromoted={() => {
                        void queryClient.invalidateQueries({queryKey: ['automationProjectConfigurations']});
                        void queryClient.invalidateQueries({queryKey: ['automationProjects']});
                    }}
                    resourceType={PromotionResourceType.AutomationConfiguration}
                    sourceEnvironmentId={Number(configuration.environmentId)}
                    sourceId={configuration.id}
                    sourceName={configuration.name}
                    targetListPath="/embedded/automation-configurations"
                />
            )}
        </>
    );

    return {dialogs, enabledSwitch, menu, newerVersionAvailable};
};
