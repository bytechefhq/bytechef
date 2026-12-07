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
import {PromotionResourceType} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {EditIcon, EllipsisVerticalIcon, RefreshCcwIcon, Trash2Icon, UsersIcon} from 'lucide-react';
import {useState} from 'react';

interface IntegrationInstanceConfigurationListItemDropdownMenuProps {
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

    const queryClient = useQueryClient();

    return (
        <>
            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    <Button icon={<EllipsisVerticalIcon />} size="icon" variant="ghost" />
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end">
                    <DropdownMenuItem icon={<EditIcon />} label="Edit" onClick={onEditClick} />

                    <DropdownMenuItem
                        icon={<RefreshCcwIcon />}
                        label="Change Integration Version"
                        onClick={onUpdateIntegrationVersionClick}
                    />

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

                    <PromoteToEnvironmentMenuItem onClick={() => setShowPromotionDialog(true)} />

                    <DropdownMenuSeparator />

                    <DropdownMenuItem
                        icon={<Trash2Icon />}
                        label="Delete"
                        onClick={onDeleteClick}
                        variant="destructive"
                    />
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
