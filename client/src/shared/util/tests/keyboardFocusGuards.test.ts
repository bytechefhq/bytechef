import {afterEach, describe, expect, it} from 'vitest';

import {
    LAYERED_SURFACE_SELECTOR,
    isCanvasFocus,
    isInsideLayeredSurface,
    isTextEntryElement,
} from '../keyboardFocusGuards';

describe('isTextEntryElement', () => {
    it('reports nothing focused as not a text entry', () => {
        expect(isTextEntryElement(null)).toBe(false);
    });

    it.each(['input', 'textarea', 'select'])('reports a focused %s as a text entry', (tagName) => {
        expect(isTextEntryElement(document.createElement(tagName))).toBe(true);
    });

    it.each(['', 'true', 'plaintext-only'])('reports contenteditable "%s" as a text entry', (value) => {
        const editableElement = document.createElement('div');

        editableElement.setAttribute('contenteditable', value);

        expect(isTextEntryElement(editableElement)).toBe(true);
    });

    it('reports a plain element as not a text entry', () => {
        expect(isTextEntryElement(document.createElement('div'))).toBe(false);
    });
});

describe('isInsideLayeredSurface', () => {
    afterEach(() => {
        document.body.innerHTML = '';
    });

    it('exposes the layered surface roles', () => {
        expect(LAYERED_SURFACE_SELECTOR).toBe(
            '[role="dialog"],[role="alertdialog"],[role="listbox"],[role="menu"],[role="combobox"]'
        );
    });

    it.each(['dialog', 'menu'])('reports an element inside a %s as layered', (role) => {
        document.body.innerHTML = `<div role="${role}"><button id="target">Go</button></div>`;

        expect(isInsideLayeredSurface(document.getElementById('target'))).toBe(true);
    });

    it('reports an element in a plain container as not layered', () => {
        document.body.innerHTML = '<div><button id="target">Go</button></div>';

        expect(isInsideLayeredSurface(document.getElementById('target'))).toBe(false);
    });

    it('reports nothing focused as not layered', () => {
        expect(isInsideLayeredSurface(null)).toBe(false);
    });
});

describe('isCanvasFocus', () => {
    afterEach(() => {
        document.body.innerHTML = '';
    });

    it('treats nothing focused as canvas focus', () => {
        expect(isCanvasFocus(null)).toBe(true);
    });

    it('treats the document body as canvas focus', () => {
        expect(isCanvasFocus(document.body)).toBe(true);
    });

    it('treats an element inside the react-flow surface as canvas focus', () => {
        document.body.innerHTML = '<div class="react-flow"><div><button id="target">Node</button></div></div>';

        expect(isCanvasFocus(document.getElementById('target'))).toBe(true);
    });

    it('does not treat a button in a plain container as canvas focus', () => {
        document.body.innerHTML = '<div><button id="target">Other</button></div>';

        expect(isCanvasFocus(document.getElementById('target'))).toBe(false);
    });
});
