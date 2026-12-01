import EmptyState from '@/components/EmptyState/EmptyState';
import ConnectedUserTriggerSubscriptionListItem from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/ConnectedUserTriggerSubscriptionListItem';
import ConnectedUserTriggerSubscriptionListSkeleton from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/ConnectedUserTriggerSubscriptionListSkeleton';
import {EMBEDDED_TRIGGER_SUBSCRIPTIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useConnectedUserTriggerSubscriptionsQuery} from '@/shared/middleware/graphql';
import {SatelliteDishIcon} from 'lucide-react';

interface ConnectedUserSheetPanelTriggerSubscriptionListProps {
    connectedUserId: number;
}

const ConnectedUserSheetPanelTriggerSubscriptionList = ({
    connectedUserId,
}: ConnectedUserSheetPanelTriggerSubscriptionListProps) => {
    const {data, isLoading} = useConnectedUserTriggerSubscriptionsQuery({connectedUserId: connectedUserId.toString()});

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({connectionDefinitions: true});

    if (isLoading) {
        return <ConnectedUserTriggerSubscriptionListSkeleton />;
    }

    const triggerSubscriptions = data?.connectedUserTriggerSubscriptions ?? [];

    if (triggerSubscriptions.length === 0) {
        return (
            <EmptyState
                description="When your app subscribes this user to a component trigger with the Trigger API, the subscription shows up here with its status and last event, so you can enable, disable or delete it."
                docsLink={{
                    href: EMBEDDED_TRIGGER_SUBSCRIPTIONS_DOCUMENTATION_URL,
                    label: 'How trigger subscriptions work',
                }}
                icon={<SatelliteDishIcon />}
                title="No trigger subscriptions yet"
            />
        );
    }

    return (
        <ul className="flex flex-col gap-y-1">
            {triggerSubscriptions.map((triggerSubscription) => (
                <ConnectedUserTriggerSubscriptionListItem
                    componentDefinition={componentDefinitions?.find(
                        (componentDefinition) => componentDefinition.name === triggerSubscription.componentName
                    )}
                    key={triggerSubscription.id}
                    triggerSubscription={triggerSubscription}
                />
            ))}
        </ul>
    );
};

export default ConnectedUserSheetPanelTriggerSubscriptionList;
