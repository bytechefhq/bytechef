import {type ShortcutI} from './shortcuts';

export type CommandShortcutIdType =
    | 'workflowEditor.addNote'
    | 'workflowEditor.fitView'
    | 'workflowEditor.node.copy'
    | 'workflowEditor.node.cut'
    | 'workflowEditor.node.delete'
    | 'workflowEditor.node.paste'
    | 'workflowEditor.node.toggleDisabled'
    | 'workflowEditor.redo'
    | 'workflowEditor.runTest'
    | 'workflowEditor.undo'
    | 'workflowEditor.zoomIn'
    | 'workflowEditor.zoomOut';

export const COMMAND_SHORTCUTS: Record<CommandShortcutIdType, ShortcutI> = {
    'workflowEditor.addNote': {chords: ['shift+s']},
    'workflowEditor.fitView': {chords: ['1']},
    'workflowEditor.node.copy': {chords: ['mod+c']},
    'workflowEditor.node.cut': {chords: ['mod+x']},
    'workflowEditor.node.delete': {chords: ['delete', 'backspace']},
    'workflowEditor.node.paste': {chords: ['mod+v']},
    'workflowEditor.node.toggleDisabled': {chords: ['d']},
    'workflowEditor.redo': {chords: ['mod+shift+z', 'ctrl+y']},
    'workflowEditor.runTest': {chords: ['mod+enter']},
    'workflowEditor.undo': {chords: ['mod+z']},
    'workflowEditor.zoomIn': {chords: ['+', '=']},
    'workflowEditor.zoomOut': {chords: ['-']},
};

export const ALL_SHORTCUT_CHORDS: ReadonlySet<string> = new Set(
    Object.values(COMMAND_SHORTCUTS).flatMap((shortcut) => shortcut.chords)
);
