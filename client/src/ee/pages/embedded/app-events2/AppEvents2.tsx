import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {APP_EVENT_STEPS} from '@/ee/pages/embedded/app-events/AppEvents';
import AppEventDialog from '@/ee/pages/embedded/app-events/components/AppEventDialog';
import {EMBEDDED_APP_EVENTS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import {AppEvent} from '@/ee/shared/middleware/embedded/configuration';
import {useGetAppEventsQuery} from '@/ee/shared/queries/embedded/appEvents.queries';
import useServerList from '@/pages/automation/servers2/hooks/useServerList';
import {
    SERVER_SORT_KEYS,
    type ServerListEntryI,
    getServerSortDirectionLabel,
    getServerSortKeyLabels,
} from '@/pages/automation/servers2/utils/serverStatus';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ZapIcon} from 'lucide-react';
import {useMemo} from 'react';
import {twMerge} from 'tailwind-merge';

import AppEventListSkeleton, {
    APP_EVENT_FIELDS_LABEL,
    AppEventListColumnHeader,
} from './components/AppEventListSkeleton';
import AppEventRow from './components/AppEventRow';
import {countAppEventFields} from './utils/countAppEventFields';

interface AppEventEntryI extends ServerListEntryI {
    appEvent: AppEvent;
}

const SORT_KEY_LABELS = getServerSortKeyLabels(APP_EVENT_FIELDS_LABEL);

const AppEvents2 = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {data: appEvents, error: appEventsError, isLoading: appEventsIsLoading} = useGetAppEventsQuery();

    const appEventEntries = useMemo(
        () =>
            (appEvents ?? []).map((appEvent): AppEventEntryI => ({
                appEvent,
                enabled: true,
                id: String(appEvent.id),
                lastModifiedDate: appEvent.lastModifiedDate ?? appEvent.createdDate,
                name: appEvent.name,
                toolCount: countAppEventFields(appEvent.schema),
            })),
        [appEvents]
    );

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleServers: visibleEntries,
    } = useServerList(appEventEntries);

    const isFirstRun = !appEventsIsLoading && !appEventsError && appEvents?.length === 0;
    const showList = !appEventsIsLoading && appEventEntries.length > 0;
    const canCreateAppEventScope = useHasEmbeddedScope('APP_EVENT_CREATE', UNION_ENVIRONMENT_ID);
    const canCreate = canCreateAppEventScope && currentEnvironmentId === DEVELOPMENT_ENVIRONMENT;

    return (
        <LayoutContainer
            header={
                appEventsIsLoading ? (
                    <ListHeaderSkeleton />
                ) : isFirstRun ? (
                    <Header centerTitle position="main" title="App Events" />
                ) : (
                    <Header
                        centerTitle
                        position="main"
                        right={
                            <div className="flex items-center gap-2">
                                {showList && (
                                    <ListToolbar
                                        counts={{all: appEventEntries.length}}
                                        defaultSortDirections={{modified: 'desc', name: 'asc', tools: 'desc'}}
                                        filterLabels={{all: 'All'}}
                                        filters={['all']}
                                        onFilterChange={() => undefined}
                                        onSearchTextChange={handleSearchTextChange}
                                        onSortChange={handleSortChange}
                                        searchInputRef={searchInputRef}
                                        searchLabel="Search app events"
                                        searchPlaceholder="Search app events"
                                        searchText={searchText}
                                        sort={sort}
                                        sortDirectionLabel={getServerSortDirectionLabel}
                                        sortKeyLabels={SORT_KEY_LABELS}
                                        sortKeys={SERVER_SORT_KEYS}
                                        statusFilter="all"
                                    />
                                )}

                                {canCreate && <AppEventDialog triggerNode={<Button label="New App Event" />} />}
                            </div>
                        }
                        title={
                            <h1 className="flex items-baseline gap-2">
                                <span className="truncate font-semibold">All app events</span>

                                <span
                                    aria-label={`${appEventEntries.length} ${appEventEntries.length === 1 ? 'app event' : 'app events'}`}
                                    className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                >
                                    {appEventEntries.length}
                                </span>
                            </h1>
                        }
                    />
                )
            }
            leftSidebarHidden
        >
            <PageLoader errors={[appEventsError]} loading={false}>
                {appEventsIsLoading ? (
                    <AppEventListSkeleton />
                ) : showList ? (
                    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
                        <style>{LIST_VIEW_TRANSITION_CSS}</style>

                        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                            {visibleEntries.length > 0 ? (
                                <>
                                    <AppEventListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />

                                    <ul aria-label="App events">
                                        {visibleEntries.map((entry) => (
                                            <AppEventRow
                                                appEvent={entry.appEvent}
                                                fieldCount={entry.toolCount}
                                                key={entry.id}
                                                lastModifiedDate={
                                                    entry.appEvent.lastModifiedDate ?? entry.appEvent.createdDate
                                                }
                                            />
                                        ))}
                                    </ul>
                                </>
                            ) : (
                                <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                                    <p className="text-sm text-content-neutral-secondary">
                                        {`No app events match “${listSearchText.trim()}”.`}
                                    </p>

                                    <Button
                                        label="Clear search"
                                        onClick={() => handleSearchTextChange('')}
                                        size="sm"
                                        variant="outline"
                                    />
                                </div>
                            )}
                        </div>
                    </div>
                ) : (
                    <EmptyState
                        actions={canCreate && <AppEventDialog triggerNode={<Button label="Create App Event" />} />}
                        description="An app event is something that happens in your product, like a new sign-up or a placed order. Declare it here with the shape of its data, then any integration workflow can start when your product fires it."
                        docsLink={{href: EMBEDDED_APP_EVENTS_DOCUMENTATION_URL, label: 'How app events work'}}
                        icon={<ZapIcon />}
                        title="Create your first app event"
                    >
                        <JourneySteps aria-label="Getting started" steps={APP_EVENT_STEPS} />
                    </EmptyState>
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default AppEvents2;
