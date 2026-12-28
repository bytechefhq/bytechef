import {act, type ReactNode} from 'react';
import {createRoot, type Root} from 'react-dom/client';

const roots = new Set<Root>();

Object.assign(globalThis, {IS_REACT_ACT_ENVIRONMENT: true});

export async function render(children: ReactNode) {
    const container = document.createElement('div');

    document.body.append(container);

    const root = createRoot(container);

    roots.add(root);

    const show = (nextChildren: ReactNode) => act(async () => root.render(nextChildren));

    await show(children);

    return {container, show};
}

export async function removeAll() {
    for (const root of roots) {
        await act(async () => root.unmount());
    }

    roots.clear();

    document.body.replaceChildren();
}

export async function click(element: HTMLElement) {
    await act(async () => element.click());
}

export async function chooseFile(input: HTMLInputElement, ...files: File[]) {
    let chosenFiles = files;

    Object.defineProperties(input, {
        files: {configurable: true, get: () => chosenFiles},
        value: {
            configurable: true,
            set: () => {
                chosenFiles = [];
            },
        },
    });

    await act(async () => {
        input.dispatchEvent(new Event('change', {bubbles: true}));
    });
}

export function getButton(name: string) {
    return [...document.querySelectorAll('button')].find(({textContent}) => textContent === name);
}

export function getDescription(element: Element) {
    return getReferencedText(element, 'aria-describedby');
}

export function getName(element: Element) {
    return getReferencedText(element, 'aria-labelledby');
}

function getReferencedText(element: Element, attribute: string) {
    const identifiers = (element.getAttribute(attribute) ?? '').split(' ');

    return identifiers
        .map((identifier) => document.getElementById(identifier)?.textContent)
        .filter(Boolean)
        .join(' ');
}
