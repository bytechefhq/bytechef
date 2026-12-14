import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {Workspace} from '@/shared/middleware/automation/configuration';
import {render, screen, userEvent, waitFor, windowResizeObserver, within} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import Workspaces2 from '../Workspaces2';

const hoisted = vi.hoisted(() => ({
    deleteWorkspaceMutate: vi.fn(),
    openWorkspaceProjects: vi.fn(),
    workspacesQueryState: {data: [] as Workspace[], error: null as unknown, isLoading: false},
}));

vi.mock('@/ee/shared/queries/automation/workspaces.queries', () => ({
    useGetWorkspacesQuery: () => hoisted.workspacesQueryState,
}));

vi.mock('@/ee/pages/settings/automation/workspaces/hooks/useOpenWorkspaceProjects', () => ({
    default: () => hoisted.openWorkspaceProjects,
}));

vi.mock('@/ee/shared/mutations/automation/workspaces.mutations', () => ({
    useCreateWorkspaceMutation: () => ({mutate: vi.fn()}),
    useDeleteWorkspaceMutation: () => ({isPending: false, mutate: hoisted.deleteWorkspaceMutate}),
    useUpdateWorkspaceMutation: () => ({mutate: vi.fn()}),
}));

vi.mock('@/shared/stores/useAuthenticationStore', () => ({
    useAuthenticationStore: vi.fn((selector: (state: {account: {id: number}}) => unknown) =>
        selector({account: {id: 1}})
    ),
}));

const WORKSPACES: Workspace[] = [
    {createdDate: new Date('2026-12-10T10:00:00Z'), description: 'Sales automations', id: 5, name: 'Sales'},
    {createdDate: new Date('2026-12-01T10:00:00Z'), id: 1, name: 'Default'},
];

const renderPage = () =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <Workspaces2 />
            </MemoryRouter>
        </TooltipProvider>
    );

const getWorkspaceNames = () =>
    within(screen.getByRole('list', {name: 'Workspaces'}))
        .getAllByRole('listitem')
        .map((listItem) => listItem.querySelector('button')?.textContent);

describe('Workspaces2', () => {
    beforeEach(() => {
        windowResizeObserver();

        hoisted.workspacesQueryState = {data: WORKSPACES, error: null, isLoading: false};

        hoisted.deleteWorkspaceMutate.mockReset();
        hoisted.openWorkspaceProjects.mockReset();

        useWorkspaceStore.setState({currentWorkspaceId: 1});
    });

    it('lists the workspaces sorted by name, marks the current one and shows a count in the title', () => {
        renderPage();

        expect(screen.getByLabelText('2 workspaces')).toBeInTheDocument();
        expect(getWorkspaceNames()).toEqual(['Default', 'Sales']);
        expect(
            within(screen.getByRole('button', {name: 'Default'}).closest('li')!).getByText('Current')
        ).toBeInTheDocument();
    });

    it('shows the workspace description in a tooltip on the name', async () => {
        renderPage();

        expect(screen.queryByText('Sales automations')).not.toBeInTheDocument();

        await userEvent.hover(screen.getByRole('button', {name: 'Sales'}));

        expect(await screen.findByRole('tooltip', {name: 'Sales automations'})).toBeInTheDocument();
    });

    it('filters the workspaces by name or description', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search workspaces'}), 'automations');

        expect(getWorkspaceNames()).toEqual(['Sales']);
    });

    it('sorts the workspaces by the created column', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Created:/}));

        expect(getWorkspaceNames()).toEqual(['Sales', 'Default']);

        await userEvent.click(screen.getByRole('button', {name: /^Created:/}));

        expect(getWorkspaceNames()).toEqual(['Default', 'Sales']);
    });

    it('opens the projects of a workspace when its name is clicked', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Sales'}));

        expect(hoisted.openWorkspaceProjects).toHaveBeenCalledWith(5);
    });

    it('deletes a workspace after confirming from the row menu', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Sales'}));

        await userEvent.click(await screen.findByRole('menuitem', {name: 'Delete'}));

        await userEvent.click(await screen.findByRole('button', {name: 'Delete'}));

        await waitFor(() => expect(hoisted.deleteWorkspaceMutate).toHaveBeenCalledWith(5));
    });

    it('shows the empty state when there are no workspaces', () => {
        hoisted.workspacesQueryState = {data: [], error: null, isLoading: false};

        renderPage();

        expect(screen.getByText('No Workspaces')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New Workspace'})).toBeInTheDocument();
    });

    it('shows a skeleton while loading', () => {
        hoisted.workspacesQueryState = {data: [], error: null, isLoading: true};

        renderPage();

        expect(screen.getByLabelText('Loading workspaces')).toBeInTheDocument();
    });
});
