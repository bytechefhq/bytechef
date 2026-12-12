import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import WorkflowNodeDetailsPanel from '@/pages/platform/workflow-editor/components/WorkflowNodeDetailsPanel';
import DataPillPanel from '@/pages/platform/workflow-editor/components/datapills/DataPillPanel';
import WorkflowTestChatPanel from '@/pages/platform/workflow-editor/components/workflow-test-chat/WorkflowTestChatPanel';
import useWorkflowTestChatStore from '@/pages/platform/workflow-editor/stores/useWorkflowTestChatStore';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useCommandBarWiring} from '@/shared/command-bar/useCommandBarWiring';
import {registerCommandSource, useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {type NavigationType} from '@/shared/navigation/automationNavigation';
import {type NodeDataType} from '@/shared/types';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/pages/platform/workflow-editor/components/hooks/useWorkflowNodeDetailsPanel', () => ({
    default: () => ({
        activeTab: 'properties',
        currentNode: {
            componentName: 'slack',
            label: 'Slack',
            name: 'slack_1',
            workflowNodeName: 'slack_1',
        } as NodeDataType,
        currentOperationProperties: [],
        currentWorkflowNode: {name: 'slack', title: 'Slack'},
        currentWorkflowNodeConnections: [],
        errors: [],
        getNodeVersion: () => '1',
        nodeTabs: [],
        workflow: {id: 'workflow-1'},
        workflowNodeDetailsPanelOpen: true,
    }),
}));

vi.mock('@/components/assistant-ui/thread', () => ({Thread: () => null}));

vi.mock(
    '@/pages/platform/workflow-editor/components/workflow-test-chat/runtime-providers/WorkflowTestChatRuntimeProvider',
    () => ({WorkflowTestChatRuntimeProvider: () => null})
);

vi.mock('@/pages/platform/workflow-editor/components/properties/Properties', () => ({default: () => null}));

vi.mock('@/shared/components/copilot/hooks/useCopilotLayoutShifted', () => ({default: () => false}));

const CANVAS_SURFACE = 'react-flow';

const NO_NAVIGATION: NavigationType[] = [];

const runCommand = vi.fn();

const EditorWithPanel = () => {
    useCommandBarWiring({automationNavigation: NO_NAVIGATION, embeddedNavigation: NO_NAVIGATION, enabled: true});

    return (
        <TooltipProvider>
            <div className={CANVAS_SURFACE}>Canvas</div>

            <WorkflowNodeDetailsPanel
                previousComponentDefinitions={[]}
                updateWorkflowMutation={{isPending: false, mutate: vi.fn()} as never}
                workflowNodeOutputs={[]}
            />

            <DataPillPanel previousComponentDefinitions={[]} workflowNodeOutputs={[]} />

            <WorkflowTestChatPanel />
        </TooltipProvider>
    );
};

describe('canvas keys around the node panels', () => {
    beforeEach(() => {
        windowResizeObserver();

        runCommand.mockClear();

        useCommandBarStore.getState().setOpen(false);
        useWorkflowTestChatStore.setState({workflowTestChatPanelOpen: true});
        useCommandSourceRegistry.getState().reset();

        registerCommandSource({
            getCommands: () => [
                {
                    actions: [{run: runCommand, type: 'callback'}],
                    id: 'test.canvasKeys',
                    shortcut: {chords: ['d', 'mod+x']},
                    title: 'Canvas command',
                },
            ],
            id: 'test',
        });

        render(
            <MemoryRouter>
                <EditorWithPanel />
            </MemoryRouter>
        );
    });

    afterEach(() => {
        resetAll();
    });

    it('run right after the panel opens, without a click', async () => {
        expect(document.body).toHaveFocus();

        await userEvent.keyboard('d');

        expect(runCommand).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['node details panel', '(slack_1)'],
        ['data pill panel', 'Data Pill Panel'],
        ['playground', 'Playground'],
    ])('stop after a click on an empty part of the %s until the canvas is clicked', async (_panel, text) => {
        await userEvent.click(screen.getByText(text));

        expect(document.body).toHaveFocus();

        await userEvent.keyboard('d{Control>}x{/Control}');

        expect(runCommand).not.toHaveBeenCalled();

        await userEvent.click(screen.getByText('Canvas'));

        expect(document.body).toHaveFocus();

        await userEvent.keyboard('d');

        expect(runCommand).toHaveBeenCalledTimes(1);
    });
});
