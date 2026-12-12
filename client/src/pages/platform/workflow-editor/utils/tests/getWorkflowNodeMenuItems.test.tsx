import {NodeDataType} from '@/shared/types';
import {afterEach, describe, expect, it, vi} from 'vitest';

import {getWorkflowNodeMenuItems} from '../getWorkflowNodeMenuItems';

const getTriggerMenuItems = (
    showDeleteAction: boolean,
    onDelete = vi.fn(),
    {
        disabled = false,
        onToggleDisabled = vi.fn(),
        showDisableAction = false,
        showShortcuts = false,
    }: {
        disabled?: boolean;
        onToggleDisabled?: () => void;
        showDisableAction?: boolean;
        showShortcuts?: boolean;
    } = {}
) =>
    getWorkflowNodeMenuItems({
        canPaste: false,
        copiedNode: undefined,
        data: {disabled, name: 'trigger_1', trigger: true} as NodeDataType,
        hasSavedPosition: false,
        onDelete,
        onRename: vi.fn(),
        onResetPosition: vi.fn(),
        onSwitch: vi.fn(),
        onToggleDisabled,
        showCopyAction: false,
        showCutAction: false,
        showDeleteAction,
        showDisableAction,
        showInfoAction: false,
        showRenameAction: true,
        showReplaceAction: true,
        showShortcuts,
    });

const getTaskMenuShortcuts = (showShortcuts: boolean, disabled = false) => {
    const menuItems = getWorkflowNodeMenuItems({
        canPaste: true,
        copiedNode: {componentName: 'slack', name: 'slack_1', workflowNodeName: 'slack_1'},
        data: {componentName: 'httpClient', disabled, name: 'httpClient_1', workflowNodeName: 'httpClient_1'},
        hasSavedPosition: true,
        onCopy: vi.fn(),
        onCut: vi.fn(),
        onDelete: vi.fn(),
        onInfo: vi.fn(),
        onPaste: vi.fn(),
        onRename: vi.fn(),
        onResetPosition: vi.fn(),
        onSwitch: vi.fn(),
        onToggleDisabled: vi.fn(),
        showCopyAction: true,
        showCutAction: true,
        showDeleteAction: true,
        showDisableAction: true,
        showInfoAction: true,
        showRenameAction: true,
        showReplaceAction: true,
        showShortcuts,
    });

    return Object.fromEntries(
        menuItems.flatMap((menuItem) => (menuItem.type === 'item' ? [[menuItem.key, menuItem.shortcut]] : []))
    );
};

describe('getWorkflowNodeMenuItems for a trigger', () => {
    it('offers Delete after a separator when the workflow has another trigger', () => {
        const onDelete = vi.fn();

        const menuItems = getTriggerMenuItems(true, onDelete);

        expect(menuItems.slice(-2).map((menuItem) => menuItem.key)).toEqual(['separator-delete', 'delete']);

        const deleteItem = menuItems.at(-1);

        if (deleteItem?.type !== 'item') {
            throw new Error('expected the last menu entry to be the Delete item');
        }

        expect(deleteItem.variant).toBe('destructive');

        deleteItem.onSelect();

        expect(onDelete).toHaveBeenCalledOnce();
    });

    it('does not offer Delete for the only trigger', () => {
        const menuItemKeys = getTriggerMenuItems(false).map((menuItem) => menuItem.key);

        expect(menuItemKeys).not.toContain('delete');
        expect(menuItemKeys).not.toContain('separator-delete');
    });

    it('offers Disable for a trigger when the disable action is shown', () => {
        const onToggleDisabled = vi.fn();

        const menuItems = getTriggerMenuItems(true, vi.fn(), {onToggleDisabled, showDisableAction: true});

        const toggleItem = menuItems.find((menuItem) => menuItem.key === 'toggle-disabled');

        if (toggleItem?.type !== 'item') {
            throw new Error('expected a Disable item');
        }

        expect(toggleItem.label).toBe('Disable');

        toggleItem.onSelect();

        expect(onToggleDisabled).toHaveBeenCalledOnce();
    });

    it('offers Enable for a disabled trigger', () => {
        const menuItems = getTriggerMenuItems(false, vi.fn(), {disabled: true, showDisableAction: true});

        const toggleItem = menuItems.find((menuItem) => menuItem.key === 'toggle-disabled');

        expect(toggleItem?.type === 'item' && toggleItem.label).toBe('Enable');
    });

    it('does not offer Disable for a trigger when the disable action is hidden', () => {
        const menuItemKeys = getTriggerMenuItems(false).map((menuItem) => menuItem.key);

        expect(menuItemKeys).not.toContain('toggle-disabled');
    });
});

describe('getWorkflowNodeMenuItems shortcuts', () => {
    afterEach(() => {
        vi.restoreAllMocks();
    });

    it.each([false, true])('gives the shortcut actions of a task their key (disabled: %s)', (disabled) => {
        expect(getTaskMenuShortcuts(true, disabled)).toEqual({
            copy: 'Ctrl+C',
            cut: 'Ctrl+X',
            delete: 'Delete',
            info: undefined,
            paste: 'Ctrl+V',
            rename: undefined,
            replace: undefined,
            'reset-position': undefined,
            'toggle-disabled': 'D',
        });
    });

    it('writes the keys the Mac way on macOS', () => {
        vi.spyOn(window.navigator, 'platform', 'get').mockReturnValue('MacIntel');

        expect(getTaskMenuShortcuts(true)).toMatchObject({
            copy: '⌘ C',
            cut: '⌘ X',
            delete: '⌫',
            paste: '⌘ V',
            'toggle-disabled': 'D',
        });
    });

    it('gives no item a key when shortcuts are not shown', () => {
        const shortcuts = Object.values(getTaskMenuShortcuts(false));

        expect(shortcuts).toHaveLength(9);
        expect(shortcuts.every((shortcut) => shortcut === undefined)).toBe(true);
    });

    it('gives Disable and Delete of a trigger their key', () => {
        const menuItems = getTriggerMenuItems(true, vi.fn(), {showDisableAction: true, showShortcuts: true});

        const shortcuts = menuItems.flatMap((menuItem) =>
            menuItem.type === 'item' ? [[menuItem.key, menuItem.shortcut]] : []
        );

        expect(shortcuts).toEqual([
            ['replace', undefined],
            ['rename', undefined],
            ['toggle-disabled', 'D'],
            ['delete', 'Delete'],
        ]);
    });
});
