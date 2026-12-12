import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {type CommandContextI} from '@/shared/command-bar/types';
import {collectCommands, useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {featureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {type NodeDataType} from '@/shared/types';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import {type ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowEditorLayout from '../WorkflowEditorLayout';
import {WorkflowEditorProvider, type WorkflowEditorStateI} from '../providers/workflowEditorProvider';
import useWorkflowDataStore from '../stores/useWorkflowDataStore';
import useWorkflowEditorStore from '../stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '../stores/useWorkflowNodeDetailsPanelStore';

vi.mock('@xyflow/react', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@xyflow/react')>()),
    Background: () => null,
    ReactFlow: ({children}: {children: ReactNode}) => <div data-testid="canvas">{children}</div>,
}));

vi.mock('@/pages/platform/workflow-editor/hooks/useWorkflowLayout', () => ({
    useWorkflowLayout: () => ({componentDefinitions: [], taskDispatcherDefinitions: []}),
}));

vi.mock('@/pages/platform/workflow-editor/hooks/useWorkflowEditorCanvas', () => ({
    default: () => ({handleAddStickyNote: vi.fn(), handleTransitionDeleteKeyDown: vi.fn()}),
}));

vi.mock('@/pages/platform/workflow-editor/hooks/useWorkflowEditorLayout', () => ({default: () => ({})}));
vi.mock('@/pages/platform/workflow-editor/hooks/useWorkflowIssues', () => ({default: () => []}));
vi.mock('@/pages/platform/workflow-editor/hooks/useWorkflowIssuesSweep', () => ({default: () => undefined}));
vi.mock('@/pages/platform/workflow-editor/hooks/useWorkflowIssuesValidation', () => ({default: () => undefined}));
vi.mock('@/pages/platform/workflow-editor/hooks/useDelayedUnmount', () => ({
    default: () => ({mounted: false, visible: false}),
}));
vi.mock('@/pages/platform/workflow-editor/components/ClusterElementsCanvasDialog', () => ({default: () => null}));
vi.mock('@/pages/platform/workflow-editor/components/WorkflowIssuesNote', () => ({default: () => null}));
vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodeDetailsPanel', () => ({default: () => null}));
vi.mock('@/pages/platform/workflow-editor/components/WorkflowRightSidebar', () => ({default: () => null}));
vi.mock('@/pages/platform/workflow-editor/components/SubflowBanner', () => ({default: () => null}));
vi.mock('@/pages/platform/workflow-editor/components/workflow-test-chat/WorkflowTestChatPanel', () => ({
    default: () => null,
}));
vi.mock('@/pages/platform/workflow-editor/components/properties/graph/GraphTransitionEditorLayer', () => ({
    default: () => null,
}));
vi.mock('@/pages/platform/workflow-editor/edges/GraphConnectionLine', () => ({default: () => null}));

const context: CommandContextI = {
    edition: EditionType.EE,
    isFeatureEnabled: () => true,
    knowledgeBaseEnabled: true,
    pathname: '/automation/projects/1/project-workflows/2',
    platformMode: PlatformType.AUTOMATION,
};

const TASK_DATA: NodeDataType = {
    componentName: 'slack',
    label: 'Slack',
    name: 'slack_1',
    workflowNodeName: 'slack_1',
};

const editorState = {
    cancelWorkflowQueries: vi.fn(),
    invalidateWorkflowQueries: vi.fn(),
    updateWorkflowMutation: {mutate: vi.fn()},
} as unknown as WorkflowEditorStateI;

async function renderLayout(registerCommands?: boolean): Promise<void> {
    render(
        <MemoryRouter>
            <QueryClientProvider client={new QueryClient()}>
                <TooltipProvider>
                    <WorkflowEditorProvider value={editorState}>
                        <WorkflowEditorLayout
                            registerCommands={registerCommands}
                            runDisabled={false}
                            showWorkflowInputs={false}
                        />
                    </WorkflowEditorProvider>
                </TooltipProvider>
            </QueryClientProvider>
        </MemoryRouter>
    );

    await screen.findByTestId('canvas');
}

function getCommandIds(): string[] {
    return collectCommands(useCommandSourceRegistry.getState().sources, context)
        .map((command) => command.id)
        .sort();
}

describe('WorkflowEditorLayout command registration', () => {
    beforeEach(() => {
        useCommandSourceRegistry.getState().reset();

        featureFlagsStore.setState({featureFlags: {'ff-2396': true}, loadingFlags: {}});

        useWorkflowDataStore.setState({
            edges: [],
            nodes: [{data: TASK_DATA, id: 'slack_1', position: {x: 0, y: 0}}],
            workflow: {id: 'workflow-1', nodeNames: []},
        });
        useWorkflowEditorStore.setState({clusterElementsCanvasOpen: false, nodeShortcutsEnabled: false});
        useWorkflowNodeDetailsPanelStore.setState({currentNode: TASK_DATA, workflowNodeDetailsPanelOpen: true});
    });

    it('registers the canvas and node commands of an editor that opted in', async () => {
        await renderLayout(true);

        expect(getCommandIds()).toEqual([
            'workflowEditor.addNote',
            'workflowEditor.fitView',
            'workflowEditor.node.copy',
            'workflowEditor.node.cut',
            'workflowEditor.node.delete',
            'workflowEditor.node.toggleDisabled',
            'workflowEditor.zoomIn',
            'workflowEditor.zoomOut',
        ]);
        expect(useWorkflowEditorStore.getState().nodeShortcutsEnabled).toBe(true);
    });

    it('registers no canvas or node commands without the opt-in', async () => {
        await renderLayout();

        expect(getCommandIds()).toEqual([]);
        expect(useWorkflowEditorStore.getState().nodeShortcutsEnabled).toBe(false);
    });
});
