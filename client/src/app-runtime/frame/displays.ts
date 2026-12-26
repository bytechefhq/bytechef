import {INLINE_TAGS} from './allowlist';

import type {ElementNodeI} from './nodes';

export const CLASS_DISPLAYS: [className: string, display: string][] = [
    ['app-page', 'flex'],
    ['app-card', 'flex'],
    ['app-stack', 'flex'],
    ['app-row', 'flex'],
    ['app-columns', 'grid'],
    ['app-field', 'flex'],
    ['app-checkbox', 'flex'],
    ['app-badge', 'inline-block'],
    ['app-backdrop', 'grid'],
    ['app-dialog', 'flex'],
    ['app-tabs', 'flex'],
];

const BOX_DISPLAYS = ['flex', 'grid', 'inline-flex', 'inline-grid'];
const HEADER_PARENT_CLASSES = ['app-page', 'app-card', 'app-dialog'];
const SINGLE_WORD_PATTERN = /^[a-z-]+$/;

export function getDisplay({attributes, parent, styleDisplay, tag}: ElementNodeI) {
    const defaultDisplay = attributes.has('hidden') ? 'none' : INLINE_TAGS.has(tag) ? 'inline' : 'block';

    if (styleDisplay !== undefined) {
        return SINGLE_WORD_PATTERN.test(styleDisplay) ? styleDisplay : defaultDisplay;
    }

    if (
        tag === 'header' &&
        parent &&
        readClasses(parent.attributes).some((name) => HEADER_PARENT_CLASSES.includes(name))
    ) {
        return 'flex';
    }

    const classNames = readClasses(attributes);

    return CLASS_DISPLAYS.findLast(([className]) => classNames.includes(className))?.[1] || defaultDisplay;
}

export function hasChildrenInBoxes(tag: string, display: string, isInBoxes: boolean) {
    return tag !== 'details' && (display === 'contents' ? isInBoxes : BOX_DISPLAYS.includes(display));
}

function readClasses(attributes: ReadonlyMap<string, string>) {
    return (attributes.get('class') || '').split(' ');
}
