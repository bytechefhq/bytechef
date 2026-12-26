import type {TallyType} from './budgets';

interface StyleRuleI {
    functions: ReadonlySet<string>;
    hasAnyFont: boolean;
    hasPercentages: boolean;
    isUnitless: boolean;
    maximum: number;
    property: string;
    tally?: TallyType;
    wordTallies: ReadonlyMap<string, TallyType>;
    words: ReadonlySet<string>;
}

interface StyleDeclarationI {
    amount?: number;
    property: string;
    tally?: TallyType;
    text: string;
}

interface RuleOptionsI {
    functions?: string;
    hasAnyFont?: boolean;
    hasLimit?: boolean;
    hasPercentages?: boolean;
    isUnitless?: boolean;
    maximum?: number;
    tally?: TallyType;
    wordTallies?: [word: string, tally: TallyType][];
    words?: string;
}

const MAXIMUM_FONT_SIZES = new Map([
    ['%', 100],
    ['em', 1],
    ['pt', 150],
    ['px', 200],
    ['rem', 12],
]);

const MAXIMUM_NUMBER = 10_000;
const MAXIMUM_STYLE_LENGTH = 200;
const MAXIMUM_TRACKS = 60;

const UNITS = toSet('% ch deg dvh dvw em fr pt px rem svh svw vh vmax vmin vw');

const TOKEN_PATTERN =
    /\s+|(?<number>[+-]?(?:\d+\.?\d*|\.\d+))(?<unit>%|[a-z]+)?(?![\w.])|(?<functionName>[a-z][a-z-]*)\(|(?<word>[a-z][a-z-]*)(?![\w(])|#[\da-f]{3,8}(?!\w)|[(),/*+-]/iy;

const AUTOMATIC_COLUMNS_PATTERN =
    /^repeat\(\s*auto-fi(?:ll|t)\s*,\s*minmax\(\s*(?:(\d{2,4})px|(?:[3-9]|[1-9]\d)rem|min\(\s*(\d{2,4})px\s*,\s*100%\s*\))\s*,\s*1fr\s*\)\s*\)$/i;

const FONT_PATTERN =
    /^(?:[a-z][a-z\d -]*|"[a-z\d -]+"|'[a-z\d -]+')(?:,\s*(?:[a-z][a-z\d -]*|"[a-z\d -]+"|'[a-z\d -]+'))*$/i;

const REPEAT_PATTERN = /repeat\(\s*(\d{1,2})\s*,([^()]*)\)/gi;
const TRACK_FUNCTION_PATTERN = /(?:fit-content|minmax)\([^()]*\)/gi;

const MINIMUM_AUTOMATIC_COLUMN_WIDTH = 40;

const COLOR_WORDS =
    'transparent currentcolor aliceblue antiquewhite aqua aquamarine azure beige bisque black blanchedalmond blue ' +
    'blueviolet brown burlywood cadetblue chartreuse chocolate coral cornflowerblue cornsilk crimson cyan darkblue ' +
    'darkcyan darkgoldenrod darkgray darkgreen darkgrey darkkhaki darkmagenta darkolivegreen darkorange darkorchid ' +
    'darkred darksalmon darkseagreen darkslateblue darkslategray darkslategrey darkturquoise darkviolet deeppink ' +
    'deepskyblue dimgray dimgrey dodgerblue firebrick floralwhite forestgreen fuchsia gainsboro ghostwhite gold ' +
    'goldenrod gray green greenyellow grey honeydew hotpink indianred indigo ivory khaki lavender lavenderblush ' +
    'lawngreen lemonchiffon lightblue lightcoral lightcyan lightgoldenrodyellow lightgray lightgreen lightgrey ' +
    'lightpink lightsalmon lightseagreen lightskyblue lightslategray lightslategrey lightsteelblue lightyellow lime ' +
    'limegreen linen magenta maroon mediumaquamarine mediumblue mediumorchid mediumpurple mediumseagreen ' +
    'mediumslateblue mediumspringgreen mediumturquoise mediumvioletred midnightblue mintcream mistyrose moccasin ' +
    'navajowhite navy oldlace olive olivedrab orange orangered orchid palegoldenrod palegreen paleturquoise ' +
    'palevioletred papayawhip peachpuff peru pink plum powderblue purple rebeccapurple red rosybrown royalblue ' +
    'saddlebrown salmon sandybrown seagreen seashell sienna silver skyblue slateblue slategray slategrey snow ' +
    'springgreen steelblue tan teal thistle tomato turquoise violet wheat white whitesmoke yellow yellowgreen';

const COMMON_WORDS = 'inherit initial unset';

const COLOR_FUNCTIONS = 'hsl hsla rgb rgba';
const LENGTH_FUNCTIONS = 'calc clamp max min';

const ALIGNMENTS =
    'auto center end flex-end flex-start left normal right space-around space-between space-evenly start stretch';

const BORDER_STYLES = 'dashed dotted double hidden none solid';
const BORDER_TALLIES: [string, TallyType][] = [
    ['dashed', 'layers'],
    ['dotted', 'layers'],
];
const BORDER_WIDTHS = 'medium thick thin';

const SIZE_WORDS = 'auto fit-content max-content min-content none';

const STYLE_RULES = new Map<string, StyleRuleI>([
    ...createRules(
        'accentColor backgroundColor borderBottomColor borderColor borderLeftColor borderRightColor borderTopColor ' +
            'caretColor color outlineColor textDecorationColor',
        {functions: COLOR_FUNCTIONS, words: `auto ${COLOR_WORDS}`}
    ),
    ...createRules('background', {functions: COLOR_FUNCTIONS, words: `none ${COLOR_WORDS}`}),
    ...createRules('border borderBottom borderLeft borderRight borderTop outline', {
        functions: COLOR_FUNCTIONS,
        wordTallies: BORDER_TALLIES,
        words: `${BORDER_STYLES} ${BORDER_WIDTHS} ${COLOR_WORDS}`,
    }),
    ...createRules('borderBottomStyle borderLeftStyle borderRightStyle borderStyle borderTopStyle outlineStyle', {
        wordTallies: BORDER_TALLIES,
        words: BORDER_STYLES,
    }),
    ...createRules('borderBottomWidth borderLeftWidth borderRightWidth borderTopWidth borderWidth outlineWidth', {
        words: BORDER_WIDTHS,
    }),
    ...createRules('bottom columnGap gap inset left right rowGap top', {
        functions: LENGTH_FUNCTIONS,
        words: 'auto normal',
    }),
    ...createRules('flexBasis height maxHeight maxWidth minHeight minWidth width', {
        functions: LENGTH_FUNCTIONS,
        hasLimit: true,
        words: `normal ${SIZE_WORDS}`,
    }),
    ...createRules(
        'margin marginBottom marginLeft marginRight marginTop padding paddingBottom paddingLeft paddingRight paddingTop',
        {functions: LENGTH_FUNCTIONS, hasPercentages: false, words: 'auto'}
    ),
    ...createRules(
        'borderBottomLeftRadius borderBottomRightRadius borderRadius borderSpacing borderTopLeftRadius ' +
            'borderTopRightRadius letterSpacing outlineOffset textIndent',
        {words: 'normal'}
    ),
    ...createRules('lineHeight', {isUnitless: true, words: 'normal'}),
    ...createRules('flex', {hasLimit: true, isUnitless: true, words: `content ${SIZE_WORDS}`}),
    ...createRules('flexGrow flexShrink order', {isUnitless: true, words: 'auto'}),
    ...createRules('fontWeight', {isUnitless: true, words: 'bold bolder lighter normal'}),
    ...createRules('opacity', {isUnitless: true, tally: 'groups'}),
    ...createRules('zIndex', {isUnitless: true, maximum: 2_147_483_647, words: 'auto'}),
    ...createRules('fontSize', {words: 'large medium small smaller x-large x-small xx-large xx-small'}),
    ...createRules('fontFamily', {hasAnyFont: true}),
    ...createRules('gridTemplateColumns gridTemplateRows', {
        functions: 'fit-content minmax repeat',
        hasLimit: true,
        words: SIZE_WORDS,
    }),
    ...createRules('gridColumn gridColumnEnd gridColumnStart', {
        hasLimit: true,
        isUnitless: true,
        maximum: MAXIMUM_TRACKS,
        words: 'auto span',
    }),
    ...createRules('alignContent alignItems alignSelf', {words: `baseline ${ALIGNMENTS}`}),
    ...createRules('justifyContent justifyItems justifySelf placeContent placeItems', {words: ALIGNMENTS}),
    ...createRules('borderCollapse', {words: 'collapse separate'}),
    ...createRules('boxSizing', {words: 'border-box content-box'}),
    ...createRules('cursor', {
        words:
            'auto default grab grabbing help move not-allowed pointer progress text wait zoom-in zoom-out ' +
            'col-resize row-resize',
    }),
    ...createRules('display', {
        hasLimit: true,
        words:
            'block contents flex grid inline inline-block inline-flex inline-grid list-item none table table-cell ' +
            'table-row',
    }),
    ...createRules('flexDirection flexWrap', {
        words: 'column column-reverse nowrap row row-reverse wrap wrap-reverse',
    }),
    ...createRules('fontStyle', {words: 'italic normal oblique'}),
    ...createRules('fontVariantNumeric', {words: 'normal tabular-nums'}),
    ...createRules('gridAutoFlow', {words: 'column row'}),
    ...createRules('listStyle listStylePosition listStyleType', {
        words: 'circle decimal disc inside lower-alpha lower-roman none outside square upper-alpha upper-roman',
    }),
    ...createRules('overflow overflowX overflowY', {
        wordTallies: [
            ['auto', 'groups'],
            ['scroll', 'groups'],
        ],
        words: 'auto clip hidden scroll visible',
    }),
    ...createRules('overflowWrap wordBreak', {words: 'anywhere break-all break-word keep-all normal'}),
    ...createRules('pointerEvents', {words: 'auto none'}),
    ...createRules('position', {
        wordTallies: [
            ['absolute', 'layers'],
            ['fixed', 'layers'],
        ],
        words: 'absolute fixed relative static sticky',
    }),
    ...createRules('resize', {words: 'both horizontal none vertical'}),
    ...createRules('tableLayout', {words: 'auto fixed'}),
    ...createRules('textAlign', {words: 'center end justify left right start'}),
    ...createRules('textDecoration textDecorationLine', {
        functions: COLOR_FUNCTIONS,
        words: `line-through none overline solid underline ${COLOR_WORDS}`,
    }),
    ...createRules('textOverflow', {words: 'clip ellipsis'}),
    ...createRules('textTransform', {words: 'capitalize lowercase none uppercase'}),
    ...createRules('userSelect', {words: 'all auto none text'}),
    ...createRules('verticalAlign', {words: 'baseline bottom middle sub super text-bottom text-top top'}),
    ...createRules('visibility', {words: 'collapse hidden visible'}),
    ...createRules('whiteSpace', {words: 'break-spaces normal nowrap pre pre-line pre-wrap'}),
]);

export function toStyleDeclaration(name: string, value: unknown): StyleDeclarationI | undefined {
    const rule = STYLE_RULES.get(name);

    if (!rule || (typeof value !== 'number' && typeof value !== 'string')) {
        return undefined;
    }

    const text = typeof value === 'number' && !rule.isUnitless ? `${value}px` : String(value);

    if (text.length > MAXIMUM_STYLE_LENGTH || text.includes('/*')) {
        return undefined;
    }

    if (rule.hasAnyFont) {
        return FONT_PATTERN.test(text) ? {property: rule.property, text} : undefined;
    }

    if (rule.property.startsWith('grid-template-') && areColumnsAutomatic(text)) {
        return {property: rule.property, tally: 'layers', text};
    }

    const words = readWords(rule, text);

    if (!words) {
        return undefined;
    }

    if (rule.property.startsWith('grid-template-') && countTracks(text) > MAXIMUM_TRACKS) {
        return undefined;
    }

    if (rule.property.startsWith('grid-column')) {
        return {amount: measureSpans(text), property: rule.property, tally: 'gridSpans', text};
    }

    const tallyWord = words.find((word) => rule.wordTallies.has(word));

    return {
        property: rule.property,
        tally: tallyWord === undefined ? rule.tally : rule.wordTallies.get(tallyWord),
        text,
    };
}

function areColumnsAutomatic(text: string) {
    const match = AUTOMATIC_COLUMNS_PATTERN.exec(text);

    if (!match) {
        return false;
    }

    const minimumWidth = match[1] ?? match[2];

    return minimumWidth === undefined || Number(minimumWidth) >= MINIMUM_AUTOMATIC_COLUMN_WIDTH;
}

function countTracks(text: string) {
    let trackCount = 0;

    const otherTracks = text.replace(TRACK_FUNCTION_PATTERN, ' track ').replace(REPEAT_PATTERN, (_, count, tracks) => {
        trackCount += Number(count) * countWords(tracks);

        return ' ';
    });

    return /repeat/i.test(otherTracks) ? Infinity : trackCount + countWords(otherTracks);
}

function countWords(text: string) {
    return text.split(/\s+/).filter(Boolean).length;
}

function createRules(names: string, options: RuleOptionsI): [string, StyleRuleI][] {
    const {
        functions,
        hasAnyFont = false,
        hasLimit = false,
        hasPercentages = true,
        isUnitless = false,
        maximum = MAXIMUM_NUMBER,
        tally,
        wordTallies,
        words,
    } = options;

    const commonWords = hasLimit || tally || wordTallies ? '' : COMMON_WORDS;

    const rule = {
        functions: toSet(functions || ''),
        hasAnyFont,
        hasPercentages,
        isUnitless,
        maximum,
        tally,
        wordTallies: new Map(wordTallies),
        words: toSet(`${commonWords} ${words || ''}`),
    };

    return names
        .split(' ')
        .map((name) => [name, {...rule, property: name.replace(/[A-Z]/g, (letter) => `-${letter.toLowerCase()}`)}]);
}

function isNumberAllowed(rule: StyleRuleI, number: string, unit = '') {
    const amount = Math.abs(Number(number));

    if (rule.property === 'font-size') {
        return amount === 0 || amount <= (MAXIMUM_FONT_SIZES.get(unit) || 0);
    }

    if (unit === '%' && !rule.hasPercentages) {
        return false;
    }

    return amount <= rule.maximum && (unit === '' || UNITS.has(unit));
}

function measureSpans(text: string) {
    return (text.match(/\d+/g) || []).map(Number).reduce((sum, number) => sum + (number > 1 ? number : 0), 0);
}

function readWords(rule: StyleRuleI, text: string) {
    const words: string[] = [];

    let position = 0;

    while (position < text.length) {
        TOKEN_PATTERN.lastIndex = position;

        const match = TOKEN_PATTERN.exec(text);

        if (!match) {
            return undefined;
        }

        position = TOKEN_PATTERN.lastIndex;

        const {functionName, number, unit, word} = match.groups!;

        if (number !== undefined && !isNumberAllowed(rule, number, unit?.toLowerCase())) {
            return undefined;
        }

        if (word !== undefined) {
            if (!rule.words.has(word.toLowerCase())) {
                return undefined;
            }

            words.push(word.toLowerCase());
        }

        if (functionName !== undefined) {
            if (!rule.functions.has(functionName.toLowerCase())) {
                return undefined;
            }
        }
    }

    return words;
}

function toSet(words: string): ReadonlySet<string> {
    return new Set(words.split(' ').filter(Boolean));
}
