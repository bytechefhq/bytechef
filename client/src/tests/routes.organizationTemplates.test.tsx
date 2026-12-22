import {getRouter} from '@/routes';
import PrivateRoute from '@/shared/auth/PrivateRoute';
import {AUTHORITIES} from '@/shared/constants';
import EEVersion from '@/shared/edition/EEVersion';
import {QueryClient} from '@tanstack/react-query';
import {ReactElement, ReactNode, isValidElement} from 'react';
import {describe, expect, it, vi} from 'vitest';

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    createBrowserRouter: (routes: unknown) => routes,
}));

interface RouteObjectI {
    children?: RouteObjectI[];
    element?: ReactNode;
    path?: string;
}

const findRoute = (routes: RouteObjectI[], path: string): RouteObjectI | undefined => {
    for (const route of routes) {
        if (route.path === path) {
            return route;
        }

        const childRoute = findRoute(route.children ?? [], path);

        if (childRoute) {
            return childRoute;
        }
    }

    return undefined;
};

describe('organization templates settings route', () => {
    it('is reachable by tenant administrators on the Enterprise Edition only', () => {
        const routes = getRouter(new QueryClient()) as unknown as RouteObjectI[];

        const route = findRoute(routes, 'organization-templates');

        const element = route?.element as ReactElement<{children: ReactElement; hasAnyAuthorities: string[]}>;

        expect(isValidElement(element)).toBe(true);
        expect(element.type).toBe(PrivateRoute);
        expect(element.props.hasAnyAuthorities).toEqual([AUTHORITIES.ADMIN]);
        expect(element.props.children.type).toBe(EEVersion);
    });
});
