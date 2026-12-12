import {afterEach, describe, expect, it, vi} from 'vitest';

import {ALL_SHORTCUT_CHORDS, COMMAND_SHORTCUTS} from '../commandShortcuts';
import {formatShortcut, getMatchingChord, isMacPlatform, matchesShortcut} from '../shortcuts';

function keydown(init: KeyboardEventInit): KeyboardEvent {
    return new KeyboardEvent('keydown', init);
}

describe('isMacPlatform', () => {
    const stubPlatform = (platform: string, userAgentPlatform?: string) => {
        vi.spyOn(window.navigator, 'platform', 'get').mockReturnValue(platform);

        if (userAgentPlatform !== undefined) {
            Object.defineProperty(window.navigator, 'userAgentData', {
                configurable: true,
                value: {platform: userAgentPlatform},
            });
        }
    };

    afterEach(() => {
        Reflect.deleteProperty(window.navigator, 'userAgentData');

        vi.restoreAllMocks();
    });

    it.each([
        ['macOS', 'MacIntel', true],
        ['Windows', 'Win32', false],
        ['Linux', 'Linux x86_64', false],
        ['', 'MacIntel', true],
        ['', 'Win32', false],
    ])('reads userAgentData.platform %j with navigator.platform %j as %j', (userAgentPlatform, platform, expected) => {
        stubPlatform(platform, userAgentPlatform);

        expect(isMacPlatform()).toBe(expected);
    });

    it.each([
        ['MacIntel', true],
        ['Win32', false],
        ['Linux x86_64', false],
    ])('reads navigator.platform %j without userAgentData as %j', (platform, expected) => {
        stubPlatform(platform);

        expect(isMacPlatform()).toBe(expected);
    });
});

describe('shortcuts', () => {
    it('matches mod+enter with metaKey on macOS and ctrlKey elsewhere', () => {
        const shortcut = COMMAND_SHORTCUTS['workflowEditor.runTest'];

        expect(matchesShortcut(keydown({key: 'Enter', metaKey: true}), shortcut, true)).toBe(true);
        expect(matchesShortcut(keydown({ctrlKey: true, key: 'Enter'}), shortcut, true)).toBe(false);
        expect(matchesShortcut(keydown({ctrlKey: true, key: 'Enter'}), shortcut, false)).toBe(true);
        expect(matchesShortcut(keydown({key: 'Enter', metaKey: true}), shortcut, false)).toBe(false);
    });

    it('rejects mod+enter when an extra modifier is held', () => {
        const shortcut = COMMAND_SHORTCUTS['workflowEditor.runTest'];

        expect(matchesShortcut(keydown({altKey: true, ctrlKey: true, key: 'Enter'}), shortcut, false)).toBe(false);
    });

    it('matches d by code on a Cyrillic layout', () => {
        const shortcut = COMMAND_SHORTCUTS['workflowEditor.node.toggleDisabled'];

        expect(matchesShortcut(keydown({code: 'KeyD', key: 'в'}), shortcut, false)).toBe(true);
    });

    it('uses the labelled key on a German layout', () => {
        const event = keydown({code: 'KeyY', ctrlKey: true, key: 'z'});

        expect(matchesShortcut(event, COMMAND_SHORTCUTS['workflowEditor.undo'], false)).toBe(true);
        expect(matchesShortcut(event, COMMAND_SHORTCUTS['workflowEditor.redo'], false)).toBe(false);
    });

    it('rejects d when shift is held', () => {
        const shortcut = COMMAND_SHORTCUTS['workflowEditor.node.toggleDisabled'];

        expect(matchesShortcut(keydown({code: 'KeyD', key: 'D', shiftKey: true}), shortcut, false)).toBe(false);
    });

    it('matches + typed as shift+= on a US layout', () => {
        const shortcut = COMMAND_SHORTCUTS['workflowEditor.zoomIn'];

        expect(matchesShortcut(keydown({code: 'Equal', key: '+', shiftKey: true}), shortcut, false)).toBe(true);
        expect(getMatchingChord(keydown({code: 'Equal', key: '='}), shortcut, false)).toBe('=');
    });

    it('matches 1 typed with shift on AZERTY', () => {
        const shortcut = COMMAND_SHORTCUTS['workflowEditor.fitView'];

        expect(matchesShortcut(keydown({code: 'Digit1', key: '1', shiftKey: true}), shortcut, false)).toBe(true);
        expect(matchesShortcut(keydown({code: 'Digit1', ctrlKey: true, key: '1'}), shortcut, false)).toBe(false);
    });

    it('matches numpad add, subtract and 1', () => {
        expect(
            matchesShortcut(
                keydown({code: 'NumpadAdd', key: 'Unidentified'}),
                COMMAND_SHORTCUTS['workflowEditor.zoomIn'],
                false
            )
        ).toBe(true);
        expect(
            matchesShortcut(
                keydown({code: 'NumpadSubtract', key: 'Unidentified'}),
                COMMAND_SHORTCUTS['workflowEditor.zoomOut'],
                false
            )
        ).toBe(true);
        expect(
            matchesShortcut(keydown({code: 'Numpad1', key: 'End'}), COMMAND_SHORTCUTS['workflowEditor.fitView'], false)
        ).toBe(true);
    });

    it('matches ctrl+y only off macOS', () => {
        const shortcut = COMMAND_SHORTCUTS['workflowEditor.redo'];
        const event = keydown({ctrlKey: true, key: 'y'});

        expect(matchesShortcut(event, shortcut, false)).toBe(true);
        expect(matchesShortcut(event, shortcut, true)).toBe(false);
    });

    it('formats mod+shift+z as ⌘ ⇧ Z on macOS and Ctrl+Shift+Z elsewhere', () => {
        const shortcut = {chords: ['mod+shift+z']};

        expect(formatShortcut(shortcut, true)).toBe('⌘ ⇧ Z');
        expect(formatShortcut(shortcut, false)).toBe('Ctrl+Shift+Z');
    });

    it('formats the first applicable chord', () => {
        const shortcut = COMMAND_SHORTCUTS['workflowEditor.redo'];

        expect(formatShortcut(shortcut, false)).toBe('Ctrl+Shift+Z');
        expect(formatShortcut(COMMAND_SHORTCUTS['workflowEditor.runTest'], true)).toBe('⌘ ↵');
    });

    it('formats the delete shortcut as the Mac delete key on macOS and Delete elsewhere', () => {
        const shortcut = COMMAND_SHORTCUTS['workflowEditor.node.delete'];

        expect(formatShortcut(shortcut, true)).toBe('⌫');
        expect(formatShortcut(shortcut, false)).toBe('Delete');
    });

    it('ALL_SHORTCUT_CHORDS contains every chord in COMMAND_SHORTCUTS', () => {
        const chords = Object.values(COMMAND_SHORTCUTS).flatMap((shortcut) => shortcut.chords);

        expect(chords.length).toBeGreaterThan(0);

        for (const chord of chords) {
            expect(ALL_SHORTCUT_CHORDS.has(chord)).toBe(true);
        }
    });
});
