import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import TablePagination from '@/components/TablePagination';
import ConnectedUserTriggerSubscriptionListItem, {
    TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES,
} from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/ConnectedUserTriggerSubscriptionListItem';
import {EMBEDDED_TRIGGER_SUBSCRIPTIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {SatelliteDishIcon} from 'lucide-react';

import {useTriggerSubscriptionsPage} from './hooks/useTriggerSubscriptionsPage';

export const TriggerSubscriptions = () => {
    const {
        componentDefinitions,
        componentNamesError,
        environmentScopeNote,
        error,
        filterTitleParts,
        handlePaginationClick,
        hasActiveFilter,
        initialLoadComplete,
        isFirstRun,
        isLoading,
        rows,
        sidebarBody,
        triggerSubscriptionPage,
    } = useTriggerSubscriptionsPage();

    const title = filterTitleParts.length
        ? `Trigger Subscriptions: ${filterTitleParts.join(', ')}`
        : 'All Trigger Subscriptions';

    return (
        <LayoutContainer
            header={!isFirstRun && <Header centerTitle={true} position="main" title={title} />}
            leftSidebarBody={sidebarBody}
            leftSidebarHeader={<Header position="sidebar" title="Trigger Subscriptions" />}
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error, componentNamesError]} loading={isLoading}>
                {rows.length > 0 && triggerSubscriptionPage ? (
                    <div className="flex w-full flex-col gap-y-2 px-4 3xl:mx-auto 3xl:w-4/5">
                        <div
                            className="flex items-center gap-x-4 border-b border-b-border/50 px-3 pb-2 text-xs font-medium text-content-neutral-secondary"
                            role="row"
                        >
                            <span className="flex-1 pl-7" role="columnheader">
                                Subscription
                            </span>

                            <span className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.connectedUser} role="columnheader">
                                Connected user
                            </span>

                            <span className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.lastEvent} role="columnheader">
                                Last event
                            </span>

                            <span className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.status} role="columnheader">
                                Status
                            </span>

                            <span aria-hidden="true" className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.actions} />
                        </div>

                        <ul className="flex flex-col gap-y-1">
                            {rows.map(({connectedUser, triggerSubscription}) => (
                                <ConnectedUserTriggerSubscriptionListItem
                                    componentDefinition={componentDefinitions?.find(
                                        (componentDefinition) =>
                                            componentDefinition.name === triggerSubscription.componentName
                                    )}
                                    connectedUser={connectedUser}
                                    key={triggerSubscription.id}
                                    triggerSubscription={triggerSubscription}
                                />
                            ))}
                        </ul>

                        <TablePagination
                            onClick={handlePaginationClick}
                            pageNumber={triggerSubscriptionPage.number}
                            pageSize={triggerSubscriptionPage.size}
                            totalElements={triggerSubscriptionPage.totalElements}
                            totalPages={triggerSubscriptionPage.totalPages}
                        />
                    </div>
                ) : hasActiveFilter ? (
                    <EmptyFilterResult entityName="trigger subscriptions" entityTitle="Trigger Subscriptions" />
                ) : (
                    <EmptyState
                        description="Your app subscribes its connected users to component triggers with the Trigger API. Every subscription in this environment shows up here, the ones that need attention first, so you can enable, disable or delete them."
                        docsLink={{
                            href: EMBEDDED_TRIGGER_SUBSCRIPTIONS_DOCUMENTATION_URL,
                            label: 'How trigger subscriptions work',
                        }}
                        icon={<SatelliteDishIcon />}
                        note={environmentScopeNote}
                        title="No trigger subscriptions yet"
                    />
                )}
            </PageLoader>
        </LayoutContainer>
    );
};
