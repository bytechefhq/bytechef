import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {
    DELIVERY_STATUS_LABELS,
    STATUS_BADGE_STYLE_TYPES,
} from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/ConnectedUserTriggerSubscriptionListItem';
import {
    type TriggerSubscriptionType,
    useTriggerSubscriptionActions,
} from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/useTriggerSubscriptionActions';
import {TRIGGER_SUBSCRIPTION_STATUS_LABELS} from '@/ee/pages/embedded/trigger-subscriptions/hooks/useTriggerSubscriptionsPage';
import {ComponentDefinitionBasic} from '@/ee/shared/middleware/embedded/configuration';
import {format} from 'date-fns';
import {ComponentIcon} from 'lucide-react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

import {
    TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES,
    TRIGGER_SUBSCRIPTION_ROW_GRID_CLASS_NAME,
} from './triggerSubscriptionRowGrid';

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface TriggerSubscriptionRowConnectedUserI {
    externalId: string;
    name?: string | null;
}

interface TriggerSubscriptionRowProps {
    componentDefinition?: ComponentDefinitionBasic;
    connectedUser: TriggerSubscriptionRowConnectedUserI | null;
    triggerSubscription: TriggerSubscriptionType;
}

const TriggerSubscriptionRow = ({
    componentDefinition,
    connectedUser,
    triggerSubscription,
}: TriggerSubscriptionRowProps) => {
    const subscriptionName = triggerSubscription.name || triggerSubscription.triggerName;

    const {dialogs, menu} = useTriggerSubscriptionActions(triggerSubscription, `Actions for ${subscriptionName}`);

    const componentTitle = componentDefinition?.title || triggerSubscription.componentName;

    const lastEventDate = triggerSubscription.lastEventDate ? new Date(triggerSubscription.lastEventDate) : undefined;

    const statusBadge = (
        <Badge
            label={TRIGGER_SUBSCRIPTION_STATUS_LABELS[triggerSubscription.status]}
            styleType={STATUS_BADGE_STYLE_TYPES[triggerSubscription.status]}
            weight="semibold"
        />
    );

    return (
        <li className="border-b border-stroke-neutral-secondary bg-background last:border-b-0">
            <div className={twMerge(TRIGGER_SUBSCRIPTION_ROW_GRID_CLASS_NAME, 'min-h-14 py-2')}>
                <div
                    className={twMerge(
                        TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.name,
                        'flex min-w-0 items-center gap-2.5'
                    )}
                >
                    {componentDefinition?.icon ? (
                        <InlineSVG className="size-5 shrink-0" src={componentDefinition.icon} />
                    ) : (
                        <ComponentIcon className="size-5 shrink-0 text-content-neutral-secondary" />
                    )}

                    <div className="flex min-w-0 flex-col">
                        <span className="truncate text-sm font-medium">{subscriptionName}</span>

                        <span className="truncate text-xs text-content-neutral-secondary">
                            {triggerSubscription.name
                                ? `${componentTitle} · ${triggerSubscription.triggerName}`
                                : componentTitle}
                        </span>
                    </div>
                </div>

                <div className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.user, 'flex flex-col')}>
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
                        <span className="truncate text-sm text-content-neutral-secondary">Deleted connected user</span>
                    )}
                </div>

                <div className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.event, 'flex flex-col')}>
                    {lastEventDate ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums">
                                    <span className="sr-only">Last event </span>

                                    {format(lastEventDate, DATE_FORMAT)}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>{`Last event ${format(lastEventDate, DATE_TIME_FORMAT)}`}</TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-sm text-content-neutral-secondary">No events</span>
                    )}

                    {triggerSubscription.lastDeliveryStatus &&
                        (triggerSubscription.lastDeliveryError ? (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <span className="cursor-default truncate text-xs text-content-destructive-primary">
                                        {DELIVERY_STATUS_LABELS[triggerSubscription.lastDeliveryStatus] ||
                                            triggerSubscription.lastDeliveryStatus}
                                    </span>
                                </TooltipTrigger>

                                <TooltipContent className="max-w-96 break-words">
                                    {triggerSubscription.lastDeliveryError}
                                </TooltipContent>
                            </Tooltip>
                        ) : (
                            <span className="truncate text-xs text-content-neutral-secondary">
                                {DELIVERY_STATUS_LABELS[triggerSubscription.lastDeliveryStatus] ||
                                    triggerSubscription.lastDeliveryStatus}
                            </span>
                        ))}
                </div>

                <div className={TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.status}>
                    {triggerSubscription.errorMessage ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span className="cursor-default">{statusBadge}</span>
                            </TooltipTrigger>

                            <TooltipContent className="max-w-96 break-words">
                                {triggerSubscription.errorMessage}
                            </TooltipContent>
                        </Tooltip>
                    ) : (
                        statusBadge
                    )}
                </div>

                <div className={TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.menu}>{menu}</div>
            </div>

            {dialogs}
        </li>
    );
};

export default TriggerSubscriptionRow;
