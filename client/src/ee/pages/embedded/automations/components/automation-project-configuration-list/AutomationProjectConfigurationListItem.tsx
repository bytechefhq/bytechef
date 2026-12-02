import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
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
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import {
    NO_CONNECTED_USERS_REASON,
    NO_OTHER_CONFIGURATION_REASON,
} from '@/ee/pages/embedded/connected-users/components/move-connected-users-dialog/moveConnectedUsersReasons';
import BetaBadge from '@/shared/components/BetaBadge';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import EEVersion from '@/shared/edition/EEVersion';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {
    AutomationProjectConfigurationsQuery,
    AutomationProjectsQuery,
    PromotionResourceType,
    useAutomationProjectConfigurationDeleteImpactQuery,
    useDeleteAutomationProjectConfigurationMutation,
    useEnableAutomationProjectConfigurationMutation,
    useEnvironmentsQuery,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {
    EditIcon,
    EllipsisVerticalIcon,
    FolderIcon,
    RefreshCcwIcon,
    RocketIcon,
    Trash2Icon,
    UsersIcon,
} from 'lucide-react';
import {MouseEvent, Suspense, lazy, useCallback, useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import AutomationProjectConfigurationMoveUsersDialog from './AutomationProjectConfigurationMoveUsersDialog';
import AutomationProjectConfigurationWorkflowList from './AutomationProjectConfigurationWorkflowList';

const EnvironmentPromotionDialog = lazy(
    () => import('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog')
);

type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];
type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];

interface AutomationProjectConfigurationListItemProps {
    configuration: AutomationProjectConfigurationType;
    configurations?: AutomationProjectConfigurationType[];
    divided?: boolean;
    onEdit: (configuration: AutomationProjectConfigurationType) => void;
    onUpdateVersion: (configuration: AutomationProjectConfigurationType) => void;
    project: AutomationProjectType;
    showOpenInProject?: boolean;
    showProjectName?: boolean;
}

const formatCount = (count: number, noun: string): string => `${count} ${count === 1 ? noun : `${noun}s`}`;

const AutomationProjectConfigurationListItem = ({
    configuration,
    configurations = [],
    divided = false,
    onEdit,
    onUpdateVersion,
    project,
    showOpenInProject = false,
    showProjectName = false,
}: AutomationProjectConfigurationListItemProps) => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showMoveUsersDialog, setShowMoveUsersDialog] = useState(false);
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const workflowsCollapsibleTriggerRef = useRef<HTMLButtonElement | null>(null);

    const environmentId = Number(configuration.environmentId);

    const canDelete = useHasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_DELETE', environmentId);
    const canEdit = useHasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_EDIT', environmentId);
    const canViewConnectedUsers = useHasEmbeddedScope('CONNECTED_USER_VIEW', environmentId);

    const canMoveUsers = canEdit && canViewConnectedUsers;

    const queryClient = useQueryClient();

    const environmentsQuery = useEnvironmentsQuery();

    const showPromoteToEnvironment = (environmentsQuery.data?.environments?.length ?? 0) >= 2;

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

    const workflowCount = configuration.workflows.length;

    const lastExecutionDate = configuration.lastExecutionDate ? new Date(configuration.lastExecutionDate) : undefined;

    const handleConfigurationListItemClick = useCallback((event: MouseEvent) => {
        const target = event.target as HTMLElement;

        const interactiveSelectors = [
            '[data-interactive]',
            '[role="menuitem"]',
            '[role="menu"]',
            '[role="switch"]',
            '[data-radix-dropdown-menu-trigger]',
            '[data-radix-collapsible-trigger]',
        ].join(', ');

        if (target.closest(interactiveSelectors) || workflowsCollapsibleTriggerRef.current?.contains(target)) {
            return;
        }

        workflowsCollapsibleTriggerRef.current?.click();
    }, []);

    return (
        <Collapsible
            className={divided ? undefined : 'rounded border border-border/50'}
            defaultOpen={workflowCount > 0}
        >
            <div
                className={twMerge(
                    'flex w-full items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover',
                    workflowCount > 0 && 'cursor-pointer'
                )}
                onClick={handleConfigurationListItemClick}
                role="presentation"
            >
                <ListItemExpandButton hidden={workflowCount === 0} label="Toggle configuration" />

                <div className="flex flex-1 items-center py-1">
                    <div className="flex-1">
                        <div className="flex items-center gap-2">
                            <span className="text-base font-semibold text-content-neutral-primary">
                                {configuration.name}
                            </span>
                        </div>

                        <div className="mt-1 flex min-h-6 items-center">
                            {showProjectName && (
                                <span className="mr-4 flex items-center gap-1 text-xs font-semibold text-muted-foreground">
                                    <FolderIcon aria-hidden="true" className="size-4 shrink-0" />

                                    {project.name}
                                </span>
                            )}

                            <CollapsibleTrigger
                                className="group/configuration mr-4 flex items-center text-xs font-semibold text-muted-foreground"
                                disabled={workflowCount === 0}
                                ref={workflowsCollapsibleTriggerRef}
                            >
                                <span className="mr-1">
                                    {workflowCount === 1 ? '1 workflow' : `${workflowCount} workflows`}
                                </span>
                            </CollapsibleTrigger>
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        {!configuration.automationHubVisible && (
                            <Badge label="Hidden from hub" styleType="secondary-outline" />
                        )}

                        {newerVersionAvailable && <Badge label="Newer version available" styleType="warning-filled" />}

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Badge
                                    label={`V${configuration.projectVersion}`}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            </TooltipTrigger>

                            <TooltipContent>The project version released to this environment</TooltipContent>
                        </Tooltip>

                        <div className="flex min-w-52 flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            <div className="flex items-center">
                                <Switch
                                    aria-label="Enable Configuration"
                                    checked={configuration.enabled}
                                    disabled={!canEdit || enableConfigurationMutation.isPending}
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
                            </div>

                            <Tooltip>
                                <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                                    {lastExecutionDate ? (
                                        <span className="text-xs">
                                            {`Executed at ${lastExecutionDate.toLocaleDateString()} ${lastExecutionDate.toLocaleTimeString()}`}
                                        </span>
                                    ) : (
                                        <span className="text-xs">No executions</span>
                                    )}
                                </TooltipTrigger>

                                <TooltipContent side="left">Last Execution Date</TooltipContent>
                            </Tooltip>
                        </div>

                        {(canEdit || canDelete) && (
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
                                    {canEdit && (
                                        <>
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
                                        </>
                                    )}

                                    {canMoveUsers && (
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

                                            {moveUsersDisabledReason && (
                                                <TooltipContent side="left">{moveUsersDisabledReason}</TooltipContent>
                                            )}
                                        </Tooltip>
                                    )}

                                    {canEdit && showPromoteToEnvironment && (
                                        <EEVersion hidden={true}>
                                            <DropdownMenuItem onClick={() => setShowPromotionDialog(true)}>
                                                <RocketIcon />

                                                <span>Promote to environment…</span>

                                                <BetaBadge className="ml-auto" />
                                            </DropdownMenuItem>
                                        </EEVersion>
                                    )}

                                    {canEdit && canDelete && <DropdownMenuSeparator />}

                                    {canDelete && (
                                        <DropdownMenuItem
                                            aria-label="Delete Configuration"
                                            icon={<Trash2Icon />}
                                            label="Delete"
                                            onClick={() => setShowDeleteDialog(true)}
                                            variant="destructive"
                                        />
                                    )}
                                </DropdownMenuContent>
                            </DropdownMenu>
                        )}
                    </div>
                </div>
            </div>

            <CollapsibleContent className="pl-8">
                <AutomationProjectConfigurationWorkflowList
                    configuration={configuration}
                    project={project}
                    showOpenInProject={showOpenInProject}
                />
            </CollapsibleContent>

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
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <EnvironmentPromotionDialog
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
                    </Suspense>
                </EEVersion>
            )}
        </Collapsible>
    );
};

export default AutomationProjectConfigurationListItem;
