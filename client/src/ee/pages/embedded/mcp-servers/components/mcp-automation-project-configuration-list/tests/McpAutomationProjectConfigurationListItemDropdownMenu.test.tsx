import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpAutomationProjectConfigurationListItemDropdownMenu from '../McpAutomationProjectConfigurationListItemDropdownMenu';
import {McpAutomationProjectConfigurationItemType} from '../hooks/useMcpAutomationProjectConfigurationList';

const hoisted = vi.hoisted(() => ({
    canEditMcpServer: true,
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', () => ({
    useHasEmbeddedScope: (scope: string) => scope === 'MCP_EDIT' && hoisted.canEditMcpServer,
}));

const renderMenu = () =>
    render(
        <McpAutomationProjectConfigurationListItemDropdownMenu
            mcpAutomationProjectConfiguration={{id: 'm1'} as McpAutomationProjectConfigurationItemType}
            onEditWorkflowsClick={vi.fn()}
        />
    );

describe('McpAutomationProjectConfigurationListItemDropdownMenu', () => {
    beforeEach(() => {
        hoisted.canEditMcpServer = true;
    });

    it('offersEditAndDeleteToAnEditor', async () => {
        renderMenu();

        await userEvent.click(screen.getByRole('button'));

        expect(await screen.findByText('Edit Workflows')).toBeInTheDocument();
        expect(screen.getByText('Delete')).toBeInTheDocument();
    });

    it('isHiddenFromAViewer', () => {
        hoisted.canEditMcpServer = false;

        renderMenu();

        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });
});
