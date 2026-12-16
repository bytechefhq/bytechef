import type {TallyType} from './budgets';

type AttributeTextType = null | string | undefined;

export interface AttributeRuleI {
    name: string;
    tags?: ReadonlySet<string>;
    toText: (value: unknown, tag: string) => AttributeTextType;
}

export const CHOICE_TYPES = ['checkbox', 'radio'];
export const DATE_TYPES = ['date', 'datetime-local', 'time'];
export const FIELD_TAGS = ['input', 'select', 'textarea'];

export const MAXIMUM_FIELD_LENGTH = 100_000;

const MAXIMUM_ATTRIBUTE_LENGTH = 1000;
const MAXIMUM_IDENTIFIERS_LENGTH = 1000;

const IDENTIFIER_PREFIX = 'app-id-';

export const TAGS = toSet(
    'a abbr address article aside b blockquote br button caption cite code col colgroup dd del details div dl dt em ' +
        'fieldset figcaption figure footer form h1 h2 h3 h4 h5 h6 header hr i input ins kbd label legend li main mark ' +
        'nav ol optgroup option output p pre progress q s samp section select small span strong sub summary sup table ' +
        'tbody td textarea tfoot th thead time tr u ul'
);

export const FONT_CLASSES = toSet('app-active app-badge app-button app-field app-stat app-tabs');

export const FONT_TAGS = toSet(
    'address b button cite code dfn em h1 h2 h3 h4 h5 h6 i kbd pre s samp small strong sub sup th'
);

export const INLINE_TAGS = toSet(
    'a abbr b br cite code del em i ins kbd label mark output q s samp small span strong sub sup time u'
);

export const INPUT_TYPES = toSet(
    'checkbox color date datetime-local email month number radio range search tel text time url week'
);

export const CLASS_TALLIES: ReadonlyMap<string, TallyType | undefined> = new Map<string, TallyType | undefined>([
    ...[
        ...toSet(
            'app-active app-alert app-badge app-button app-card app-checkbox app-clickable app-columns app-danger ' +
                'app-empty app-error app-field app-field-error app-ghost app-info app-muted app-neutral app-page ' +
                'app-primary app-row app-secondary app-stack app-stat app-success app-tabs app-warning'
        ),
    ].map((className): [string, undefined] => [className, undefined]),
    ['app-backdrop', 'layers'],
    ['app-dialog', 'groups'],
    ['app-scroll', 'groups'],
]);

const TRUE_OR_FALSE = 'false true';

const ROLES =
    'alert alertdialog article banner button cell checkbox columnheader combobox complementary contentinfo definition ' +
    'dialog feed figure form grid gridcell group heading img list listbox listitem log main menu menubar menuitem ' +
    'menuitemcheckbox menuitemradio meter navigation none note option presentation progressbar radio radiogroup region ' +
    'row rowgroup rowheader search searchbox separator slider spinbutton status switch tab table tablist tabpanel term ' +
    'textbox timer toolbar tooltip tree treegrid treeitem';

export const ATTRS: ReadonlyMap<string, AttributeRuleI> = new Map<string, AttributeRuleI>([
    ...createAriaRules('aria-description aria-label aria-placeholder aria-roledescription aria-valuetext', toText),
    ...createAriaRules(
        'aria-activedescendant aria-controls aria-describedby aria-details aria-errormessage aria-labelledby aria-owns',
        toIdentifiers
    ),
    ...createAriaRules(
        'aria-atomic aria-busy aria-disabled aria-expanded aria-hidden aria-modal aria-multiline ' +
            'aria-multiselectable aria-readonly aria-required aria-selected',
        toChoice(TRUE_OR_FALSE)
    ),
    ...createAriaRules(
        'aria-colcount aria-colindex aria-colspan aria-level aria-posinset aria-rowcount aria-rowindex aria-rowspan ' +
            'aria-setsize',
        toInteger(-1, 1_000_000_000)
    ),
    ...createAriaRules('aria-valuemax aria-valuemin aria-valuenow', toLimit),
    ...createAriaRules('aria-autocomplete', toChoice('both inline list none')),
    ...createAriaRules('aria-checked aria-pressed', toChoice(`mixed ${TRUE_OR_FALSE}`)),
    ...createAriaRules('aria-current', toChoice(`date location page step time ${TRUE_OR_FALSE}`)),
    ...createAriaRules('aria-haspopup', toChoice(`dialog grid listbox menu tree ${TRUE_OR_FALSE}`)),
    ...createAriaRules('aria-invalid', toChoice(`grammar spelling ${TRUE_OR_FALSE}`)),
    ...createAriaRules('aria-live', toChoice('assertive off polite')),
    ...createAriaRules('aria-orientation', toChoice('horizontal undefined vertical')),
    ...createAriaRules('aria-sort', toChoice('ascending descending none other')),
    ['colSpan', {name: 'colspan', tags: toSet('td th'), toText: toInteger(1, 100)}],
    ['cols', {name: 'cols', tags: toSet('textarea'), toText: toInteger(1, 200)}],
    ['dateTime', {name: 'datetime', tags: toSet('del ins time'), toText}],
    ['dir', {name: 'dir', toText: toChoice('auto ltr rtl')}],
    [
        'disabled',
        {name: 'disabled', tags: toSet('button fieldset input optgroup option select textarea'), toText: toFlag},
    ],
    ['hidden', {name: 'hidden', toText: toFlag}],
    ['htmlFor', {name: 'for', tags: toSet('label output'), toText: toIdentifiers}],
    ['id', {name: 'id', toText: toIdentifier}],
    [
        'inputMode',
        {
            name: 'inputmode',
            tags: toSet('input textarea'),
            toText: toChoice('decimal email none numeric search tel text url'),
        },
    ],
    ['label', {name: 'label', tags: toSet('optgroup option'), toText}],
    ['lang', {name: 'lang', toText: toPattern(/^[a-z\d-]{1,35}$/i)}],
    ['max', {name: 'max', tags: toSet('input progress'), toText: toLimit}],
    [
        'maxLength',
        {
            name: 'maxlength',
            tags: toSet('input textarea'),
            toText: toInteger(0, MAXIMUM_FIELD_LENGTH),
        },
    ],
    ['min', {name: 'min', tags: toSet('input'), toText: toLimit}],
    [
        'minLength',
        {
            name: 'minlength',
            tags: toSet('input textarea'),
            toText: toInteger(0, MAXIMUM_FIELD_LENGTH),
        },
    ],
    ['multiple', {name: 'multiple', tags: toSet('input select'), toText: toFlag}],
    ['name', {name: 'name', tags: toSet('button input select textarea'), toText}],
    ['open', {name: 'open', tags: toSet('details'), toText: toFlag}],
    ['placeholder', {name: 'placeholder', tags: toSet('input textarea'), toText}],
    ['readOnly', {name: 'readonly', tags: toSet('input textarea'), toText: toFlag}],
    ['required', {name: 'required', tags: toSet('input select textarea'), toText: toFlag}],
    ['role', {name: 'role', toText: toChoice(ROLES)}],
    ['rowSpan', {name: 'rowspan', tags: toSet('td th'), toText: toInteger(1, 100)}],
    ['rows', {name: 'rows', tags: toSet('textarea'), toText: toInteger(1, 200)}],
    ['scope', {name: 'scope', tags: toSet('th'), toText: toChoice('col colgroup row rowgroup')}],
    ['selected', {name: 'selected', tags: toSet('option'), toText: toFlag}],
    ['step', {name: 'step', tags: toSet('input'), toText: toLimit}],
    ['tabIndex', {name: 'tabindex', toText: toInteger(-1, 1000)}],
    ['title', {name: 'title', toText}],
    ['type', {name: 'type', tags: toSet('button input'), toText: toType}],
]);

export function toAppIdentifier(identifier = '') {
    return identifier.slice(IDENTIFIER_PREFIX.length);
}

export function toText(value: unknown): AttributeTextType {
    if (typeof value === 'string') {
        return value.slice(0, MAXIMUM_ATTRIBUTE_LENGTH);
    }

    return typeof value === 'number' && Number.isFinite(value) ? String(value) : undefined;
}

function createAriaRules(names: string, toAttributeText: AttributeRuleI['toText']): [string, AttributeRuleI][] {
    return names.split(' ').map((name) => [name, {name, toText: toAttributeText}]);
}

function toChoice(choices: string) {
    const choiceSet = toSet(choices);

    return (value: unknown) => {
        const text = typeof value === 'boolean' ? String(value) : value;

        return typeof text === 'string' && choiceSet.has(text) ? text : undefined;
    };
}

function toFlag(value: unknown): AttributeTextType {
    if (typeof value === 'object') {
        return undefined;
    }

    return value ? '' : null;
}

function toIdentifier(value: unknown): AttributeTextType {
    const text = toText(value);

    return text && !/\s/.test(text) ? IDENTIFIER_PREFIX + text : undefined;
}

function toIdentifiers(value: unknown): AttributeTextType {
    if (typeof value !== 'string' || value.length > MAXIMUM_IDENTIFIERS_LENGTH) {
        return undefined;
    }

    return value
        .split(/\s+/)
        .filter(Boolean)
        .map((identifier) => IDENTIFIER_PREFIX + identifier)
        .join(' ');
}

function toInteger(minimum: number, maximum: number) {
    return (value: unknown) => {
        const isNumberText = typeof value === 'string' && /^-?\d{1,15}$/.test(value);

        if (!isNumberText && !Number.isInteger(value)) {
            return undefined;
        }

        return String(Math.min(maximum, Math.max(minimum, Number(value))));
    };
}

function toLimit(value: unknown): AttributeTextType {
    const text = toText(value);

    if (text === '') {
        return null;
    }

    return text && /^(?:any|[+-]?[\dTWZ:.eE+-]{1,40})$/.test(text) ? text : undefined;
}

function toPattern(pattern: RegExp) {
    return (value: unknown) => (typeof value === 'string' && pattern.test(value) ? value : undefined);
}

function toSet(words: string): ReadonlySet<string> {
    return new Set(words.split(' '));
}

function toType(value: unknown, tag: string): AttributeTextType {
    if (tag === 'button') {
        return value === 'submit' ? 'submit' : 'button';
    }

    return typeof value === 'string' && INPUT_TYPES.has(value) ? value : undefined;
}
