export interface ShortcutI {
    chords: string[];
}

interface ParsedChordI {
    ctrl: boolean;
    key: string;
    mod: boolean;
    shift: boolean;
}

const IGNORE_SHIFT_KEYS = new Set(['+', '=', '-', '1']);

const NUMPAD_CODES: Record<string, string> = {
    '+': 'NumpadAdd',
    '-': 'NumpadSubtract',
    '1': 'Numpad1',
};

const MAC_KEY_LABELS: Record<string, string> = {
    backspace: '⌫',
    delete: '⌦',
    enter: '↵',
};

const KEY_LABELS: Record<string, string> = {
    backspace: 'Backspace',
    delete: 'Delete',
    enter: 'Enter',
};

export const CANVAS_ONLY_CHORDS: ReadonlySet<string> = new Set([
    '+',
    '-',
    '1',
    '=',
    'backspace',
    'd',
    'delete',
    'mod+v',
    'mod+x',
    'shift+s',
]);

export function isMacPlatform(): boolean {
    const userAgentData = (navigator as Navigator & {userAgentData?: {platform?: string}}).userAgentData;

    return (userAgentData?.platform ?? navigator.platform ?? '').includes('Mac');
}

function parseChord(chord: string): ParsedChordI {
    if (chord === '+') {
        return {ctrl: false, key: '+', mod: false, shift: false};
    }

    const parts = chord.split('+');
    const key = parts.at(-1)!;
    const modifiers = parts.slice(0, -1);

    return {
        ctrl: modifiers.includes('ctrl'),
        key,
        mod: modifiers.includes('mod'),
        shift: modifiers.includes('shift'),
    };
}

function isChordApplicable(chord: string, isMac: boolean): boolean {
    return !(isMac && parseChord(chord).ctrl);
}

function matchesKey(event: KeyboardEvent, key: string): boolean {
    if (IGNORE_SHIFT_KEYS.has(key) || key === '=') {
        return event.key === key || event.code === NUMPAD_CODES[key];
    }

    if (key.length === 1) {
        if (/^[\x20-\x7e]$/.test(event.key)) {
            return event.key.toLowerCase() === key;
        }

        return event.code === `Key${key.toUpperCase()}`;
    }

    return event.key.toLowerCase() === key;
}

function matchesChord(event: KeyboardEvent, chord: string, isMac: boolean): boolean {
    if (!isChordApplicable(chord, isMac)) {
        return false;
    }

    const parsed = parseChord(chord);

    if (event.altKey) {
        return false;
    }

    const expectedMeta = isMac && parsed.mod;
    const expectedCtrl = parsed.ctrl || (!isMac && parsed.mod);

    if (event.metaKey !== expectedMeta || event.ctrlKey !== expectedCtrl) {
        return false;
    }

    if (!IGNORE_SHIFT_KEYS.has(parsed.key) && event.shiftKey !== parsed.shift) {
        return false;
    }

    return matchesKey(event, parsed.key);
}

export function getMatchingChord(event: KeyboardEvent, shortcut: ShortcutI, isMac: boolean): string | undefined {
    return shortcut.chords.find((chord) => matchesChord(event, chord, isMac));
}

export function matchesShortcut(event: KeyboardEvent, shortcut: ShortcutI, isMac: boolean): boolean {
    return getMatchingChord(event, shortcut, isMac) !== undefined;
}

function formatChord(chord: string, isMac: boolean): string {
    const parsed = parseChord(chord);
    const parts: string[] = [];

    if (isMac) {
        if (parsed.ctrl) {
            parts.push('⌃');
        }

        if (parsed.mod) {
            parts.push('⌘');
        }

        if (parsed.shift) {
            parts.push('⇧');
        }

        parts.push(MAC_KEY_LABELS[parsed.key] ?? parsed.key.toUpperCase());

        return parts.join(' ');
    }

    if (parsed.ctrl || parsed.mod) {
        parts.push('Ctrl');
    }

    if (parsed.shift) {
        parts.push('Shift');
    }

    parts.push(KEY_LABELS[parsed.key] ?? parsed.key.toUpperCase());

    return parts.join('+');
}

export function formatShortcut(shortcut: ShortcutI, isMac: boolean): string {
    const chord = shortcut.chords.find((candidate) => isChordApplicable(candidate, isMac));

    return chord === undefined ? '' : formatChord(chord, isMac);
}
