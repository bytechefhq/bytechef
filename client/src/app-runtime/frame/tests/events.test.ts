import {fireEvent} from '@testing-library/dom';
import {afterEach, describe, expect, it, vi} from 'vitest';

import {type EventMessageI, isEventMessage} from '../../worker/protocol';
import {listenToEvents} from '../events';
import {createTestRenderer} from './testRenderer';

function createEventFrame() {
    const frame = createTestRenderer();

    const events: EventMessageI[] = [];

    listenToEvents(frame.root, frame.renderer, (message) => events.push(message));

    return {...frame, events, getTypes: () => events.map(({nodeId, type}) => [type, nodeId])};
}

describe('events', () => {
    afterEach(() => {
        vi.restoreAllMocks();

        document.body.replaceChildren();
    });

    it('sends what the runtime needs and nothing else', () => {
        const frame = createEventFrame();

        const input = frame.drawElement('input', {id: 'item', name: 'item', type: 'email', value: ''});

        fireEvent.input(input, {target: {value: 'ab'}});
        fireEvent.keyDown(input, {altKey: true, code: 'KeyB', key: 'b', shiftKey: true});

        const target = {checked: false, id: 'item', name: 'item', type: 'email', value: 'ab'};

        expect(frame.events).toEqual([
            {kind: 'event', nodeId: 1, sequence: 1, target, type: 'input', version: 1},
            {
                ctrlKey: false,
                key: 'b',
                kind: 'event',
                metaKey: false,
                nodeId: 1,
                sequence: 2,
                shiftKey: true,
                target,
                type: 'keydown',
                version: 1,
            },
        ]);
        expect(frame.events.every(isEventMessage)).toBe(true);
        expect(structuredClone(frame.events)).toEqual(frame.events);
    });

    it('sends changes of a choice as change and of text as input', () => {
        const frame = createEventFrame();

        const box = frame.drawElement('input', {checked: false, type: 'checkbox', value: 'yes'}, 1);

        frame.draw([
            ['create', 2, 'select'],
            ['attributes', 2, {multiple: true}],
            ['create', 3, 'option'],
            ['attributes', 3, {value: 'a'}],
            ['append', 2, 3],
            ['append', 0, 2],
        ]);

        const select = frame.root.querySelector('select')!;

        fireEvent.click(box);

        select.options[0].selected = true;

        fireEvent.input(select);
        fireEvent.change(select);

        const area = frame.drawElement('textarea', {}, 4);

        fireEvent.input(area, {target: {value: 'long'}});
        fireEvent.change(area);

        expect(frame.getTypes()).toEqual([
            ['click', 1],
            ['change', 1],
            ['change', 2],
            ['input', 4],
        ]);
        expect(frame.events[1].target).toMatchObject({checked: true, value: 'yes'});
        expect(frame.events[2].target).toMatchObject({type: 'select-multiple', value: ['a']});
    });

    it('sends a value whole and bounds the name of a key', () => {
        const frame = createEventFrame();

        const area = frame.drawElement('textarea') as HTMLTextAreaElement;

        area.value = 'a'.repeat(300_000);

        fireEvent.input(area);
        fireEvent.keyDown(area, {key: 'k'.repeat(500)});

        expect(frame.events[0].target.value).toHaveLength(300_000);
        expect(frame.events[1].key).toHaveLength(32);
    });

    it('holds a field until the app has seen the last event of it', () => {
        const frame = createEventFrame();

        const input = frame.drawElement('input', {value: ''}) as HTMLInputElement;

        fireEvent.input(input, {target: {value: 'a'}});
        fireEvent.input(input, {target: {value: 'ab'}});

        frame.draw([['attributes', 1, {value: 'A'}]], 1);

        expect(input.value).toBe('ab');

        frame.draw([['attributes', 1, {value: 'AB'}]], 2);

        expect(input.value).toBe('AB');

        fireEvent.input(input, {target: {value: 'ABc'}});

        frame.draw([], 3);

        expect(input.value).toBe('AB');
    });

    it('puts a choice back that the app does not take', () => {
        const frame = createEventFrame();

        const box = frame.drawElement('input', {checked: true, type: 'checkbox'}) as HTMLInputElement;

        fireEvent.click(box);

        expect(box.checked).toBe(false);

        frame.draw([], frame.events.at(-1)!.sequence);

        expect(box.checked).toBe(true);
    });

    it.each([false, true])('puts a choice in a list back that the app does not take (multiple: %s)', (multiple) => {
        const frame = createEventFrame();

        const list = frame.drawElement('select', {multiple, value: multiple ? ['a'] : 'a'}) as HTMLSelectElement;

        frame.draw(
            ['a', 'b'].flatMap((text, index) => [
                ['create', index + 2, 'option'],
                ['attributes', index + 2, {value: text}],
                ['append', 1, index + 2],
            ])
        );

        const getChosen = () => [...list.selectedOptions].map(({value}) => value);

        expect(getChosen()).toEqual(['a']);

        list.options[0].selected = false;
        list.options[1].selected = true;

        fireEvent.change(list);

        frame.draw([]);

        expect(getChosen()).toEqual(['b']);

        frame.draw([], frame.events.at(-1)!.sequence);

        expect(getChosen()).toEqual(['a']);
    });

    const drawForm = (frame: ReturnType<typeof createEventFrame>, buttonAttributes: Record<string, unknown> = {}) => {
        frame.draw([
            ['create', 1, 'form'],
            ['create', 2, 'input'],
            ['attributes', 2, {name: 'checkValidity', required: true}],
            ['append', 1, 2],
            ['create', 3, 'button'],
            ['attributes', 3, buttonAttributes],
            ['append', 1, 3],
            ['create', 4, 'span'],
            ['append', 3, 4],
            ['append', 0, 1],
        ]);

        return {
            button: frame.root.querySelector('button')!,
            input: frame.root.querySelector('input')!,
            label: frame.root.querySelector('span')!,
        };
    };

    it('submits a valid form by a click or the Enter key, and never natively', () => {
        const submitMock = vi.spyOn(HTMLFormElement.prototype, 'requestSubmit');

        const frame = createEventFrame();

        const {input, label} = drawForm(frame);

        const submitListener = vi.fn();

        document.addEventListener('submit', submitListener);

        fireEvent.click(label);
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(frame.getTypes()).toEqual([
            ['click', 4],
            ['keydown', 2],
        ]);

        input.value = 'x';

        expect(fireEvent.click(label)).toBe(false);
        expect(fireEvent.keyDown(input, {key: 'Enter'})).toBe(false);

        expect(frame.getTypes().slice(2)).toEqual([
            ['click', 4],
            ['submit', 1],
            ['keydown', 2],
            ['submit', 1],
        ]);
        expect(submitListener).not.toHaveBeenCalled();
        expect(submitMock).not.toHaveBeenCalled();

        const submitEvent = new Event('submit', {bubbles: true, cancelable: true});

        frame.root.querySelector('form')!.dispatchEvent(submitEvent);

        expect(submitEvent.defaultPrevented).toBe(true);
        expect(frame.events).toHaveLength(6);

        document.removeEventListener('submit', submitListener);
    });

    it.each([[{type: 'button'}], [{disabled: true, type: 'submit'}]])(
        'does not submit with the button %j',
        (attributes) => {
            const frame = createEventFrame();

            const {button, input} = drawForm(frame, attributes);

            input.value = 'x';

            fireEvent.click(button);

            expect(frame.events.filter(({type}) => type === 'submit')).toEqual([]);

            fireEvent.keyDown(input, {isComposing: true, key: 'Enter'});

            expect(frame.events.filter(({type}) => type === 'submit')).toEqual([]);

            fireEvent.keyDown(input, {key: 'Enter'});

            expect(frame.events.filter(({type}) => type === 'submit')).toHaveLength('disabled' in attributes ? 0 : 1);
        }
    );

    it('sends the text of every chosen option whole', () => {
        const frame = createEventFrame();

        const select = frame.drawElement('select', {multiple: true});

        frame.draw([
            ['create', 50, 'option'],
            ['createText', 51, 'x'.repeat(5000)],
            ['append', 50, 51],
            ['append', 1, 50],
        ]);

        select.querySelector('option')!.selected = true;

        fireEvent.change(select);

        expect(frame.events.at(-1)?.target.value).toEqual(['x'.repeat(5000)]);
    });

    it('sends focus and double clicks, and nothing from outside or from removed nodes', () => {
        const frame = createEventFrame();

        const input = frame.drawElement('input');

        fireEvent.focusIn(input);
        fireEvent.doubleClick(input);
        fireEvent.focusOut(input);
        fireEvent.click(frame.root);

        frame.draw([['remove', 1]]);

        frame.root.append(input);

        fireEvent.click(input);

        expect(frame.getTypes()).toEqual([
            ['focusin', 1],
            ['dblclick', 1],
            ['focusout', 1],
        ]);
    });
});
