import {render, screen, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApiClients from '../ApiClients';

const hoisted = vi.hoisted(() => ({
    apiClientsState: {data: [] as unknown[], error: null as unknown, isLoading: false},
}));

vi.mock('@/ee/shared/queries/platform/apiClients.queries', () => ({
    useGetApiClientsQuery: () => hoisted.apiClientsState,
}));

vi.mock('@/ee/shared/mutations/automation/apiCollectionTags.queries', () => ({
    useGetApiCollectionTagsQuery: () => ({data: [], isLoading: false}),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({data: [], isLoading: false}),
}));

vi.mock('@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarNav', () => ({default: () => null}));
vi.mock('@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarHeader', () => ({default: () => null}));
vi.mock('@/ee/pages/automation/api-platform/api-clients/components/ApiClientDialog', () => ({default: () => null}));
vi.mock('@/ee/pages/automation/api-platform/api-clients/components/ApiClientTable', () => ({
    default: () => <div>API client table</div>,
}));

const renderPage = () =>
    render(
        <MemoryRouter>
            <ApiClients />
        </MemoryRouter>
    );

describe('ApiClients', () => {
    beforeEach(() => {
        windowResizeObserver();

        hoisted.apiClientsState = {data: [], error: null, isLoading: false};
    });

    it('shows the first-run card with a docs link when there are no API clients', () => {
        renderPage();

        expect(screen.getByText('Create your first API client')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Create API Client'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How the API Platform works/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/automation/deploy/api-platform'
        );
    });

    it('lists the API clients when there are some', () => {
        hoisted.apiClientsState = {data: [{id: 1, name: 'Billing app'}], error: null, isLoading: false};

        renderPage();

        expect(screen.getByText('API client table')).toBeInTheDocument();
        expect(screen.queryByText('Create your first API client')).not.toBeInTheDocument();
    });
});
