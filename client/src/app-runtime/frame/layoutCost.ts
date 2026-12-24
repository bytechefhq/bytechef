import type {NodeType} from './nodes';

const PLAIN_FACTOR = 1;
const SIZED_FACTOR = 2.5;
const FLEXIBLE_FACTOR = 2.5;
const STICKY_FACTOR = 3;
const SIZED_FLEXIBLE_FACTOR = 4;
const GRID_FACTOR = 6;
const SIZED_GRID_FACTOR = 8;

const CHARACTERS_PER_PART = 50;
const CHART_MARKS_PER_PART = 20;

const FLEXIBLE_CLASSES = [
    'app-card',
    'app-checkbox',
    'app-dialog',
    'app-field',
    'app-page',
    'app-row',
    'app-stack',
    'app-tabs',
];
const GRID_CLASSES = ['app-backdrop', 'app-columns'];
const SIZED_CLASSES = ['app-dialog'];

const FLEXIBLE_TAGS = ['button', 'fieldset', 'header', 'table'];

const SIZE_PROPERTIES = ['flex', 'flex-basis', 'height', 'max-height', 'max-width', 'min-height', 'min-width', 'width'];

const DEPENDENT_SIZE_PATTERN = /%|content/i;
const FLEXIBLE_DISPLAY_PATTERN = /flex|table/i;
const GRID_DISPLAY_PATTERN = /grid/i;
const STICKY_PATTERN = /sticky/i;

export function getLayoutCost(node: NodeType) {
    return 'children' in node
        ? 1 + Math.floor(node.chartMarks / CHART_MARKS_PER_PART) + node.layoutFactor * node.childrenCost
        : 1 + Math.floor(node.textLength / CHARACTERS_PER_PART);
}

export function getLayoutFactor(tag: string, className: string, declarations: [property: string, text: string][]) {
    const classNames = className.split(' ');

    const hasClass = (names: string[]) => classNames.some((name) => names.includes(name));

    const hasStyle = (properties: string[], pattern: RegExp) =>
        declarations.some(([property, text]) => properties.includes(property) && pattern.test(text));

    const isSized = hasClass(SIZED_CLASSES) || hasStyle(SIZE_PROPERTIES, DEPENDENT_SIZE_PATTERN);

    if (hasClass(GRID_CLASSES) || hasStyle(['display'], GRID_DISPLAY_PATTERN)) {
        return isSized ? SIZED_GRID_FACTOR : GRID_FACTOR;
    }

    const isSticky = hasStyle(['position'], STICKY_PATTERN);

    if (hasClass(FLEXIBLE_CLASSES) || FLEXIBLE_TAGS.includes(tag) || hasStyle(['display'], FLEXIBLE_DISPLAY_PATTERN)) {
        return isSized || isSticky ? SIZED_FLEXIBLE_FACTOR : FLEXIBLE_FACTOR;
    }

    if (isSticky) {
        return STICKY_FACTOR;
    }

    return isSized ? SIZED_FACTOR : PLAIN_FACTOR;
}
