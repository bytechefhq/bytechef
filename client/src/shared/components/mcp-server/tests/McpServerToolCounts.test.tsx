import {McpServer} from '@/shared/middleware/graphql';
import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import McpServerToolCounts from '../McpServerToolCounts';

describe('McpServerToolCounts', () => {
    it('shows the total of the component, MCP server and workflow tools', () => {
        const mcpServer = {
            mcpComponents: [
                {componentName: 'gmail', mcpTools: [{id: '1'}, {id: '2'}]},
                {componentName: 'mcpClient', mcpTools: [{id: '3'}]},
            ],
        } as McpServer;

        render(<McpServerToolCounts mcpServer={mcpServer} workflowToolCount={2} />);

        expect(screen.getByText('5 tools')).toBeInTheDocument();
    });

    it('uses the singular for one tool and counts zero when nothing is selected', () => {
        const {rerender} = render(<McpServerToolCounts mcpServer={{} as McpServer} workflowToolCount={1} />);

        expect(screen.getByText('1 tool')).toBeInTheDocument();

        rerender(<McpServerToolCounts mcpServer={{} as McpServer} workflowToolCount={0} />);

        expect(screen.getByText('0 tools')).toBeInTheDocument();
    });
});
