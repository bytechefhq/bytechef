import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import TablePagination from '@/components/TablePagination';
import {EMBEDDED_TRIGGER_SUBSCRIPTIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import {useTriggerSubscriptionsPage} from '@/ee/pages/embedded/trigger-subscriptions/hooks/useTriggerSubscriptionsPage';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {SatelliteDishIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import TriggerSubscriptionListSkeleton, {
    TriggerSubscriptionListColumnHeader,
} from './components/TriggerSubscriptionListSkeleton';
import TriggerSubscriptionRow from './components/TriggerSubscriptionRow';

const TriggerSubscriptions2 = () => {
    const {
        componentDefinitions,
        componentNamesError,
        environmentScopeNote,
        error,
        filterTitleParts,
        handlePaginationClick,
        hasActiveFilter,
        isFirstRun,
        isLoading,
        rows,
        sidebarBody,
        triggerSubscriptionPage,
    } = useTriggerSubscriptionsPage();

    const totalElements = triggerSubscriptionPage?.totalElements ?? 0;

    return (
        <LayoutContainer
            header={
                isLoading ? (
                    <ListHeaderSkeleton />
                ) : isFirstRun ? (
                    <Header centerTitle position="main" title="Trigger Subscriptions" />
                ) : (
                    <Header
                        centerTitle
                        position="main"
                        title={
                            <h1 className="flex items-baseline gap-2">
                                <span className="truncate font-semibold">
                                    {filterTitleParts.length
                                        ? filterTitleParts.join(', ')
                                        : 'All trigger subscriptions'}
                                </span>

                                <span
                                    aria-label={`${totalElements} ${totalElements === 1 ? 'trigger subscription' : 'trigger subscriptions'}`}
                                    className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                >
                                    {totalElements}
                                </span>
                            </h1>
                        }
                    />
                )
            }
            leftSidebarBody={sidebarBody}
            leftSidebarHeader={<Header position="sidebar" title="Trigger Subscriptions" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error, componentNamesError]} loading={false}>
                {isLoading ? (
                    <TriggerSubscriptionListSkeleton />
                ) : rows.length > 0 && triggerSubscriptionPage ? (
                    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME, 'flex flex-col gap-3')}>
                        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                            <TriggerSubscriptionListColumnHeader />

                            <ul aria-label="Trigger subscriptions" role="list">
                                {rows.map(({connectedUser, triggerSubscription}) => (
                                    <TriggerSubscriptionRow
                                        componentDefinition={componentDefinitions?.find(
                                            (componentDefinition) =>
                                                componentDefinition.name === triggerSubscription.componentName
                                        )}
                                        connectedUser={connectedUser ?? null}
                                        key={triggerSubscription.id}
                                        triggerSubscription={triggerSubscription}
                                    />
                                ))}
                            </ul>
                        </div>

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

export default TriggerSubscriptions2;
