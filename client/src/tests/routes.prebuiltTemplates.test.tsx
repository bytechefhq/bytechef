import PrebuiltTemplatesRoute from '@/pages/automation/templates/components/PrebuiltTemplatesRoute';
import {getRouter} from '@/routes';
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

const findElement = (node: ReactNode, type: unknown): ReactElement<{catalogRequired?: boolean}> | undefined => {
    if (Array.isArray(node)) {
        for (const child of node) {
            const element = findElement(child, type);

            if (element) {
                return element;
            }
        }

        return undefined;
    }

    if (!isValidElement<{catalogRequired?: boolean; children?: ReactNode}>(node)) {
        return undefined;
    }

    return node.type === type ? node : findElement(node.props.children, type);
};

describe('prebuilt template routes', () => {
    const routes = getRouter(new QueryClient()) as unknown as RouteObjectI[];

    it.each([
        [['import', 'template/projects/:id']],
        [['import', 'template/workflows/:id']],
        [['/', '/', 'automation', 'projects/templates/:id']],
        [['/', '/', 'automation', 'projects/:projectId/templates/:id']],
    ])('requires the public catalog for the public template route %j', (pathSegments) => {
        const route = findRoute(routes, pathSegments);

        expect(route).toBeDefined();
        expect(findElement(route!.element, PrebuiltTemplatesRoute)?.props.catalogRequired).toBe(true);
    });

    it.each([
        [['/', '/', 'automation', 'projects/templates']],
        [['/', '/', 'automation', 'projects/:projectId/templates']],
    ])('guards the gallery route %j without requiring the public catalog', (pathSegments) => {
        const route = findRoute(routes, pathSegments);

        expect(route).toBeDefined();

        const prebuiltTemplatesRoute = findElement(route!.element, PrebuiltTemplatesRoute);

        expect(prebuiltTemplatesRoute).toBeDefined();
        expect(prebuiltTemplatesRoute!.props.catalogRequired).toBeFalsy();
    });

    it.each([
        [['/', '/', 'automation', 'projects/templates/organization/:uuid']],
        [['/', '/', 'automation', 'projects/:projectId/templates/organization/:uuid']],
    ])('offers the organization template route %j in the Enterprise Edition only', (pathSegments) => {
        const route = findRoute(routes, pathSegments);

        expect(route).toBeDefined();
        expect(findElement(route!.element, EEVersion)).toBeDefined();
        expect(findElement(route!.element, PrebuiltTemplatesRoute)).toBeUndefined();
    });

    it.each([[['import', 'shared/projects/:id']], [['import', 'shared/workflows/:id']]])(
        'leaves the shared template route %j unguarded',
        (pathSegments) => {
            const route = findRoute(routes, pathSegments);

            expect(route).toBeDefined();
            expect(findElement(route!.element, PrebuiltTemplatesRoute)).toBeUndefined();
        }
    );
});
