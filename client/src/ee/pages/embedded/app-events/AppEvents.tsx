import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import AppEventDialog from '@/ee/pages/embedded/app-events/components/AppEventDialog';
import AppEventList from '@/ee/pages/embedded/app-events/components/AppEventList';
import AppEventsFilterTitle from '@/ee/pages/embedded/app-events/components/AppEventsFilterTitle';
import {EMBEDDED_APP_EVENTS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import {useGetAppEventsQuery} from '@/ee/shared/queries/embedded/appEvents.queries';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {LeftSidebarNav, LeftSidebarNavItem} from '@/shared/layout/LeftSidebarNav';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ZapIcon} from 'lucide-react';

export const APP_EVENT_STEPS = [
    {id: 'createAppEvent', label: 'Create an app event', status: 'current' as const},
    {id: 'startWorkflow', label: 'Start a workflow on it', status: 'upcoming' as const},
    {id: 'fireFromProduct', label: 'Fire it from your product', status: 'upcoming' as const},
];

const AppEvents = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const canCreateAppEventScope = useHasEmbeddedScope('APP_EVENT_CREATE', UNION_ENVIRONMENT_ID);

    const {data: appEvents, error: appEventsError, isLoading: appEventsIsLoading} = useGetAppEventsQuery();

    const initialLoadComplete = useInitialLoadComplete(appEventsIsLoading);

    const isFirstRun = appEvents?.length === 0;

    const canCreateAppEvent = canCreateAppEventScope && !currentEnvironmentId;

    return (
        <PageLoader errors={[appEventsError]} loading={appEventsIsLoading}>
            <LayoutContainer
                header={
                    <Header
                        centerTitle={true}
                        position="main"
                        right={
                            canCreateAppEvent &&
                            appEvents &&
                            appEvents.length > 0 && <AppEventDialog triggerNode={<Button label="New App Event" />} />
                        }
                        title={
                            appEvents && appEvents.length > 0 ? (
                                <AppEventsFilterTitle filterData={{}} workflows={[]} />
                            ) : (
                                isFirstRun && 'App Events'
                            )
                        }
                    />
                }
                leftSidebarBody={
                    <LeftSidebarNav
                        body={
                            <>
                                <LeftSidebarNavItem
                                    item={{
                                        current: true,
                                        name: 'All Workflows',
                                    }}
                                />
                            </>
                        }
                        title="Workflows"
                    />
                }
                leftSidebarHeader={<Header title="App Events" />}
                leftSidebarHidden={!initialLoadComplete || isFirstRun}
                leftSidebarWidth="64"
            >
                {appEvents && appEvents.length > 0 ? (
                    <AppEventList appEvents={appEvents} />
                ) : canCreateAppEventScope ? (
                    <EmptyState
                        actions={
                            canCreateAppEvent && <AppEventDialog triggerNode={<Button label="Create App Event" />} />
                        }
                        description="An app event is something that happens in your product, like a new sign-up or a placed order. Declare it here with the shape of its data, then any integration workflow can start when your product fires it."
                        docsLink={{href: EMBEDDED_APP_EVENTS_DOCUMENTATION_URL, label: 'How app events work'}}
                        icon={<ZapIcon />}
                        title="Create your first app event"
                    >
                        <JourneySteps aria-label="Getting started" steps={APP_EVENT_STEPS} />
                    </EmptyState>
                ) : (
                    <EmptyState
                        description="There are no app events yet."
                        icon={<ZapIcon />}
                        title="No App Events"
                    />
                )}
            </LayoutContainer>
        </PageLoader>
    );
};

export default AppEvents;
