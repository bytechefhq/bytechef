import {createRoot} from 'react-dom/client';

import './styles/index.css';

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import I18n from '@/i18n';
import {usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {buildLoginPath} from '@/shared/auth/login-redirect-utils';
import {registerEnvironmentHistoryRestore} from '@/shared/navigation/environmentHistory';
import {getOnlyEnabledPlatformType} from '@/shared/navigation/platformMode';
import {ConditionalPostHogProvider} from '@/shared/providers/conditional-posthog-provider';
import {ThemeProvider} from '@/shared/providers/theme-provider';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {guardDomAgainstTranslation} from '@/shared/util/guardDomAgainstTranslation';
import {getLegacyEmbeddedWorkflowBuilderUrl} from '@/shared/util/legacyEmbeddedWorkflowBuilderUrl';
import {registerStaleChunkReload} from '@/shared/util/reloadOnStaleChunk';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactQueryDevtools} from '@tanstack/react-query-devtools';
import {StrictMode} from 'react';
import {RouterProvider} from 'react-router-dom';

import {initUserGuiding} from './hooks/useUserGuiding';
import {getRouter as getMainRouter} from './routes';

registerStaleChunkReload();

registerEnvironmentHistoryRestore();

guardDomAgainstTranslation();

const legacyEmbeddedWorkflowBuilderUrl = getLegacyEmbeddedWorkflowBuilderUrl(window.location);

if (legacyEmbeddedWorkflowBuilderUrl) {
    window.location.replace(legacyEmbeddedWorkflowBuilderUrl);
} else if (process.env.NODE_ENV === 'mock') {
    void import('./mocks/server').then(({worker}) => {
        void worker.start().then(() => renderApp());
    });
} else {
    void renderApp();
}

const publicRoutes = [
    '/accept-invitation',
    '/activate',
    '/chat',
    '/form',
    '/register',
    '/password-reset',
    '/password-reset/finish',
    '/resume',
    '/verify-email',
];

async function renderApp() {
    const container = document.getElementById('root') as HTMLDivElement;
    const root = createRoot(container);
    const queryClient = new QueryClient();

    const router = getMainRouter(queryClient);

    await applicationInfoStore.getState().getApplicationInfo();

    if (applicationInfoStore.getState().application?.edition === 'EE') {
        await import('@/ee/shared/edition/registerEditionModules');
    }

    const onlyEnabledPlatformType = getOnlyEnabledPlatformType();

    if (onlyEnabledPlatformType !== undefined) {
        usePlatformTypeStore.getState().setCurrentType(onlyEnabledPlatformType);
    }

    const {helpHub, userGuiding} = applicationInfoStore.getState();

    if (helpHub.enabled && helpHub.commandBar.orgId) {
        const {init} = await import('commandbar');

        init(helpHub.commandBar.orgId);
    }

    if (userGuiding.enabled && userGuiding.containerId) {
        initUserGuiding(userGuiding.containerId);
    }

    if (
        !publicRoutes.find((publicRoute) => window.location.pathname.startsWith(publicRoute)) &&
        !authenticationStore.getState().sessionHasBeenFetched
    ) {
        const result = await authenticationStore.getState().getAccount();

        if (!result && window.location.pathname !== '/login') {
            window.location.replace(buildLoginPath(window.location));
        }
    }

    root.render(
        <StrictMode>
            <I18n>
                <ThemeProvider defaultTheme="system">
                    <QueryClientProvider client={queryClient}>
                        <ConditionalPostHogProvider>
                            <TooltipProvider>
                                <RouterProvider router={router} />
                            </TooltipProvider>
                        </ConditionalPostHogProvider>

                        {import.meta.env.VITE_REACT_QUERY_DEVTOOLS === 'true' && (
                            <ReactQueryDevtools buttonPosition="bottom-right" initialIsOpen={false} />
                        )}
                    </QueryClientProvider>
                </ThemeProvider>
            </I18n>
        </StrictMode>
    );
}
