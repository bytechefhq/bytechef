import {render, screen} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApiCollections from '../ApiCollections';

const hoisted = vi.hoisted(() => ({
    apiCollections: undefined as unknown[] | undefined,
    apiCollectionsIsLoading: false,
    hasScope: true,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => hoisted.hasScope,
}));

vi.mock('@/ee/shared/mutations/automation/apiCollections.queries', () => ({
    useGetApiCollectionsQuery: () => ({
        data: hoisted.apiCollections,
        error: null,
        isLoading: hoisted.apiCollectionsIsLoading,
    }),
}));

vi.mock('@/ee/shared/mutations/automation/apiCollectionTags.queries', () => ({
    useGetApiCollectionTagsQuery: () => ({data: [], error: null, isLoading: false}),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({data: [], error: null, isLoading: false}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarNav', () => ({default: () => null}));

vi.mock('@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarHeader', () => ({default: () => null}));

vi.mock('@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionDialog', () => ({
    default: ({triggerNode}: {triggerNode: ReactNode}) => triggerNode,
}));

vi.mock('@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionsFilterTitle', () => ({
    default: () => <span>API collections title</span>,
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet',
    () => ({default: () => null})
);

vi.mock('@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionList', () => ({
    default: ({
        apiCollections,
        arrivedApiCollectionId,
    }: {
        apiCollections: Array<{id: number; name: string}>;
        arrivedApiCollectionId?: string;
    }) => (
        <ul>
            {apiCollections.map((apiCollection) => (
                <li data-arrived={String(String(apiCollection.id) === arrivedApiCollectionId)} key={apiCollection.id}>
                    {apiCollection.name}
                </li>
            ))}
        </ul>
    ),
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children, header}: {children: ReactNode; header: ReactNode}) => (
        <div>
            {header}

            {children}
        </div>
    ),
}));

const API_COLLECTIONS = [
    {endpoints: [], id: 4, name: 'Public API'},
    {endpoints: [], id: 5, name: 'Internal API'},
];

const renderPage = (initialEntry = '/automation/api-platform/api-collections') =>
    render(
        <MemoryRouter initialEntries={[initialEntry]}>
            <ApiCollections />
        </MemoryRouter>
    );

describe('ApiCollections', () => {
    beforeEach(() => {
        hoisted.hasScope = true;

        hoisted.apiCollections = API_COLLECTIONS;
        hoisted.apiCollectionsIsLoading = false;
    });

    it('hides the create button from a member who may not create an API collection', () => {
        hoisted.hasScope = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'New API Collection'})).not.toBeInTheDocument();
    });

    it('lists the API collections under the filter title with the new collection button', () => {
        renderPage();

        expect(screen.getByText('API collections title')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New API Collection'})).toBeInTheDocument();
        expect(screen.getByText('Public API')).toHaveAttribute('data-arrived', 'false');
    });

    it('opens the API collection named in the URL', () => {
        renderPage('/automation/api-platform/api-collections?apiCollectionId=5');

        expect(screen.getByText('Internal API')).toHaveAttribute('data-arrived', 'true');
        expect(screen.getByText('Public API')).toHaveAttribute('data-arrived', 'false');
    });

    it('waits for the list before looking for the API collection named in the URL', () => {
        hoisted.apiCollectionsIsLoading = true;

        renderPage('/automation/api-platform/api-collections?apiCollectionId=5');

        expect(screen.queryByText('Internal API')).not.toBeInTheDocument();
    });

    it('shows the getting started empty state when there are no API collections', () => {
        hoisted.apiCollections = [];

        renderPage();

        expect(screen.getByText('Create your first API collection')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Create API Collection'})).toBeInTheDocument();
        expect(screen.queryByText('API collections title')).not.toBeInTheDocument();
    });

    it('shows the empty filter result when a filter matches no API collection', () => {
        hoisted.apiCollections = undefined;

        renderPage('/automation/api-platform/api-collections?tagId=3');

        expect(screen.getByText('API collections title')).toBeInTheDocument();
        expect(screen.queryByText('Create your first API collection')).not.toBeInTheDocument();
    });
});
