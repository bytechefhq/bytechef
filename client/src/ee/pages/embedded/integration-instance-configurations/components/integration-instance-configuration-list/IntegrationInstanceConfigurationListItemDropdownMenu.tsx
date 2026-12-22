import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import EnvironmentPromotionDialogLoader from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialogLoader';
import PromoteToEnvironmentMenuItem from '@/ee/shared/components/environment-promotion/PromoteToEnvironmentMenuItem';
import {IntegrationInstanceConfigurationKeys} from '@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {PromotionResourceType} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {EditIcon, EllipsisVerticalIcon, RefreshCcwIcon, Trash2Icon, UsersIcon} from 'lucide-react';
import {useState} from 'react';

interface IntegrationInstanceConfigurationListItemDropdownMenuProps {
    canDelete: boolean;
    canEdit: boolean;
    canMoveUsers: boolean;
    integrationInstanceConfigurationId: number;
    integrationInstanceConfigurationName: string;
    onDeleteClick: () => void;
    onEditClick: () => void;
    moveUsersDisabled?: boolean;
    moveUsersDisabledReason?: string;
    onMoveUsersClick: () => void;
    onUpdateIntegrationVersionClick: () => void;
}

const IntegrationInstanceConfigurationListItemDropdownMenu = ({
    canDelete,
    canEdit,
    canMoveUsers,
    integrationInstanceConfigurationId,
    integrationInstanceConfigurationName,
    moveUsersDisabled,
    moveUsersDisabledReason,
    onDeleteClick,
    onEditClick,
    onMoveUsersClick,
    onUpdateIntegrationVersionClick,
}: IntegrationInstanceConfigurationListItemDropdownMenuProps) => {
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const tenantAdmin = useIsTenantAdmin();

    const queryClient = useQueryClient();

    if (!canEdit && !canDelete && !canMoveUsers) {
        return null;
    }

    return (
        <>
            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    <Button icon={<EllipsisVerticalIcon />} size="icon" variant="ghost" />
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end">
                    {canEdit && (
                        <>
                            <DropdownMenuItem icon={<EditIcon />} label="Edit" onClick={onEditClick} />

                            <DropdownMenuItem
                                icon={<RefreshCcwIcon />}
                                label="Change Integration Version"
                                onClick={onUpdateIntegrationVersionClick}
                            />
                        </>
                    )}

                    {canMoveUsers && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span className="block">
                                    <DropdownMenuItem
                                        aria-label="Move Users"
                                        disabled={moveUsersDisabled || !!moveUsersDisabledReason}
                                        icon={<UsersIcon />}
                                        label="Move Users…"
                                        onClick={onMoveUsersClick}
                                    />
                                </span>
                            </TooltipTrigger>

                            {moveUsersDisabledReason && (
                                <TooltipContent side="left">{moveUsersDisabledReason}</TooltipContent>
                            )}
                        </Tooltip>
                    )}

                    {canEdit && tenantAdmin && (
                        <PromoteToEnvironmentMenuItem onClick={() => setShowPromotionDialog(true)} />
                    )}

                    {(canEdit || canMoveUsers) && canDelete && <DropdownMenuSeparator />}

                    {canDelete && (
                        <DropdownMenuItem
                            icon={<Trash2Icon />}
                            label="Delete"
                            onClick={onDeleteClick}
                            variant="destructive"
                        />
                    )}
                </DropdownMenuContent>
            </DropdownMenu>

            {showPromotionDialog && (
                <EnvironmentPromotionDialogLoader
                    onClose={() => setShowPromotionDialog(false)}
                    onPromoted={() => {
                        void queryClient.invalidateQueries({
                            queryKey: IntegrationInstanceConfigurationKeys.integrationInstanceConfigurations,
                        });
                    }}
                    resourceType={PromotionResourceType.IntegrationInstanceConfiguration}
                    sourceEnvironmentId={Number(currentEnvironmentId)}
                    sourceId={String(integrationInstanceConfigurationId)}
                    sourceName={integrationInstanceConfigurationName}
                    targetListPath="/embedded/configurations"
                />
            )}
        </>
    );
};

export default IntegrationInstanceConfigurationListItemDropdownMenu;
