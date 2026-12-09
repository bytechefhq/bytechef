import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpAutomationProjectConfigurationListItem from '../McpAutomationProjectConfigurationListItem';
import {McpAutomationProjectConfigurationItemType} from '../hooks/useMcpAutomationProjectConfigurationList';

const hoisted = vi.hoisted(() => ({
    automationProjectVersions: [] as {status: string; version: number}[],
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAutomationProjectVersionsQuery: () => ({
        data: {automationProjectVersions: hoisted.automationProjectVersions},
    }),
}));

vi.mock('../McpAutomationProjectConfigurationListItemDropdownMenu', () => ({default: () => null}));

const item = {
    automationProjectConfigurationEnabled: true,
    automationProjectConfigurationId: '100',
    automationProjectConfigurationName: 'Production config',
    id: 'm1',
    mcpServerId: 's1',
    projectId: '10',
    projectName: 'Onboarding',
    projectVersion: 2,
    workflows: [
        {available: true, enabled: true, id: 'w1', label: 'Workflow One', parameters: null, workflowUuid: 'uuid-1'},
        {available: false, enabled: true, id: 'w2', label: 'Workflow Two', parameters: null, workflowUuid: 'uuid-2'},
    ],
} as McpAutomationProjectConfigurationItemType;

const renderListItem = () =>
    render(
        <TooltipProvider>
            <McpAutomationProjectConfigurationListItem mcpAutomationProjectConfiguration={item} />
        </TooltipProvider>
    );

describe('McpAutomationProjectConfigurationListItem', () => {
    beforeEach(() => {
        hoisted.automationProjectVersions = [];
    });

    it('shows the project version with an upper-case V', () => {
        renderListItem();

        expect(screen.getByText('V2')).toBeInTheDocument();
        expect(screen.queryByText('Newer version available')).not.toBeInTheDocument();
    });

    it('shows that a newer version is available when a later version is published', () => {
        hoisted.automationProjectVersions = [
            {status: 'PUBLISHED', version: 2},
            {status: 'PUBLISHED', version: 3},
        ];

        renderListItem();

        expect(screen.getByText('Newer version available')).toBeInTheDocument();
    });

    it('does not show a newer version for a later draft', () => {
        hoisted.automationProjectVersions = [
            {status: 'PUBLISHED', version: 2},
            {status: 'DRAFT', version: 3},
        ];

        renderListItem();

        expect(screen.queryByText('Newer version available')).not.toBeInTheDocument();
    });

    it('listItemMarksUnavailableWorkflow', async () => {
        render(
            <TooltipProvider>
                <McpAutomationProjectConfigurationListItem mcpAutomationProjectConfiguration={item} />
            </TooltipProvider>
        );

        expect(screen.getByText('Onboarding')).toBeInTheDocument();
        expect(screen.getByText('Production config')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Expand automation'}));

        expect(screen.getByText('Workflow One')).toBeInTheDocument();
        expect(screen.getAllByText('Not available')).toHaveLength(1);
        expect(screen.getByText('Workflow Two').closest('[data-available]')).toHaveAttribute('data-available', 'false');
    });
});
