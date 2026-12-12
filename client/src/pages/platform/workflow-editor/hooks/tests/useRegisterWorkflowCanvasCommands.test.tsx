import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {
    type UseRegisterWorkflowCanvasCommandsProps,
    useRegisterWorkflowCanvasCommands,
} from '@/pages/platform/workflow-editor/hooks/useRegisterWorkflowCanvasCommands';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {COMMAND_SHORTCUTS, type CommandShortcutIdType} from '@/shared/command-bar/commandShortcuts';
import {type CommandContextI, type CommandType} from '@/shared/command-bar/types';
import {collectCommands, useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {act, renderHook} from '@testing-library/react';
import {RedoIcon, UndoIcon} from 'lucide-react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const context: CommandContextI = {
    edition: EditionType.EE,
    isFeatureEnabled: () => true,
    knowledgeBaseEnabled: true,
    pathname: '/automation/projects/1/project-workflows/2',
    platformMode: PlatformType.AUTOMATION,
};

const BASE_COMMAND_IDS = [
    'workflowEditor.addNote',
    'workflowEditor.fitView',
    'workflowEditor.zoomIn',
    'workflowEditor.zoomOut',
];

function createProps(
    overrides: Partial<UseRegisterWorkflowCanvasCommandsProps> = {}
): UseRegisterWorkflowCanvasCommandsProps {
    return {
        canRedo: false,
        canUndo: false,
        enableUndoRedo: false,
        enabled: true,
        onAddNote: vi.fn(),
        onFitView: vi.fn(),
        onRedo: vi.fn(),
        onUndo: vi.fn(),
        onZoomIn: vi.fn(),
        onZoomOut: vi.fn(),
        ...overrides,
    };
}

function getCommands(): CommandType[] {
    return collectCommands(useCommandSourceRegistry.getState().sources, context);
}

function getCommandIds(): string[] {
    return getCommands()
        .map((command) => command.id)
        .sort();
}

function getCommand(id: string): CommandType {
    const command = getCommands().find((registeredCommand) => registeredCommand.id === id);

    if (!command) {
        throw new Error(`Command "${id}" is not available.`);
    }

    return command;
}

function runCommand(id: string): void {
    const action = getCommand(id).actions?.[0];

    if (action?.type !== 'callback') {
        throw new Error(`Command "${id}" has no callback action.`);
    }

    void action.run({} as never);
}

describe('useRegisterWorkflowCanvasCommands', () => {
    beforeEach(() => {
        useCommandSourceRegistry.getState().reset();

        useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: false});
        useWorkflowEditorStore.setState({clusterElementsCanvasOpen: false});
    });

    it('registers the canvas commands with their titles and shortcuts while mounted', () => {
        const {unmount} = renderHook(() => useRegisterWorkflowCanvasCommands(createProps()));

        const commands = getCommands();

        expect(getCommandIds()).toEqual(BASE_COMMAND_IDS);
        expect(commands.every((command) => command.group === 'Workflow Editor')).toBe(true);
        expect(Object.fromEntries(commands.map((command) => [command.id, command.title]))).toEqual({
            'workflowEditor.addNote': 'Add note',
            'workflowEditor.fitView': 'Fit to screen',
            'workflowEditor.zoomIn': 'Zoom in',
            'workflowEditor.zoomOut': 'Zoom out',
        });

        for (const command of commands) {
            expect(command).toHaveProperty('shortcut', COMMAND_SHORTCUTS[command.id as CommandShortcutIdType]);
        }

        unmount();

        expect(getCommands()).toEqual([]);
    });

    it('registers nothing when the editor did not opt in', () => {
        renderHook(() =>
            useRegisterWorkflowCanvasCommands(
                createProps({canRedo: true, canUndo: true, enableUndoRedo: true, enabled: false})
            )
        );

        expect(getCommands()).toEqual([]);
    });

    it('offers no add note command without the toolbar button', () => {
        renderHook(() => useRegisterWorkflowCanvasCommands(createProps({onAddNote: undefined})));

        expect(getCommandIds()).toEqual(['workflowEditor.fitView', 'workflowEditor.zoomIn', 'workflowEditor.zoomOut']);
    });

    it('offers undo and redo only where they are enabled and possible', () => {
        const {rerender} = renderHook((props) => useRegisterWorkflowCanvasCommands(props), {
            initialProps: createProps({canRedo: true, canUndo: true}),
        });

        expect(getCommandIds()).toEqual(BASE_COMMAND_IDS);

        rerender(createProps({enableUndoRedo: true}));

        expect(getCommandIds()).toEqual(BASE_COMMAND_IDS);

        rerender(createProps({canUndo: true, enableUndoRedo: true}));

        expect(getCommandIds()).toEqual([...BASE_COMMAND_IDS, 'workflowEditor.undo'].sort());
        expect(getCommand('workflowEditor.undo')).toMatchObject({
            icon: UndoIcon,
            shortcut: COMMAND_SHORTCUTS['workflowEditor.undo'],
            title: 'Undo',
        });

        rerender(createProps({canRedo: true, enableUndoRedo: true}));

        expect(getCommandIds()).toEqual([...BASE_COMMAND_IDS, 'workflowEditor.redo'].sort());
        expect(getCommand('workflowEditor.redo')).toMatchObject({
            icon: RedoIcon,
            shortcut: COMMAND_SHORTCUTS['workflowEditor.redo'],
            title: 'Redo',
        });
    });

    it('offers nothing while the cluster elements dialog covers the canvas', () => {
        renderHook(() =>
            useRegisterWorkflowCanvasCommands(createProps({canRedo: true, canUndo: true, enableUndoRedo: true}))
        );

        expect(getCommands()).toHaveLength(6);

        act(() => useWorkflowEditorStore.getState().setClusterElementsCanvasOpen(true));

        expect(getCommands()).toEqual([]);

        act(() => useWorkflowEditorStore.getState().setClusterElementsCanvasOpen(false));

        expect(getCommands()).toHaveLength(6);
    });

    it('offers nothing while a read-only sheet borrows the canvas', () => {
        renderHook(() =>
            useRegisterWorkflowCanvasCommands(createProps({canRedo: true, canUndo: true, enableUndoRedo: true}))
        );

        expect(getCommands()).toHaveLength(6);

        act(() => useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: true}));

        expect(getCommands()).toEqual([]);

        act(() => useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: false}));

        expect(getCommands()).toHaveLength(6);
    });

    it.each([
        ['workflowEditor.addNote', 'onAddNote'],
        ['workflowEditor.fitView', 'onFitView'],
        ['workflowEditor.redo', 'onRedo'],
        ['workflowEditor.undo', 'onUndo'],
        ['workflowEditor.zoomIn', 'onZoomIn'],
        ['workflowEditor.zoomOut', 'onZoomOut'],
    ] as const)('runs the toolbar handler for %s', (commandId, handlerName) => {
        const props = createProps({canRedo: true, canUndo: true, enableUndoRedo: true});

        renderHook(() => useRegisterWorkflowCanvasCommands(props));

        runCommand(commandId);

        const handlers = [
            props.onAddNote,
            props.onFitView,
            props.onRedo,
            props.onUndo,
            props.onZoomIn,
            props.onZoomOut,
        ];

        for (const handler of handlers) {
            expect(handler).toHaveBeenCalledTimes(handler === props[handlerName] ? 1 : 0);
        }
    });

    it('runs the latest handler without registering again when only the handlers change', () => {
        const {rerender} = renderHook((props) => useRegisterWorkflowCanvasCommands(props), {
            initialProps: createProps(),
        });

        const {sources} = useCommandSourceRegistry.getState();

        const nextProps = createProps();

        rerender(nextProps);

        expect(useCommandSourceRegistry.getState().sources).toBe(sources);

        runCommand('workflowEditor.zoomIn');

        expect(nextProps.onZoomIn).toHaveBeenCalledTimes(1);
    });
});
