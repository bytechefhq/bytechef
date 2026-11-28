import PrebuiltTemplatesRoute from '@/pages/automation/templates/components/PrebuiltTemplatesRoute';
import {getRouter} from '@/routes';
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

const findRoute = (routes: RouteObjectI[], pathSegments: string[]): RouteObjectI | undefined => {
    for (const route of routes) {
        if (route.path === pathSegments[0]) {
            if (pathSegments.length === 1) {
                return route;
            }

            const childRoute = findRoute(route.children ?? [], pathSegments.slice(1));

            if (childRoute) {
                return childRoute;
            }
        }

        if (!route.path && route.children) {
            const childRoute = findRoute(route.children, pathSegments);

            if (childRoute) {
                return childRoute;
            }
        }
    }

    return undefined;
};

const containsPrebuiltTemplatesRoute = (node: ReactNode): boolean => {
    if (!isValidElement(node)) {
        return false;
    }

    if (node.type === PrebuiltTemplatesRoute) {
        return true;
    }

    const {children} = (node as ReactElement<{children?: ReactNode}>).props;

    return Array.isArray(children)
        ? children.some((child) => containsPrebuiltTemplatesRoute(child))
        : containsPrebuiltTemplatesRoute(children);
};

describe('prebuilt template routes', () => {
    const routes = getRouter(new QueryClient()) as unknown as RouteObjectI[];

    it.each([[['import', 'template/projects/:id']], [['import', 'template/workflows/:id']]])(
        'guards the import route %j with PrebuiltTemplatesRoute',
        (pathSegments) => {
            const route = findRoute(routes, pathSegments);

            expect(route).toBeDefined();
            expect(containsPrebuiltTemplatesRoute(route!.element)).toBe(true);
        }
    );

    it.each([[['import', 'shared/projects/:id']], [['import', 'shared/workflows/:id']]])(
        'leaves the shared template route %j unguarded',
        (pathSegments) => {
            const route = findRoute(routes, pathSegments);

            expect(route).toBeDefined();
            expect(containsPrebuiltTemplatesRoute(route!.element)).toBe(false);
        }
    );
});
