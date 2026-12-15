import openInPlace from '@/shared/util/openInPlace';
import {MouseEvent} from 'react';
import {describe, expect, it, vi} from 'vitest';

const clickEvent = (modifiers: Partial<MouseEvent> = {}) =>
    ({
        ctrlKey: false,
        metaKey: false,
        preventDefault: vi.fn(),
        shiftKey: false,
        ...modifiers,
    }) as unknown as MouseEvent;

describe('openInPlace', () => {
    it('replaces the navigation with the handler', () => {
        const event = clickEvent();
        const onOpen = vi.fn();

        openInPlace(event, onOpen);

        expect(event.preventDefault).toHaveBeenCalled();
        expect(onOpen).toHaveBeenCalled();
    });

    it('keeps the navigation without a handler', () => {
        const event = clickEvent();

        openInPlace(event);

        expect(event.preventDefault).not.toHaveBeenCalled();
    });

    it.each(['ctrlKey', 'metaKey', 'shiftKey'])('leaves a click with %s to the browser', (modifier) => {
        const event = clickEvent({[modifier]: true});
        const onOpen = vi.fn();

        openInPlace(event, onOpen);

        expect(event.preventDefault).not.toHaveBeenCalled();
        expect(onOpen).not.toHaveBeenCalled();
    });
});
