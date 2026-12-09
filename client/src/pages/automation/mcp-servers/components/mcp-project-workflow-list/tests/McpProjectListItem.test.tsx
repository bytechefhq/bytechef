import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpProjectListItem from '../McpProjectListItem';
import {McpProjectItemType} from '../hooks/useMcpProjectList';

const hoisted = vi.hoisted(() => ({
    projectVersions: [] as {status: string; version: number}[],
}));

vi.mock('@/shared/queries/automation/projectVersions.queries', () => ({
    useGetProjectVersionsQuery: () => ({data: hoisted.projectVersions}),
}));

vi.mock('../hooks/useMcpProjectListItem', () => ({
    default: () => ({
        handleOnProjectDeploymentDialogClose: vi.fn(),
        mcpWorkflowUuids: [],
        projectDeployment: undefined,
        setShowChangeProjectVersionDialog: vi.fn(),
        setShowEditWorkflowsDialog: vi.fn(),
        showChangeProjectVersionDialog: false,
        showEditWorkflowsDialog: false,
    }),
}));

vi.mock('../McpProjectListItemDropdownMenu', () => ({default: () => <div>Project actions</div>}));

vi.mock('../McpProjectWorkflowList', () => ({
    default: ({mcpProject}: {mcpProject: McpProjectItemType}) => <div>{`Workflow tools of ${mcpProject.id}`}</div>,
}));

const createMcpProject = (project: McpProjectItemType['project']) =>
    ({
        id: '3',
        lastModifiedDate: null,
        mcpProjectWorkflows: [],
        project,
        projectDeploymentId: '31',
        projectVersion: 2,
    }) as unknown as McpProjectItemType;

const renderListItem = (mcpProject: McpProjectItemType) =>
    render(
        <TooltipProvider>
            <McpProjectListItem mcpProject={mcpProject} />
        </TooltipProvider>
    );

describe('McpProjectListItem', () => {
    beforeEach(() => {
        hoisted.projectVersions = [];
    });

    it('shows the project version with an upper-case V', () => {
        renderListItem(createMcpProject({id: '5', name: 'Sales project'} as McpProjectItemType['project']));

        expect(screen.getByText('V2')).toBeInTheDocument();
        expect(screen.queryByText('Newer version available')).not.toBeInTheDocument();
    });

    it('shows that a newer version is available when a later version is published', () => {
        hoisted.projectVersions = [
            {status: 'PUBLISHED', version: 2},
            {status: 'PUBLISHED', version: 3},
        ];

        renderListItem(createMcpProject({id: '5', name: 'Sales project'} as McpProjectItemType['project']));

        expect(screen.getByText('Newer version available')).toBeInTheDocument();
    });

    it('does not show a newer version for a later draft', () => {
        hoisted.projectVersions = [
            {status: 'PUBLISHED', version: 2},
            {status: 'DRAFT', version: 3},
        ];

        renderListItem(createMcpProject({id: '5', name: 'Sales project'} as McpProjectItemType['project']));

        expect(screen.queryByText('Newer version available')).not.toBeInTheDocument();
    });

    it('offers no project link and lists its workflow tools when expanded', async () => {
        const user = userEvent.setup();

        renderListItem(createMcpProject({id: '5', name: 'Sales project'} as McpProjectItemType['project']));

        expect(screen.getByText('Sales project')).toBeInTheDocument();

        expect(screen.queryByRole('button', {name: 'Open project'})).not.toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Expand project'}));

        expect(screen.getByText('Workflow tools of 3')).toBeInTheDocument();
    });

    it('marks the project row with the folder icon instead of the workflow icon', () => {
        const {container} = renderListItem(
            createMcpProject({id: '5', name: 'Sales project'} as McpProjectItemType['project'])
        );

        expect(container.querySelector('svg.lucide-folder')).toBeInTheDocument();
        expect(container.querySelector('svg.lucide-workflow')).not.toBeInTheDocument();
    });

    it('offers no project link when the project is unknown', () => {
        renderListItem(createMcpProject(null));

        expect(screen.getByText('Project 31')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Open project'})).not.toBeInTheDocument();
    });
});
