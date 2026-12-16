import type {BudgetsType, TallyType} from './budgets';

type ScriptType = number | undefined;

interface ShowOptionsI {
    hasBreaks: boolean;
    hasRightToLeft: boolean;
    maximumLength: number;
    refuse: (message: string) => void;
}

export interface ShownTextI {
    edgeChanges: number;
    edgeLength: number;
    isCut: boolean;
    tallies: [tally: TallyType, amount: number][];
    text: string;
}

export const DIRECTION_BREAK = String.fromCodePoint(0x200a);
export const LINE_BREAK = String.fromCodePoint(0x200b);

const MAXIMUM_FIELD_RUN_CHANGES = 200;
const MAXIMUM_RUN_CHANGES = 25;
const MAXIMUM_RUN_LENGTH = 1000;

const REPLACEMENT_CHARACTER = String.fromCodePoint(0xfffd);

const CHARACTERS_MESSAGE = 'The app shows too much text at once, so a text was cut.';
const CHANGES_MESSAGE = 'The texts change between scripts or directions too often, so a text was cut.';
const SPECIAL_MESSAGE = 'The app shows too many rare or special characters, so some were left out.';

const DIGIT = -1;
const EMOJI = 1;
const ETHIOPIC = 2;
const GREEK_OR_CYRILLIC = 3;
const HAN = 4;
const HANGUL = 5;
const KANA = 6;
const LATIN = 7;
const PRIVATE = 8;
const RIGHT_TO_LEFT = 9;
const YI = 10;

const FIRST_COMPLEX_CHARACTER = 0x0300;
const FIRST_OTHER_SCRIPT = 100;
const SCRIPT_SIZE = 128;

const SCRIPT_RANGES: [first: number, last: number, script: ScriptType][] = [
    [0x0000, 0x0008, PRIVATE],
    [0x0009, 0x000d, undefined],
    [0x000e, 0x001f, PRIVATE],
    [0x0020, 0x002f, undefined],
    [0x0030, 0x0039, DIGIT],
    [0x003a, 0x0040, undefined],
    [0x0041, 0x005a, LATIN],
    [0x005b, 0x0060, undefined],
    [0x0061, 0x007a, LATIN],
    [0x007b, 0x007e, undefined],
    [0x007f, 0x009f, PRIVATE],
    [0x00a0, 0x00a9, undefined],
    [0x00aa, 0x00aa, LATIN],
    [0x00ab, 0x00b4, undefined],
    [0x00b5, 0x00b5, LATIN],
    [0x00b6, 0x00b9, undefined],
    [0x00ba, 0x00ba, LATIN],
    [0x00bb, 0x00bf, undefined],
    [0x00c0, 0x02ff, LATIN],
    [0x0300, 0x036f, undefined],
    [0x0370, 0x058f, GREEK_OR_CYRILLIC],
    [0x0590, 0x08ff, RIGHT_TO_LEFT],
    [0x1100, 0x11ff, HANGUL],
    [0x1200, 0x139f, ETHIOPIC],
    [0x1e00, 0x1eff, LATIN],
    [0x1f00, 0x1fff, GREEK_OR_CYRILLIC],
    [0x2000, 0x2bff, undefined],
    [0x2e80, 0x2fff, HAN],
    [0x3000, 0x3020, undefined],
    [0x3021, 0x303f, HAN],
    [0x3040, 0x30ff, KANA],
    [0x3100, 0x312f, HAN],
    [0x3130, 0x318f, HANGUL],
    [0x3190, 0x31ef, HAN],
    [0x31f0, 0x31ff, KANA],
    [0x3200, 0x9fff, HAN],
    [0xa000, 0xa4cf, YI],
    [0xa960, 0xa97f, HANGUL],
    [0xac00, 0xd7ff, HANGUL],
    [0xe000, 0xf8ff, PRIVATE],
    [0xf900, 0xfaff, HAN],
    [0xfb1d, 0xfdff, RIGHT_TO_LEFT],
    [0xfe00, 0xfe0f, undefined],
    [0xfe10, 0xfe6f, HAN],
    [0xfe70, 0xfefc, RIGHT_TO_LEFT],
    [0xff00, 0xff65, HAN],
    [0xff66, 0xff9f, KANA],
    [0xffa0, 0xffdf, HANGUL],
    [0xfff0, 0xffff, PRIVATE],
    [0x10800, 0x10fff, RIGHT_TO_LEFT],
    [0x1e800, 0x1efff, RIGHT_TO_LEFT],
    [0x1f000, 0x1faff, EMOJI],
    [0x20000, 0x3ffff, HAN],
    [0xe0000, 0xe00ff, PRIVATE],
    [0xe0100, 0xe01ef, undefined],
    [0xe01f0, 0x10ffff, PRIVATE],
];

const COMMON_RANGES: [first: number, last: number][] = [
    [0x0000, 0x139f],
    [0x1780, 0x17ff],
    [0x1e00, 0x9fff],
    [0xac00, 0xd7ff],
    [0xf900, 0xffff],
    [0x1d400, 0x1d7ff],
    [0x1f000, 0x1faff],
];

const DIGIT_SEPARATORS = '+,-./:';
const MARK_PATTERN = /[\p{M}\u200d]/u;
const RIGHT_TO_LEFT_PATTERN = /[\u0590-\u08ff\u200f\ufb1d-\ufdff\ufe70-\ufefc\u{10800}-\u{10fff}\u{1e800}-\u{1efff}]/u;
const PLAIN_RANGES: [first: number, last: number][] = [
    [0x2010, 0x2027],
    [0x202f, 0x205f],
    [0x20a0, 0x20cf],
    [0x3000, 0x303f],
];
const PLAIN_SCRIPTS = [EMOJI, HAN, HANGUL, KANA];
const SHAPED_WEIGHT = 20;
const SOFT_HYPHEN = 0xad;
const SPACES = ' \t\n\r';

export function hasRightToLeftText(text: string) {
    return RIGHT_TO_LEFT_PATTERN.test(text);
}

export function toShownText(
    fullText: string,
    budgets: BudgetsType,
    {hasBreaks, hasRightToLeft, maximumLength, refuse}: ShowOptionsI
): ShownTextI {
    const maximumCharacters = Math.min(maximumLength, budgets.getAvailable('characters'));
    const maximumComplexCharacters = budgets.getAvailable('complexCharacters');
    const maximumChanges = budgets.getAvailable('scriptChanges');
    const maximumMarks = budgets.getAvailable('directionMarks');
    const maximumRares = budgets.getAvailable('rareCharacters');
    const maximumShapedCharacters = budgets.getAvailable('shapedCharacters');
    const maximumTabs = hasBreaks ? budgets.getAvailable('tabs') : Infinity;
    const maximumSelectors = budgets.getAvailable('variationSelectors');

    const edgeRun = {changes: 0, length: 0};
    const pieces: string[] = [];
    const run = {changes: 0, length: 0};

    let changeCount = 0;
    let complexCount = 0;
    let hasDigitBefore = false;
    let hasLengthBreak = false;
    let hasSeparatorBefore = false;
    let hasSpace = false;
    let isCut = false;
    let lastScript: ScriptType;
    let markCount = 0;
    let pieceStart = 0;
    let position = 0;
    let rareCount = 0;
    let selectorCount = 0;
    let shapedCount = 0;
    let tabCount = 0;

    const addPiece = (text: string, nextStart: number) => {
        pieces.push(fullText.slice(pieceStart, position), text);

        pieceStart = nextStart;
    };

    const endLengthRun = () => {
        if (!hasLengthBreak) {
            edgeRun.length = run.length;
            hasLengthBreak = true;
        }

        run.length = 0;
    };

    const endRun = () => {
        endLengthRun();

        if (!hasSpace) {
            edgeRun.changes = run.changes;
            hasSpace = true;
        }

        run.changes = 0;
    };

    while (position < fullText.length) {
        const code = fullText.codePointAt(position)!;
        const character = String.fromCodePoint(code);
        const nextPosition = position + character.length;
        const script = getScript(code);

        const isComplex = code >= FIRST_COMPLEX_CHARACTER && script !== GREEK_OR_CYRILLIC;

        const isShaped = isComplex ? isShapedCharacter(code, script) : code === SOFT_HYPHEN;

        if (
            nextPosition > maximumCharacters ||
            (isComplex && complexCount === maximumComplexCharacters) ||
            (isShaped && shapedCount === maximumShapedCharacters)
        ) {
            isCut = true;

            refuse(CHARACTERS_MESSAGE);

            break;
        }

        const isMark = isDirectionMark(code);
        const isSelector = isVariationSelector(code);

        if (
            isDirectionControl(code) ||
            (isMark && markCount === maximumMarks) ||
            (isSelector && selectorCount === maximumSelectors)
        ) {
            refuse(SPECIAL_MESSAGE);

            addPiece('', nextPosition);

            position = nextPosition;

            continue;
        }

        let directionChanges = isMark ? 1 : 0;
        let scriptChanges = directionChanges;

        if (script === DIGIT) {
            if (hasRightToLeft && !hasDigitBefore && (lastScript === undefined || lastScript === RIGHT_TO_LEFT)) {
                directionChanges = 1;
                scriptChanges = 1;
            }
        } else if (script !== undefined) {
            if (script !== (lastScript ?? LATIN)) {
                scriptChanges = 1;
            }

            if (scriptChanges > 0 && (script === RIGHT_TO_LEFT || lastScript === RIGHT_TO_LEFT)) {
                directionChanges = 1;
            }

            lastScript = script;
        }

        if (changeCount + scriptChanges > maximumChanges) {
            isCut = true;

            refuse(CHANGES_MESSAGE);

            break;
        }

        if (run.changes + directionChanges > (hasBreaks ? MAXIMUM_RUN_CHANGES : MAXIMUM_FIELD_RUN_CHANGES)) {
            if (!hasBreaks) {
                isCut = true;

                refuse(CHANGES_MESSAGE);

                break;
            }

            endRun();

            addPiece(DIRECTION_BREAK, position);
        }

        const weight = isShaped ? SHAPED_WEIGHT : character.length;

        if (SPACES.includes(character)) {
            endRun();

            if (character === '\t') {
                if (tabCount === maximumTabs) {
                    addPiece(' ', nextPosition);
                } else {
                    tabCount++;
                }
            }
        } else {
            if (character === LINE_BREAK) {
                endLengthRun();
            } else if (
                hasBreaks &&
                run.length + weight > MAXIMUM_RUN_LENGTH &&
                (run.length > 2 * MAXIMUM_RUN_LENGTH || !MARK_PATTERN.test(character))
            ) {
                endLengthRun();

                addPiece(LINE_BREAK, position);
            }

            run.length += weight;
        }

        const isDigitSeparator: boolean = hasDigitBefore && !hasSeparatorBefore && DIGIT_SEPARATORS.includes(character);

        changeCount += scriptChanges;
        complexCount += isComplex ? 1 : 0;
        shapedCount += isShaped ? 1 : 0;
        hasDigitBefore = script === DIGIT || isDigitSeparator;
        hasSeparatorBefore = isDigitSeparator;
        markCount += isMark ? 1 : 0;
        run.changes += directionChanges;
        selectorCount += isSelector ? 1 : 0;

        if (code >= 0xd800 && code <= 0xdfff) {
            addPiece(REPLACEMENT_CHARACTER, nextPosition);
        } else if (script === PRIVATE || (!isSelector && isRare(code))) {
            if (rareCount === maximumRares) {
                refuse(SPECIAL_MESSAGE);

                addPiece(REPLACEMENT_CHARACTER, nextPosition);
            } else {
                rareCount++;
            }
        }

        position = nextPosition;
    }

    addPiece('', position);

    return {
        edgeChanges: edgeRun.changes + run.changes,
        edgeLength: edgeRun.length + run.length,
        isCut,
        tallies: [
            ['characters', position],
            ['complexCharacters', complexCount],
            ['directionMarks', markCount],
            ['rareCharacters', rareCount],
            ['scriptChanges', changeCount],
            ['shapedCharacters', shapedCount],
            ['tabs', hasBreaks ? tabCount : 0],
            ['variationSelectors', selectorCount],
        ],
        text: pieces.join(''),
    };
}

function getScript(code: number): ScriptType {
    let low = 0;
    let high = SCRIPT_RANGES.length - 1;

    while (low <= high) {
        const middle = (low + high) >> 1;

        const [first, last, script] = SCRIPT_RANGES[middle];

        if (code < first) {
            high = middle - 1;
        } else if (code > last) {
            low = middle + 1;
        } else {
            return script;
        }
    }

    return FIRST_OTHER_SCRIPT + Math.floor(code / SCRIPT_SIZE);
}

function isDirectionControl(code: number) {
    return (code >= 0x202a && code <= 0x202e) || (code >= 0x2066 && code <= 0x2069);
}

function isDirectionMark(code: number) {
    return code === 0x061c || code === 0x200e || code === 0x200f;
}

function isRare(code: number) {
    return !COMMON_RANGES.some(([first, last]) => code >= first && code <= last);
}

function isShapedCharacter(code: number, script: ScriptType) {
    return script === undefined
        ? !PLAIN_RANGES.some(([first, last]) => code >= first && code <= last)
        : !PLAIN_SCRIPTS.includes(script);
}

function isVariationSelector(code: number) {
    return (code >= 0xfe00 && code <= 0xfe0f) || (code >= 0xe0100 && code <= 0xe01ef);
}
