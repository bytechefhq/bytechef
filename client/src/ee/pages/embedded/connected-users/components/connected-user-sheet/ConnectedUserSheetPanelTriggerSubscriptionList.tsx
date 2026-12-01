import ConnectedUserTriggerSubscriptionListItem from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/ConnectedUserTriggerSubscriptionListItem';
import ConnectedUserTriggerSubscriptionListSkeleton from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/ConnectedUserTriggerSubscriptionListSkeleton';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useConnectedUserTriggerSubscriptionsQuery} from '@/shared/middleware/graphql';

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

    return (
        <div>
            {triggerSubscriptions.length > 0 ? (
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
            ) : (
                <div className="py-4 text-sm">No trigger subscriptions. Create them with the Trigger API.</div>
            )}
        </div>
    );
};

export default ConnectedUserSheetPanelTriggerSubscriptionList;
