export const CANVAS_KEYS_BLOCKED_ATTRIBUTE = 'data-canvas-keys-blocked';

const CANVAS_KEYS_BLOCKED_SELECTOR = `[${CANVAS_KEYS_BLOCKED_ATTRIBUTE}]`;

export const LAYERED_SURFACE_SELECTOR = [
    '[role="dialog"]',
    '[role="alertdialog"]',
    '[role="listbox"]',
    '[role="menu"]',
    '[role="combobox"]',
].join(',');

const OPEN_LAYERED_SURFACE_SELECTOR = [
    '[role="dialog"][data-state="open"]',
    '[role="alertdialog"][data-state="open"]',
    '[role="listbox"][data-state="open"]',
    '[role="menu"][data-state="open"]',
].join(',');

export function isTextEntryElement(element: Element | null): boolean {
    if (!element) {
        return false;
    }

    if (element.tagName === 'INPUT' || element.tagName === 'TEXTAREA' || element.tagName === 'SELECT') {
        return true;
    }

    if ((element as HTMLElement).isContentEditable) {
        return true;
    }

    const contentEditableAttribute = element.getAttribute('contenteditable');

    return (
        contentEditableAttribute === '' ||
        contentEditableAttribute === 'true' ||
        contentEditableAttribute === 'plaintext-only'
    );
}

export function isInsideLayeredSurface(element: Element | null): boolean {
    return !!element?.closest(LAYERED_SURFACE_SELECTOR);
}

export function isLayeredSurfaceOpen(): boolean {
    return !!document.querySelector(OPEN_LAYERED_SURFACE_SELECTOR);
}

export function isInsideCanvasKeysBlockingPanel(element: Element | null): boolean {
    return !!element?.closest(CANVAS_KEYS_BLOCKED_SELECTOR);
}

export function isCanvasKeysBlockingPanelOpen(): boolean {
    return !!document.querySelector(CANVAS_KEYS_BLOCKED_SELECTOR);
}

export function isInsideCanvas(element: Element | null): boolean {
    return !!element?.closest('.react-flow');
}

export function isCanvasFocus(element: Element | null): boolean {
    if (!element || element === document.body) {
        return true;
    }

    return isInsideCanvas(element);
}
