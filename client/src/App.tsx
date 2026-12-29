import CommandBarErrorFallback from '@/components/CommandBar/CommandBarErrorFallback';
import {SidebarInset, SidebarProvider} from '@/components/ui/sidebar';
import {Toaster} from '@/components/ui/sonner';
import useFetchInterceptor from '@/config/useFetchInterceptor';
import useEmbeddedGettingStartedCompleted from '@/ee/pages/embedded/getting-started/hooks/useEmbeddedGettingStartedCompleted';
import shouldShowEmbeddedGettingStarted from '@/ee/pages/embedded/getting-started/shouldShowEmbeddedGettingStarted';
import {useCloseIntegrationsLeftSidebarOnLeave} from '@/ee/pages/embedded/integration/hooks/useCloseIntegrationsLeftSidebarOnLeave';
import {useUserGuiding} from '@/hooks/useUserGuiding';
import useAutomationGettingStartedCompleted from '@/pages/automation/getting-started/hooks/useAutomationGettingStartedCompleted';
import shouldShowAutomationGettingStarted from '@/pages/automation/getting-started/shouldShowAutomationGettingStarted';
import {useCloseProjectsLeftSidebarOnLeave} from '@/pages/automation/project/hooks/useCloseProjectsLeftSidebarOnLeave';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {EMBEDDED_GETTING_STARTED_PATH} from '@/pages/home/constants/platformModes';
import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useCommandBarWiring} from '@/shared/command-bar/useCommandBarWiring';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {AUTHORITIES, DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import ErrorBoundary from '@/shared/error/ErrorBoundary';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import useEnvironmentHistory from '@/shared/hooks/useEnvironmentHistory';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useHelpHub} from '@/shared/hooks/useHelpHub';
import {useLoadWorkspaceScopes} from '@/shared/hooks/useLoadWorkspaceScopes';
import {useOnLogout} from '@/shared/hooks/useOnLogout';
import {useResendTestRunStops} from '@/shared/hooks/useResendTestRunStops';
import {useClearRetainedListStatesOnLeave} from '@/shared/hooks/useRetainedListState';
import {MobileTopNavigation} from '@/shared/layout/MobileTopNavigation';
import {TrialBanner} from '@/shared/layout/TrialBanner';
import {AppSidebar} from '@/shared/layout/app-sidebar/AppSidebar';
import RedesignedListRedirect from '@/shared/navigation/RedesignedListRedirect';
import {
    NavigationType,
    automationNavigation,
    filterAutomationNavigation,
} from '@/shared/navigation/automationNavigation';
import {toRedesignedEmbeddedNavigation} from '@/shared/navigation/embeddedNavigation';
import {embeddedNavigation, platformNavigation} from '@/shared/navigation/navigationItems';
import {isPlatformTypeEnabled, resolveShellPlatformMode} from '@/shared/navigation/platformMode';
import {isStandaloneRoute} from '@/shared/navigation/standaloneRoutes';
import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useQueryClient} from '@tanstack/react-query';
import {Suspense, lazy, useEffect, useLayoutEffect, useMemo} from 'react';
import {Outlet, useLocation} from 'react-router-dom';
import {useShallow} from 'zustand/react/shallow';

const CopilotPanel = lazy(() => import('@/shared/components/copilot/CopilotPanel'));
const CommandBarDialog = lazy(() => import('@/components/CommandBar/CommandBarDialog'));

function App() {
    const commandBarOpen = useCommandBarStore((state) => state.open);

    const {ai, assetFileEnabled, billingEnabled, edition} = useApplicationInfoStore(
        useShallow((state) => ({
            ai: state.ai,
            assetFileEnabled: state.assetFile.enabled,
            billingEnabled: state.billing.enabled,
            edition: state.application?.edition,
        }))
    );
    const {
        account,
        authenticated,
        reset: resetAuthentication,
    } = useAuthenticationStore(
        useShallow((state) => ({
            account: state.account,
            authenticated: state.authenticated,
            reset: state.reset,
        }))
    );
    const copilotPanelOpen = useCopilotPanelStore((state) => state.copilotPanelOpen);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const {currentType, setCurrentType} = usePlatformTypeStore(
        useShallow((state) => ({
            currentType: state.currentType,
            setCurrentType: state.setCurrentType,
        }))
    );

    const analytics = useAnalytics();
    const helpHub = useHelpHub();
    const location = useLocation();
    const queryClient = useQueryClient();
    const userGuiding = useUserGuiding();

    const platformMode = resolveShellPlatformMode(location.pathname, currentType);

    useFetchInterceptor();
    useResendTestRunStops();
    useEnvironmentHistory();
    useLoadWorkspaceScopes(platformMode === PlatformType.AUTOMATION ? currentWorkspaceId : undefined);

    const canEditWorkspace = useHasWorkspaceScope(currentWorkspaceId, 'PROJECT_CREATE');

    const ff_7980 = useFeatureFlagsStore()('ff-7980');

    const isAdmin = !!account?.authorities?.includes(AUTHORITIES.ADMIN);
    const isAutomationMode = platformMode === PlatformType.AUTOMATION;
    const isEmbeddedMode = platformMode === PlatformType.EMBEDDED;

    const embeddedGettingStartedCompleted = useEmbeddedGettingStartedCompleted(
        currentEnvironmentId === DEVELOPMENT_ENVIRONMENT && isEmbeddedMode && isAdmin && edition === EditionType.EE
    );

    const automationGettingStartedCompleted = useAutomationGettingStartedCompleted({
        enabled:
            isAutomationMode &&
            canEditWorkspace &&
            currentEnvironmentId === DEVELOPMENT_ENVIRONMENT &&
            currentWorkspaceId !== undefined,
        workspaceId: currentWorkspaceId!,
    });

    const showAutomationGettingStarted = shouldShowAutomationGettingStarted({
        canEdit: canEditWorkspace,
        completed: automationGettingStartedCompleted,
        development: currentEnvironmentId === DEVELOPMENT_ENVIRONMENT,
    });

    const showEmbeddedGettingStarted = shouldShowEmbeddedGettingStarted({
        completed: embeddedGettingStartedCompleted,
        edition,
        environmentId: currentEnvironmentId,
        isAdmin,
    });

    const filteredAutomationNavigation = useMemo(
        () =>
            filterAutomationNavigation({
                aiHubEnabled: ai.hub.enabled,
                assetFileEnabled,
                currentEnvironmentId,
                edition,
                gettingStartedVisible: showAutomationGettingStarted,
                knowledgeBaseEnabled: ai.knowledgeBase.enabled,
                redesignedListsEnabled: ff_7980,
            }),
        [
            ai.hub.enabled,
            ai.knowledgeBase.enabled,
            assetFileEnabled,
            currentEnvironmentId,
            edition,
            ff_7980,
            showAutomationGettingStarted,
        ]
    );

    const filteredEmbeddedNavigation = useMemo(
        () =>
            toRedesignedEmbeddedNavigation(
                embeddedNavigation.filter((navItem) => {
                    if (navItem.href === EMBEDDED_GETTING_STARTED_PATH) {
                        return showEmbeddedGettingStarted;
                    }

                    if (currentEnvironmentId !== 0 && navItem.href === '/embedded/integrations') {
                        return false;
                    }

                    if (currentEnvironmentId !== DEVELOPMENT_ENVIRONMENT && navItem.href === '/embedded/automations') {
                        return false;
                    }

                    if (
                        currentEnvironmentId === DEVELOPMENT_ENVIRONMENT &&
                        navItem.href === '/embedded/configurations'
                    ) {
                        return false;
                    }

                    if (
                        currentEnvironmentId === DEVELOPMENT_ENVIRONMENT &&
                        navItem.href === '/embedded/automation-configurations'
                    ) {
                        return false;
                    }

                    return true;
                }),
                ff_7980
            ),
        [currentEnvironmentId, ff_7980, showEmbeddedGettingStarted]
    );

    let navigation: NavigationType[] = [];

    if (platformMode === PlatformType.AUTOMATION) {
        navigation = filteredAutomationNavigation;
    } else if (platformMode === PlatformType.EMBEDDED) {
        navigation = filteredEmbeddedNavigation;
    }

    useCommandBarWiring({
        automationNavigation: filteredAutomationNavigation,
        embeddedNavigation: filteredEmbeddedNavigation,
    });

    const standaloneRoute = isStandaloneRoute(location.pathname);

    useCloseIntegrationsLeftSidebarOnLeave(location.pathname);
    useCloseProjectsLeftSidebarOnLeave(location.pathname);
    useClearRetainedListStatesOnLeave(location.pathname);

    useEffect(() => {
        if (account) {
            helpHub.boot(account);
            helpHub.addRouter();
            userGuiding.identify(account);
        }
    }, [account, helpHub, userGuiding]);

    useOnLogout(() => analytics.reset());

    useLayoutEffect(() => {
        document.title =
            [...automationNavigation, ...embeddedNavigation, ...platformNavigation]
                .filter(
                    (navItem) => location.pathname === navItem.href || location.pathname.startsWith(`${navItem.href}/`)
                )
                .sort((navItem, otherNavItem) => otherNavItem.href.length - navItem.href.length)[0]?.name ?? 'ByteChef';
    }, [location]);

    useEffect(() => {
        if (!authenticated) {
            helpHub.shutdown();
            userGuiding.shutdown();

            resetAuthentication();

            void queryClient.resetQueries();
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [authenticated]);

    useEffect(() => {
        let type;

        if (location.pathname.includes('/automation/')) {
            type = PlatformType.AUTOMATION;
        } else if (location.pathname.includes('/embedded/')) {
            type = PlatformType.EMBEDDED;
        }

        if (type !== undefined && type !== currentType && isPlatformTypeEnabled(type)) {
            setCurrentType(type);
        }
    }, [currentType, location, setCurrentType]);

    return authenticated ? (
        <div className="flex h-full flex-col">
            {billingEnabled && platformMode === PlatformType.AUTOMATION && <TrialBanner />}

            {/* transform-gpu gives fixed-position descendants (page sidebars) a containing
                block scoped to this element, so they render below the banner instead of
                anchoring to the viewport top and overlapping it. */}

            <SidebarProvider className="min-h-0 flex-1 transform-gpu" defaultOpen={false}>
                {!standaloneRoute && <AppSidebar navigation={navigation} />}

                <SidebarInset className="flex h-full min-w-0 flex-col">
                    {!standaloneRoute && <MobileTopNavigation />}

                    <div className="flex min-h-0 w-full flex-1">
                        <div className="flex h-full min-w-0 flex-1">
                            <RedesignedListRedirect>
                                <Outlet />
                            </RedesignedListRedirect>
                        </div>

                        {ai.copilot.enabled && (
                            <aside className="h-full shrink-0">
                                <Suspense fallback={null}>
                                    <CopilotPanel open={copilotPanelOpen} />
                                </Suspense>
                            </aside>
                        )}
                    </div>
                </SidebarInset>

                {commandBarOpen && (
                    <ErrorBoundary fallback={<CommandBarErrorFallback />}>
                        <Suspense fallback={null}>
                            <CommandBarDialog />
                        </Suspense>
                    </ErrorBoundary>
                )}
            </SidebarProvider>

            <Toaster />
        </div>
    ) : (
        <Outlet />
    );
}

export default App;
