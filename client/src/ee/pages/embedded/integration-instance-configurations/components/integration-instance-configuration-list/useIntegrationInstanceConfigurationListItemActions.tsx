import AlertDialog from '@/components/AlertDialog';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import {
    CONFIGURATIONS_LOAD_FAILED_REASON,
    NO_OTHER_CONFIGURATION_REASON,
} from '@/ee/pages/embedded/connected-users/components/move-connected-users-dialog/moveConnectedUsersReasons';
import IntegrationInstanceConfigurationListItemDropdownMenu from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/IntegrationInstanceConfigurationListItemDropdownMenu';
import {useIntegrationInstanceConfigurationsEnabledStore} from '@/ee/pages/embedded/integration-instance-configurations/stores/useIntegrationInstanceConfigurationsEnabledStore';
import {IntegrationInstanceConfiguration, IntegrationStatus} from '@/ee/shared/middleware/embedded/configuration';
import {
    useDeleteIntegrationInstanceConfigurationMutation,
    useEnableIntegrationInstanceConfigurationMutation,
    useUpdateIntegrationInstanceConfigurationTagsMutation,
} from '@/ee/shared/mutations/embedded/integrationInstanceConfigurations.mutations';
import {IntegrationInstanceConfigurationTagKeys} from '@/ee/shared/queries/embedded/integrationInstanceConfigurationTags.queries';
import {
    IntegrationInstanceConfigurationKeys,
    useGetIntegrationInstanceConfigurationsQuery,
} from '@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries';
import {useGetIntegrationVersionsQuery} from '@/ee/shared/queries/embedded/integrationVersions.queries';
import {IntegrationKeys} from '@/ee/shared/queries/embedded/integrations.queries';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {ReactNode, useMemo, useState} from 'react';

import IntegrationInstanceConfigurationDialog from '../integration-instance-configuration-dialog/IntegrationInstanceConfigurationDialog';
import IntegrationInstanceConfigurationMoveUsersDialog from './IntegrationInstanceConfigurationMoveUsersDialog';

interface IntegrationInstanceConfigurationListItemActionsI {
    canEditConfiguration: boolean;
    dialogs: ReactNode;
    enabledSwitch: ReactNode;
    latestPublishedVersion?: number;
    menu: ReactNode;
    newerVersionAvailable: boolean;
    openUpdateIntegrationVersion: () => void;
    updateIntegrationInstanceConfigurationTagsMutation: ReturnType<
        typeof useUpdateIntegrationInstanceConfigurationTagsMutation
    >;
}

export const useIntegrationInstanceConfigurationListItemActions = (
    integrationInstanceConfiguration: IntegrationInstanceConfiguration
): IntegrationInstanceConfigurationListItemActionsI => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);
    const [showMoveUsersDialog, setShowMoveUsersDialog] = useState(false);
    const [showUpdateIntegrationVersionDialog, setShowUpdateIntegrationVersionDialog] = useState(false);

    const setIntegrationInstanceConfigurationEnabled = useIntegrationInstanceConfigurationsEnabledStore(
        ({setIntegrationInstanceConfigurationEnabled}) => setIntegrationInstanceConfigurationEnabled
    );
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {captureIntegrationInstanceConfigurationEnabled} = useAnalytics();

    const canDeleteConfiguration = useHasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_DELETE');
    const canEditConfiguration = useHasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_EDIT');
    const canViewConnectedUsers = useHasEmbeddedScope('CONNECTED_USER_VIEW');

    const queryClient = useQueryClient();

    const {data: integrationVersions} = useGetIntegrationVersionsQuery(
        integrationInstanceConfiguration.integrationId!,
        integrationInstanceConfiguration.integrationId != null
    );

    const {data: integrationConfigurations, isError: integrationConfigurationsError} =
        useGetIntegrationInstanceConfigurationsQuery(
            {environmentId: currentEnvironmentId, integrationId: integrationInstanceConfiguration.integrationId},
            integrationInstanceConfiguration.integrationId != null
        );

    const deleteIntegrationInstanceConfigurationMutation = useDeleteIntegrationInstanceConfigurationMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: IntegrationInstanceConfigurationKeys.integrationInstanceConfigurations,
            });
            void queryClient.invalidateQueries({
                queryKey: IntegrationInstanceConfigurationTagKeys.integrationInstanceConfigurationTags,
            });
            void queryClient.invalidateQueries({
                queryKey: IntegrationKeys.integrations,
            });
        },
    });

    const updateIntegrationInstanceConfigurationTagsMutation = useUpdateIntegrationInstanceConfigurationTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: IntegrationInstanceConfigurationKeys.integrationInstanceConfigurations,
            });
            void queryClient.invalidateQueries({
                queryKey: IntegrationInstanceConfigurationTagKeys.integrationInstanceConfigurationTags,
            });
        },
    });

    const enableIntegrationInstanceConfigurationMutation = useEnableIntegrationInstanceConfigurationMutation({
        onSuccess: (_, variables) => {
            if (variables.enable) {
                captureIntegrationInstanceConfigurationEnabled();
            }

            void queryClient.invalidateQueries({
                queryKey: IntegrationInstanceConfigurationKeys.integrationInstanceConfigurations,
            });
        },
    });

    const latestPublishedVersion = useMemo(() => {
        const publishedVersions = (integrationVersions ?? [])
            .filter((integrationVersion) => integrationVersion.status === IntegrationStatus.Published)
            .map((integrationVersion) => integrationVersion.version ?? 0);

        return publishedVersions.length > 0 ? Math.max(...publishedVersions) : undefined;
    }, [integrationVersions]);

    const newerVersionAvailable =
        integrationInstanceConfiguration.integrationVersion != null &&
        latestPublishedVersion !== undefined &&
        latestPublishedVersion > integrationInstanceConfiguration.integrationVersion;

    const moveTargetConfigurations = useMemo(
        () =>
            (integrationConfigurations ?? []).filter(
                (otherConfiguration) => otherConfiguration.id !== integrationInstanceConfiguration.id
            ),
        [integrationConfigurations, integrationInstanceConfiguration.id]
    );

    const moveUsersDisabledReason = useMemo(() => {
        if (integrationConfigurationsError) {
            return CONFIGURATIONS_LOAD_FAILED_REASON;
        }

        return integrationConfigurations && moveTargetConfigurations.length === 0
            ? NO_OTHER_CONFIGURATION_REASON
            : undefined;
    }, [integrationConfigurations, integrationConfigurationsError, moveTargetConfigurations.length]);

    const handleOnCheckedChange = (value: boolean) => {
        enableIntegrationInstanceConfigurationMutation.mutate(
            {
                enable: value,
                id: integrationInstanceConfiguration.id!,
            },
            {
                onSuccess: () => {
                    setIntegrationInstanceConfigurationEnabled(
                        integrationInstanceConfiguration.id!,
                        !integrationInstanceConfiguration.enabled
                    );
                    integrationInstanceConfiguration!.enabled = !integrationInstanceConfiguration.enabled;
                },
            }
        );
    };

    const enabledSwitch = (
        <div className="flex items-center">
            {enableIntegrationInstanceConfigurationMutation.isPending && <LoadingIcon />}

            <Switch
                aria-label={`Enable ${integrationInstanceConfiguration.name}`}
                checked={integrationInstanceConfiguration.enabled}
                disabled={!canEditConfiguration || enableIntegrationInstanceConfigurationMutation.isPending}
                onCheckedChange={handleOnCheckedChange}
            />
        </div>
    );

    const menu = (
        <IntegrationInstanceConfigurationListItemDropdownMenu
            canDelete={canDeleteConfiguration}
            canEdit={canEditConfiguration}
            canMoveUsers={canEditConfiguration && canViewConnectedUsers}
            integrationInstanceConfigurationId={integrationInstanceConfiguration.id!}
            integrationInstanceConfigurationName={integrationInstanceConfiguration.name}
            moveUsersDisabled={!integrationConfigurations}
            moveUsersDisabledReason={moveUsersDisabledReason}
            onDeleteClick={() => setShowDeleteDialog(true)}
            onEditClick={() => setShowEditDialog(true)}
            onMoveUsersClick={() => setShowMoveUsersDialog(true)}
            onUpdateIntegrationVersionClick={() => setShowUpdateIntegrationVersionDialog(true)}
        />
    );

    const dialogs = (
        <>
            {showDeleteDialog && (
                <AlertDialog
                    description="This action cannot be undone. This will permanently delete the instance configuration. The integration and its workflows are not affected."
                    isPending={deleteIntegrationInstanceConfigurationMutation.isPending}
                    onCancel={() => setShowDeleteDialog(false)}
                    onConfirm={() => {
                        if (integrationInstanceConfiguration.id) {
                            deleteIntegrationInstanceConfigurationMutation.mutate(integrationInstanceConfiguration.id);
                        }
                    }}
                    open
                />
            )}

            {showEditDialog && (
                <IntegrationInstanceConfigurationDialog
                    integrationInstanceConfiguration={integrationInstanceConfiguration}
                    onClose={() => setShowEditDialog(false)}
                />
            )}

            {showMoveUsersDialog && (
                <IntegrationInstanceConfigurationMoveUsersDialog
                    configuration={integrationInstanceConfiguration}
                    onClose={() => setShowMoveUsersDialog(false)}
                    targetConfigurations={moveTargetConfigurations}
                />
            )}

            {showUpdateIntegrationVersionDialog && (
                <IntegrationInstanceConfigurationDialog
                    integrationInstanceConfiguration={integrationInstanceConfiguration}
                    onClose={() => setShowUpdateIntegrationVersionDialog(false)}
                    updateIntegrationVersion={true}
                />
            )}
        </>
    );

    return {
        canEditConfiguration,
        dialogs,
        enabledSwitch,
        latestPublishedVersion,
        menu,
        newerVersionAvailable,
        openUpdateIntegrationVersion: () => {
            if (canEditConfiguration) {
                setShowUpdateIntegrationVersionDialog(true);
            }
        },
        updateIntegrationInstanceConfigurationTagsMutation,
    };
};
