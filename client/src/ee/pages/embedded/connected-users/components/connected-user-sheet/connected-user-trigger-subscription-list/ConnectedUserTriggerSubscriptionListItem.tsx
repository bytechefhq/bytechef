import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip';
import {ComponentDefinitionBasic} from '@/ee/shared/middleware/embedded/configuration';
import {
    ConnectedUserTriggerSubscriptionsQuery,
    TriggerSubscriptionStatus,
    useDeleteTriggerSubscriptionMutation,
    useEnableTriggerSubscriptionMutation,
} from '@/shared/middleware/graphql';
import {QueryClient, useQueryClient} from '@tanstack/react-query';
import {ComponentIcon, EllipsisVerticalIcon, PauseIcon, PlayIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

type TriggerSubscriptionType = ConnectedUserTriggerSubscriptionsQuery['connectedUserTriggerSubscriptions'][number];

type StatusBadgeStyleType = 'destructive-filled' | 'secondary-filled' | 'success-filled';

const STATUS_BADGE_STYLE_TYPES: Record<TriggerSubscriptionStatus, StatusBadgeStyleType> = {
    [TriggerSubscriptionStatus.ConnectionError]: 'destructive-filled',
    [TriggerSubscriptionStatus.Disabled]: 'secondary-filled',
    [TriggerSubscriptionStatus.Enabled]: 'success-filled',
    [TriggerSubscriptionStatus.Failed]: 'destructive-filled',
};

const DELIVERY_STATUS_LABELS: Record<string, string> = {
    DROPPED: 'Delivery dropped',
    FAILED: 'Delivery failed',
    SENT: 'Delivered',
};

export const TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES = {
    actions: 'w-9 shrink-0',
    connectedUser: 'w-48 shrink-0',
    lastEvent: 'w-44 shrink-0',
    status: 'w-36 shrink-0',
};

interface TriggerSubscriptionConnectedUserI {
    externalId: string;
    name?: string | null;
}

interface ConnectedUserTriggerSubscriptionListItemProps {
    componentDefinition?: ComponentDefinitionBasic;
    connectedUser?: TriggerSubscriptionConnectedUserI | null;
    triggerSubscription: TriggerSubscriptionType;
}

const invalidateTriggerSubscriptionQueries = (queryClient: QueryClient) => {
    void queryClient.invalidateQueries({queryKey: ['connectedUserTriggerSubscriptions']});
    void queryClient.invalidateQueries({queryKey: ['triggerSubscriptions']});
    void queryClient.invalidateQueries({queryKey: ['triggerSubscriptionComponentNames']});
};

const ConnectedUserTriggerSubscriptionListItem = ({
    componentDefinition,
    connectedUser,
    triggerSubscription,
}: ConnectedUserTriggerSubscriptionListItemProps) => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);

    const queryClient = useQueryClient();

    const deleteTriggerSubscriptionMutation = useDeleteTriggerSubscriptionMutation({
        onSuccess: () => {
            invalidateTriggerSubscriptionQueries(queryClient);

            setShowDeleteDialog(false);
        },
    });

    const enableTriggerSubscriptionMutation = useEnableTriggerSubscriptionMutation({
        onSuccess: () => {
            invalidateTriggerSubscriptionQueries(queryClient);
        },
    });

    const enabled = triggerSubscription.status === TriggerSubscriptionStatus.Enabled;

    const lastEventDate = triggerSubscription.lastEventDate ? new Date(triggerSubscription.lastEventDate) : undefined;

    const statusBadge = (
        <Badge
            label={triggerSubscription.status}
            styleType={STATUS_BADGE_STYLE_TYPES[triggerSubscription.status]}
            weight="semibold"
        />
    );

    return (
        <>
            <li className="flex min-h-12 items-center justify-between gap-x-4 rounded-md px-3 py-1 hover:bg-surface-neutral-primary-hover">
                <div className="flex min-w-0 flex-1 items-center gap-2.5">
                    {componentDefinition?.icon ? (
                        <InlineSVG className="size-5 shrink-0" src={componentDefinition.icon} />
                    ) : (
                        <ComponentIcon className="size-5 shrink-0 text-content-neutral-secondary" />
                    )}

                    <div className="flex min-w-0 flex-col gap-y-0.5">
                        <span className="truncate text-sm font-semibold">
                            {triggerSubscription.name || triggerSubscription.triggerName}
                        </span>

                        <span className="flex min-w-0 items-center gap-x-1 text-xs text-content-neutral-secondary">
                            <span className="truncate">
                                {componentDefinition?.title || triggerSubscription.componentName}
                            </span>

                            {triggerSubscription.name && (
                                <>
                                    <span aria-hidden="true">·</span>

                                    <span className="truncate">{triggerSubscription.triggerName}</span>
                                </>
                            )}
                        </span>
                    </div>
                </div>

                {connectedUser !== undefined && (
                    <div
                        className={twMerge(
                            'flex min-w-0 flex-col gap-y-0.5',
                            TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.connectedUser
                        )}
                    >
                        {connectedUser ? (
                            <>
                                <span className="truncate text-sm">{connectedUser.externalId}</span>

                                {connectedUser.name && (
                                    <span className="truncate text-xs text-content-neutral-secondary">
                                        {connectedUser.name}
                                    </span>
                                )}
                            </>
                        ) : (
                            <span className="truncate text-sm text-content-neutral-secondary">
                                Deleted connected user
                            </span>
                        )}
                    </div>
                )}

                <div
                    className={twMerge(
                        'flex flex-col gap-y-0.5 text-xs text-content-neutral-secondary',
                        TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.lastEvent
                    )}
                >
                    <span>
                        {lastEventDate
                            ? `${lastEventDate.toLocaleDateString()} ${lastEventDate.toLocaleTimeString()}`
                            : 'No events'}
                    </span>

                    {triggerSubscription.lastDeliveryStatus && (
                        <span>
                            {DELIVERY_STATUS_LABELS[triggerSubscription.lastDeliveryStatus] ||
                                triggerSubscription.lastDeliveryStatus}
                        </span>
                    )}

                    {triggerSubscription.lastDeliveryError && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span className="truncate text-content-destructive-primary">
                                    {triggerSubscription.lastDeliveryError}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent className="max-w-96 break-words" side="left">
                                {triggerSubscription.lastDeliveryError}
                            </TooltipContent>
                        </Tooltip>
                    )}
                </div>

                <div className={twMerge('flex', TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.status)}>
                    {triggerSubscription.errorMessage ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span>{statusBadge}</span>
                            </TooltipTrigger>

                            <TooltipContent side="left">{triggerSubscription.errorMessage}</TooltipContent>
                        </Tooltip>
                    ) : (
                        statusBadge
                    )}
                </div>

                <div className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.actions}>
                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                aria-label="More actions"
                                icon={<EllipsisVerticalIcon className="size-4 hover:cursor-pointer" />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end">
                            <DropdownMenuItem
                                disabled={enableTriggerSubscriptionMutation.isPending}
                                icon={enabled ? <PauseIcon /> : <PlayIcon />}
                                label={enabled ? 'Disable' : 'Enable'}
                                onClick={() =>
                                    enableTriggerSubscriptionMutation.mutate({
                                        enable: !enabled,
                                        id: triggerSubscription.id,
                                    })
                                }
                            />

                            <DropdownMenuItem
                                icon={<Trash2Icon />}
                                label="Delete"
                                onClick={() => setShowDeleteDialog(true)}
                                variant="destructive"
                            />
                        </DropdownMenuContent>
                    </DropdownMenu>
                </div>
            </li>

            <AlertDialog
                isPending={deleteTriggerSubscriptionMutation.isPending}
                onCancel={() => setShowDeleteDialog(false)}
                onConfirm={() => deleteTriggerSubscriptionMutation.mutate({id: triggerSubscription.id})}
                open={showDeleteDialog}
            />
        </>
    );
};

export default ConnectedUserTriggerSubscriptionListItem;
