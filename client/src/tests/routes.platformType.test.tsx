import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {getRouter, redirectWhenPlatformTypeDisabled} from '@/routes';
import PlatformTypeRoute from '@/shared/navigation/PlatformTypeRoute';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {ReactElement} from 'react';
import {LoaderFunctionArgs, RouterProvider, createMemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    createBrowserRouter: (routes: unknown) => routes,
}));

interface RouteObjectI {
    children?: RouteObjectI[];
    element?: ReactElement<{type: PlatformType}>;
    loader?: (args: LoaderFunctionArgs) => Promise<Response | null>;
    path?: string;
}

const initialState = applicationInfoStore.getState();

const findPlatformTypeRoute = (routes: RouteObjectI[], path: string): RouteObjectI | undefined => {
    for (const route of routes) {
        if (route.path === path && route.element?.type === PlatformTypeRoute) {
            return route;
        }

        const childRoute = findPlatformTypeRoute(route.children ?? [], path);

        if (childRoute) {
            return childRoute;
        }
    }

    return undefined;
};

const mockApplicationInfoResponse = (automationEnabled: boolean, embeddedEnabled: boolean) => {
    applicationInfoStore.setState({
        application: null,
        getApplicationInfo: async () => {
            await Promise.resolve();

            applicationInfoStore.setState({platformType: {automationEnabled, embeddedEnabled}});
        },
        platformType: {automationEnabled: true, embeddedEnabled: true},
    });
};

describe('platform type routes', () => {
    const routes = getRouter(new QueryClient()) as unknown as RouteObjectI[];

    const getRedirectLocation = async (path: string, url: string) => {
        const route = findPlatformTypeRoute(routes, path);

        const response = await route!.loader!({
            request: new Request(`http://localhost${url}`),
        } as unknown as LoaderFunctionArgs);

        return response?.headers.get('Location');
    };

    beforeEach(() => {
        mockApplicationInfoResponse(true, true);
    });

    afterEach(() => {
        applicationInfoStore.setState(initialState);
    });

    it.each([
        ['automation', PlatformType.AUTOMATION],
        ['embedded', PlatformType.EMBEDDED],
    ])('guards the %s route with its own type', (path, type) => {
        expect(findPlatformTypeRoute(routes, path)?.element?.props.type).toBe(type);
    });

    it('waits for the settings and sends Embedded pages to Automation when Embedded is disabled', async () => {
        mockApplicationInfoResponse(true, false);

        expect(await getRedirectLocation('embedded', '/embedded/integrations/1')).toBe('/automation');
        expect(await getRedirectLocation('automation', '/automation/projects')).toBeUndefined();
    });

    it('waits for the settings and sends Automation pages to Embedded when Automation is disabled', async () => {
        mockApplicationInfoResponse(false, true);

        expect(await getRedirectLocation('automation', '/automation/projects/1')).toBe('/embedded');
        expect(await getRedirectLocation('automation', '/automation/approval-tasks')).toBeUndefined();
        expect(await getRedirectLocation('embedded', '/embedded/integrations')).toBeUndefined();
    });

    it('redirects a disabled page whose own loader fails before the settings arrive', async () => {
        mockApplicationInfoResponse(true, false);

        const router = createMemoryRouter(
            [
                {element: <div>Automation page</div>, path: '/automation'},
                {
                    children: [
                        {
                            element: <div>Embedded page</div>,
                            loader: () => {
                                throw new Error('404');
                            },
                            path: 'integrations/:integrationId',
                        },
                    ],
                    element: <PlatformTypeRoute type={PlatformType.EMBEDDED} />,
                    errorElement: <div>Error page</div>,
                    loader: ({request}) => redirectWhenPlatformTypeDisabled(PlatformType.EMBEDDED, request),
                    path: '/embedded',
                },
            ],
            {initialEntries: ['/embedded/integrations/1']}
        );

        render(<RouterProvider router={router} />);

        expect(await screen.findByText('Automation page')).toBeInTheDocument();
    });
});
