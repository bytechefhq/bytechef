import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {COMMAND_SHORTCUTS} from '@/shared/command-bar/commandShortcuts';
import {type CommandType} from '@/shared/command-bar/types';
import {useRegisterCommands} from '@/shared/command-bar/useRegisterCommands';
import {FocusIcon, RedoIcon, StickyNoteIcon, UndoIcon, ZoomInIcon, ZoomOutIcon} from 'lucide-react';
import {useMemo, useRef} from 'react';

const GROUP = 'Workflow Editor';

export interface UseRegisterWorkflowCanvasCommandsProps {
    canRedo: boolean;
    canUndo: boolean;
    enableUndoRedo: boolean;
    enabled: boolean;
    onAddNote?: () => void;
    onFitView: () => void;
    onRedo: () => void;
    onUndo: () => void;
    onZoomIn: () => void;
    onZoomOut: () => void;
}

export function useRegisterWorkflowCanvasCommands(props: UseRegisterWorkflowCanvasCommandsProps): void {
    const {canRedo, canUndo, enableUndoRedo, enabled, onAddNote} = props;

    const propsRef = useRef(props);

    const isBorrowedByReadOnlyCanvas = useWorkflowDataStore((state) => state.isBorrowedByReadOnlyCanvas);
    const clusterElementsCanvasOpen = useWorkflowEditorStore((state) => state.clusterElementsCanvasOpen);

    propsRef.current = props;

    const canAddNote = !!onAddNote;

    const commands = useMemo<CommandType[]>(() => {
        if (!enabled || clusterElementsCanvasOpen || isBorrowedByReadOnlyCanvas) {
            return [];
        }

        const canvasCommands: CommandType[] = [
            {
                actions: [{run: () => propsRef.current.onZoomIn(), type: 'callback'}],
                group: GROUP,
                icon: ZoomInIcon,
                id: 'workflowEditor.zoomIn',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.zoomIn'],
                title: 'Zoom in',
            },
            {
                actions: [{run: () => propsRef.current.onZoomOut(), type: 'callback'}],
                group: GROUP,
                icon: ZoomOutIcon,
                id: 'workflowEditor.zoomOut',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.zoomOut'],
                title: 'Zoom out',
            },
            {
                actions: [{run: () => propsRef.current.onFitView(), type: 'callback'}],
                group: GROUP,
                icon: FocusIcon,
                id: 'workflowEditor.fitView',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.fitView'],
                title: 'Fit to screen',
            },
        ];

        if (canAddNote) {
            canvasCommands.push({
                actions: [{run: () => propsRef.current.onAddNote?.(), type: 'callback'}],
                group: GROUP,
                icon: StickyNoteIcon,
                id: 'workflowEditor.addNote',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.addNote'],
                title: 'Add note',
            });
        }

        if (enableUndoRedo && canUndo) {
            canvasCommands.push({
                actions: [{run: () => propsRef.current.onUndo(), type: 'callback'}],
                group: GROUP,
                icon: UndoIcon,
                id: 'workflowEditor.undo',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.undo'],
                title: 'Undo',
            });
        }

        if (enableUndoRedo && canRedo) {
            canvasCommands.push({
                actions: [{run: () => propsRef.current.onRedo(), type: 'callback'}],
                group: GROUP,
                icon: RedoIcon,
                id: 'workflowEditor.redo',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.redo'],
                title: 'Redo',
            });
        }

        return canvasCommands;
    }, [canAddNote, canRedo, canUndo, clusterElementsCanvasOpen, enableUndoRedo, enabled, isBorrowedByReadOnlyCanvas]);

    useRegisterCommands(commands);
}
