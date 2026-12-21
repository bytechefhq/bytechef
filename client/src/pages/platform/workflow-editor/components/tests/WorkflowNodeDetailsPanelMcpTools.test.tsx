import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import WorkflowNodeDetailsPanel from '@/pages/platform/workflow-editor/components/WorkflowNodeDetailsPanel';
import {render, resetAll, screen, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({operationName: 'mcpTools', permissionsTab: vi.fn()}));

vi.mock('@/pages/platform/workflow-editor/components/hooks/useWorkflowNodeDetailsPanel', () => ({
    default: () => ({
        activeTab: 'properties',
        currentNode: {
            clusterElementType: 'tools',
            componentName: 'mcpClient',
            name: 'mcpClient_1',
            workflowNodeName: 'mcpClient_1',
        },
        currentOperationName: hoisted.operationName,
        currentOperationProperties: [{name: 'toolFilterType', type: 'STRING'}],
        currentWorkflowNode: {name: 'mcpClient', title: 'MCP Client'},
        currentWorkflowNodeConnections: [],
        errors: [],
        getNodeVersion: () => '1',
        nodeTabs: [],
        workflow: {id: 'workflow-1'},
        workflowNodeDetailsPanelOpen: true,
        workflowTestConfigurationConnections: [{connectionId: 4}],
    }),
}));

vi.mock('@/pages/platform/workflow-editor/components/McpToolPermissionsTab', () => ({
    default: (props: {connectionId?: number}) => {
        hoisted.permissionsTab(props);

        return <div>Permissions</div>;
    },
}));

vi.mock('@/pages/platform/workflow-editor/components/properties/Properties', () => ({
    default: () => <div>Properties</div>,
}));

vi.mock('@/shared/components/copilot/hooks/useCopilotLayoutShifted', () => ({default: () => false}));

const renderPanel = () =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <WorkflowNodeDetailsPanel
                    previousComponentDefinitions={[]}
                    updateWorkflowMutation={{isPending: false, mutate: vi.fn()} as never}
                    workflowNodeOutputs={[]}
                />
            </TooltipProvider>
        </MemoryRouter>
    );

describe('the properties of an MCP server on the canvas', () => {
    beforeEach(() => {
        windowResizeObserver();

        hoisted.operationName = 'mcpTools';
        hoisted.permissionsTab.mockClear();
    });

    afterEach(() => {
        resetAll();
    });

    it('are its tool permissions, listed over the test connection', () => {
        renderPanel();

        expect(screen.getByText('Permissions')).toBeInTheDocument();
        expect(screen.queryByText('Properties')).not.toBeInTheDocument();
        expect(hoisted.permissionsTab).toHaveBeenLastCalledWith(expect.objectContaining({connectionId: 4}));
    });

    it('stay the generic fields for its other operations', () => {
        hoisted.operationName = 'callTool';

        renderPanel();

        expect(screen.getByText('Properties')).toBeInTheDocument();
        expect(screen.queryByText('Permissions')).not.toBeInTheDocument();
    });
});
