import {render, screen} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AgentToolRow from '../AgentToolRow';

vi.mock('@/pages/automation/agents/hooks/useAgentToolMcpServer', () => ({default: () => undefined}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: () => ({data: undefined}),
}));

const renderRow = (parameters: Record<string, unknown>) =>
    render(
        <AgentToolRow
            element={{id: '1', kind: 'TOOL', parameters, position: 0} as never}
            isBusy={false}
            onConfigure={vi.fn()}
            onDelete={vi.fn()}
            onRequiresApprovalToggle={vi.fn()}
        />
    );

const mcpTool = (parameters: Record<string, unknown>) => ({
    actionName: 'mcpTools',
    componentName: 'mcpClient',
    componentVersion: 1,
    parameters,
});

describe('AgentToolRow', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    it('shows the permissions of an MCP server in place of the approval switch', () => {
        renderRow(
            mcpTool({
                readOnlyToolsPermission: 'allow',
                toolFilterType: 'permissions',
                toolPermissions: {send: 'block'},
                writeToolsPermission: 'ask',
            })
        );

        expect(screen.getByText('Read-only: Allow, Write: Ask first, 1 exception')).toBeInTheDocument();
        expect(screen.queryByRole('switch')).not.toBeInTheDocument();
    });

    it('keeps the approval switch of an older MCP server and of any other tool', () => {
        renderRow(mcpTool({toolFilterType: 'all'}));
        renderRow({actionName: 'send', componentName: 'slack', parameters: {toolFilterType: 'permissions'}});

        expect(screen.getAllByRole('switch', {name: 'Requires approval'})).toHaveLength(2);
    });
});
