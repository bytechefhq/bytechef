import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip';
import {ComponentDefinitionBasic} from '@/ee/shared/middleware/embedded/configuration';
import {TriggerSubscriptionStatus} from '@/shared/middleware/graphql';
import {ComponentIcon} from 'lucide-react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

import {type TriggerSubscriptionType, useTriggerSubscriptionActions} from './useTriggerSubscriptionActions';

type StatusBadgeStyleType = 'destructive-filled' | 'secondary-filled' | 'success-filled';

export const STATUS_BADGE_STYLE_TYPES: Record<TriggerSubscriptionStatus, StatusBadgeStyleType> = {
    [TriggerSubscriptionStatus.ConnectionError]: 'destructive-filled',
    [TriggerSubscriptionStatus.Disabled]: 'secondary-filled',
    [TriggerSubscriptionStatus.Enabled]: 'success-filled',
    [TriggerSubscriptionStatus.Failed]: 'destructive-filled',
};

export const DELIVERY_STATUS_LABELS: Record<string, string> = {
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

const ConnectedUserTriggerSubscriptionListItem = ({
    componentDefinition,
    connectedUser,
    triggerSubscription,
}: ConnectedUserTriggerSubscriptionListItemProps) => {
    const {dialogs, menu} = useTriggerSubscriptionActions(triggerSubscription);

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

                <div className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.actions}>{menu}</div>
            </li>

            {dialogs}
        </>
    );
};

export default ConnectedUserTriggerSubscriptionListItem;
