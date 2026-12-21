import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen} from '@testing-library/react';
import {ComponentProps} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {describe, expect, it, vi} from 'vitest';

import ProjectDataSyncsList from '../components/ProjectDataSyncsList';

vi.mock('@/pages/automation/data-syncs/components/DataSyncsLeftSidebarDropdownMenu', () => ({
    default: ({current, dataSync}: {current: boolean; dataSync: {title: string}}) => (
        <button aria-label={`${dataSync.title} menu`} data-current={current} />
    ),
}));

const mockDataSyncs = [
    {
        description: null,
        id: '1',
        lastModifiedDate: '2024-01-15T10:00:00',
        projectId: '7',
        title: 'Contacts Sync',
    },
    {
        description: null,
        id: '2',
        lastModifiedDate: '2024-01-16T10:00:00',
        projectId: '8',
        title: 'Other Project Sync',
    },
];

vi.mock('@/pages/automation/data-syncs/hooks/useDataSyncs', () => ({
    default: () => ({
        dataSyncs: mockDataSyncs,
        dataSyncsError: undefined,
        dataSyncsIsLoading: false,
    }),
}));

const calculateTimeDifference = vi.fn().mockReturnValue('3 days ago');

const renderList = (props: Partial<ComponentProps<typeof ProjectDataSyncsList>> = {}) =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <ProjectDataSyncsList
                    calculateTimeDifference={calculateTimeDifference}
                    emptyMessage="No data syncs yet."
                    projectId={0}
                    {...props}
                />
            </TooltipProvider>
        </MemoryRouter>
    );

describe('ProjectDataSyncsList', () => {
    it('lists only the data syncs of the given project, linking to the project-scoped route', () => {
        renderList({projectId: 7});

        expect(screen.getByRole('link', {name: /Contacts Sync/})).toHaveAttribute(
            'href',
            '/automation/projects/7/data-syncs/1'
        );
        expect(screen.queryByText('Other Project Sync')).not.toBeInTheDocument();
    });

    it('shows data syncs of every project when projectId is 0 (all projects)', () => {
        renderList({projectId: 0});

        expect(screen.getByText('Contacts Sync')).toBeInTheDocument();
        expect(screen.getByText('Other Project Sync')).toBeInTheDocument();
    });

    it('shows the empty message instead of a list when the project has no data syncs', () => {
        renderList({emptyMessage: 'No data syncs in this project.', projectId: 99});

        expect(screen.getByText('No data syncs in this project.')).toBeInTheDocument();
        expect(screen.queryByRole('list')).not.toBeInTheDocument();
    });

    it('gives each row an Edit/Delete menu that knows whether it is the currently open data sync', () => {
        renderList({currentDataSyncId: '1', projectId: 0});

        expect(screen.getByRole('button', {name: 'Contacts Sync menu'})).toHaveAttribute('data-current', 'true');
        expect(screen.getByRole('button', {name: 'Other Project Sync menu'})).toHaveAttribute('data-current', 'false');
    });

    it('renders no component icons on the row', () => {
        renderList({projectId: 7});

        expect(screen.queryByLabelText('Workflow component icon')).not.toBeInTheDocument();
    });

    it("renders the Modified date from the data sync's lastModifiedDate using the shared date formatting", () => {
        renderList({projectId: 7});

        expect(calculateTimeDifference).toHaveBeenCalledWith('2024-01-15T10:00:00');
        expect(screen.getByText('Modified')).toBeInTheDocument();
        expect(screen.getByText('3 days ago')).toBeInTheDocument();
    });
});
