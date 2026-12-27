import {createEvent, fireEvent} from '@testing-library/dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {type EventMessageI, isEventMessage} from '../../worker/protocol';
import {createTestChart} from '../charts/tests/testCharts';
import {installTestResizeObserver} from '../charts/tests/testResizeObserver';
import {listenToEvents} from '../events';
import {isPersonEvent} from '../personEvents';
import {describeFileField, installTestFileChoice} from './testFileChoice';
import {SAVED_FILE} from './testPictures';
import {createTestRenderer} from './testRenderer';

import type {FileAnswerType} from '../frameProtocol';

vi.mock('../personEvents', () => ({isPersonEvent: vi.fn()}));

function createEventFrame() {
    const frame = createTestRenderer();

    const events: EventMessageI[] = [];

    const openLink = vi.fn();

    const {sendFileEvent} = listenToEvents(frame.root, frame.renderer, (message) => events.push(message), openLink);

    frame.files.sendEvent = sendFileEvent;

    return {...frame, events, getTypes: () => events.map(({nodeId, type}) => [type, nodeId]), openLink};
}

describe('events', () => {
    beforeEach(() => {
        vi.mocked(isPersonEvent).mockReturnValue(true);
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.useRealTimers();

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

    describe('the Enter key in a field outside of the form around it', () => {
        const drawFields = (frame: ReturnType<typeof createEventFrame>) => {
            frame.draw([
                ['create', 1, 'form'],
                ['create', 2, 'input'],
                ['attributes', 2, {form: '', type: 'search'}],
                ['create', 3, 'input'],
                ['create', 4, 'button'],
                ['attributes', 4, {type: 'submit'}],
                ['append', 1, 2],
                ['append', 1, 3],
                ['append', 1, 4],
                ['append', 0, 1],
            ]);

            const [search, item] = frame.root.querySelectorAll('input');

            return {button: frame.root.querySelector('button')!, item, search};
        };

        const countSubmits = (frame: ReturnType<typeof createEventFrame>) =>
            frame.events.filter(({type}) => type === 'submit').length;

        it('is reported as a key press and submits nothing', () => {
            const frame = createEventFrame();

            const {search} = drawFields(frame);

            expect(fireEvent.keyDown(search, {key: 'Enter'})).toBe(false);
            expect(frame.getTypes()).toEqual([['keydown', 2]]);
            expect(frame.events[0].key).toBe('Enter');
        });

        it('leaves the other field and the button of the form alone', () => {
            const frame = createEventFrame();

            const {button, item} = drawFields(frame);

            fireEvent.keyDown(item, {key: 'Enter'});
            fireEvent.click(button);

            expect(countSubmits(frame)).toBe(2);
        });

        it('submits no form however the field is nested', () => {
            const frame = createEventFrame();

            const {button, search} = drawFields(frame);

            for (const [nodeId, tag] of ['label', 'button', 'a', 'form', 'fieldset'].entries()) {
                frame.draw([
                    ['create', nodeId + 10, tag],
                    ['append', 1, nodeId + 10],
                    ['append', nodeId + 10, 2],
                ]);

                expect(fireEvent.keyDown(search, {key: 'Enter'})).toBe(false);
            }

            expect(button.form).toBe(frame.root.querySelector('form'));
            expect(countSubmits(frame)).toBe(0);
        });

        it('submits nothing while the key stays down and the app changes the field or moves the focus to another field', () => {
            const frame = createEventFrame();

            const {item, search} = drawFields(frame);

            fireEvent.keyDown(search, {key: 'Enter'});

            frame.draw([['attributes', 2, {type: 'search'}]]);

            expect(search.form).not.toBeNull();
            expect(fireEvent.keyDown(search, {key: 'Enter', repeat: true})).toBe(false);
            expect(fireEvent.keyDown(item, {key: 'Enter', repeat: true})).toBe(false);
            expect(countSubmits(frame)).toBe(0);

            fireEvent.keyDown(item, {key: 'Enter'});

            expect(countSubmits(frame)).toBe(1);
        });
    });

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

    describe('charts', () => {
        afterEach(() => {
            vi.unstubAllGlobals();
        });

        const drawChart = () => {
            installTestResizeObserver(600);

            const frame = createEventFrame();

            frame.draw([
                ['create', 1, 'div'],
                ['create', 2, 'chart'],
                ['attributes', 2, {chart: JSON.stringify(createTestChart({categoryCount: 4}))}],
                ['append', 1, 2],
                ['append', 0, 1],
            ]);

            return {...frame, plot: frame.root.querySelector<HTMLElement>('.chart-plot')!};
        };

        it('sends a click on a bar as a click on the chart, without saying which bar', () => {
            const {events, root} = drawChart();

            const bars = [...root.querySelectorAll('svg path')];

            bars.forEach((bar, index) => fireEvent.click(bar, {clientX: 100 + index * 150, clientY: 200}));

            expect(events).toHaveLength(4);
            expect(events.map((event) => ({...event, sequence: 0}))).toEqual(
                Array(4).fill({
                    kind: 'event',
                    nodeId: 2,
                    sequence: 0,
                    target: {id: '', name: '', type: '', value: undefined},
                    type: 'click',
                    version: 1,
                })
            );
        });

        it('sends nothing about the pointer and the keys that move between the values', () => {
            const {events, getTypes, plot, root} = drawChart();

            plot.focus();

            expect(root.querySelector('.chart-box')).not.toBeNull();

            events.length = 0;

            fireEvent.pointerMove(plot, {clientX: 300, clientY: 100});
            fireEvent.pointerLeave(plot);

            for (const key of ['ArrowRight', 'ArrowLeft', 'ArrowLeft', 'End', 'Home']) {
                fireEvent.keyDown(plot, {key});
            }

            expect(getTypes()).toEqual([]);

            fireEvent.keyDown(plot, {key: 'Escape'});

            expect(root.querySelector('.chart-box')).toBeNull();
            expect(getTypes()).toEqual([['keydown', 2]]);
            expect(events[0].key).toBe('Escape');
        });
    });

    describe('links', () => {
        const LINK_ADDRESS = 'https://example.com/a';

        const drawLink = (attributes: Record<string, unknown> = {linkAddress: LINK_ADDRESS}) => {
            const frame = createEventFrame();

            frame.draw([
                ['create', 1, 'a'],
                ['attributes', 1, {...attributes, tabIndex: 0}],
                ['create', 2, 'span'],
                ['append', 1, 2],
                ['create', 3, 'input'],
                ['append', 1, 3],
                ['create', 4, 'button'],
                ['append', 1, 4],
                ['append', 0, 1],
            ]);

            return {
                ...frame,
                button: frame.root.querySelector('button')!,
                input: frame.root.querySelector('input')!,
                label: frame.root.querySelector('span')!,
                link: frame.root.querySelector('a')!,
            };
        };

        it('opens the address by a click on the link or a part of it', () => {
            const {getTypes, label, link, openLink} = drawLink();

            fireEvent.click(link);

            expect(openLink.mock.calls).toEqual([[LINK_ADDRESS]]);

            fireEvent.click(label);

            expect(openLink.mock.calls).toEqual([[LINK_ADDRESS], [LINK_ADDRESS]]);
            expect(getTypes()).toEqual([
                ['click', 1],
                ['click', 2],
            ]);
        });

        it('opens the address by the Enter key on the link', () => {
            const {getTypes, link, openLink} = drawLink();

            fireEvent.keyDown(link, {key: 'Enter'});

            expect(openLink.mock.calls).toEqual([[LINK_ADDRESS]]);
            expect(getTypes()).toEqual([['keydown', 1]]);
        });

        it('opens nothing by other keys or in a field inside the link', () => {
            const {events, input, link, openLink} = drawLink();

            fireEvent.keyDown(link, {key: 'Enter', repeat: true});
            fireEvent.keyDown(link, {isComposing: true, key: 'Enter'});
            fireEvent.keyDown(link, {key: ' '});
            fireEvent.keyDown(input, {key: 'Enter'});

            expect(openLink).not.toHaveBeenCalled();
            expect(events).toHaveLength(4);
        });

        it('opens nothing without an address', () => {
            const {link, openLink} = drawLink({});

            fireEvent.click(link);
            fireEvent.keyDown(link, {key: 'Enter'});

            expect(openLink).not.toHaveBeenCalled();
        });

        it('opens nothing by an event that no person caused', () => {
            vi.mocked(isPersonEvent).mockReturnValue(false);

            const {getTypes, link, openLink} = drawLink();

            fireEvent.click(link);
            fireEvent.keyDown(link, {key: 'Enter'});

            expect(openLink).not.toHaveBeenCalled();
            expect(getTypes()).toEqual([
                ['click', 1],
                ['keydown', 1],
            ]);
        });

        const fireAt = (event: Event, element: Element, time: number) => {
            Object.defineProperty(event, 'timeStamp', {value: time});

            fireEvent(element, event);
        };

        it.each([
            ['a click', (link: Element) => createEvent.click(link)],
            ['the Enter key', (link: Element) => createEvent.keyDown(link, {key: 'Enter'})],
        ])('compares the time of %s with the time when the app moved the focus to the link', (_, createLinkEvent) => {
            vi.useFakeTimers({toFake: ['performance']});
            vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(true);

            const {draw, events, link, openLink} = drawLink();

            vi.advanceTimersByTime(1000);

            draw([['focus', 1]]);

            const focusedAt = performance.now();

            vi.advanceTimersByTime(4000);

            fireAt(createLinkEvent(link), link, focusedAt - 100);
            fireAt(createLinkEvent(link), link, focusedAt);
            fireAt(createLinkEvent(link), link, focusedAt + 499);

            expect(openLink).not.toHaveBeenCalled();
            expect(events.filter(({type}) => type !== 'focusin')).toHaveLength(3);

            fireAt(createLinkEvent(link), link, focusedAt + 500);

            expect(openLink.mock.calls).toEqual([[LINK_ADDRESS]]);
        });

        it.each([
            ['button', {}],
            ['input', {type: 'checkbox'}],
            ['input', {type: 'radio'}],
            ['input', {}],
            ['label', {}],
            ['select', {}],
            ['summary', {}],
            ['textarea', {}],
        ])('opens nothing by a click on a control inside the link: %s %j', (tag, attributes) => {
            const {draw, getTypes, link, openLink} = drawLink();

            draw([
                ['create', 5, tag],
                ['attributes', 5, attributes],
                ['append', 1, 5],
            ]);

            fireEvent.click(link.lastElementChild!);

            expect(openLink).not.toHaveBeenCalled();
            expect(getTypes()).toContainEqual(['click', 5]);
        });

        it('opens nothing by a click on a part of a control inside the link', () => {
            const {button, draw, getTypes, openLink} = drawLink();

            draw([
                ['create', 5, 'span'],
                ['append', 4, 5],
            ]);

            fireEvent.click(button.querySelector('span')!);

            expect(openLink).not.toHaveBeenCalled();
            expect(getTypes()).toEqual([['click', 5]]);
        });

        it('opens a link that is itself inside a label', () => {
            const frame = createEventFrame();

            frame.draw([
                ['create', 1, 'label'],
                ['create', 2, 'a'],
                ['attributes', 2, {linkAddress: LINK_ADDRESS}],
                ['append', 1, 2],
                ['append', 0, 1],
            ]);

            fireEvent.click(frame.root.querySelector('a')!);

            expect(frame.openLink.mock.calls).toEqual([[LINK_ADDRESS]]);
        });
    });

    describe('file fields', () => {
        const drawFileField = () => {
            const choice = installTestFileChoice();

            const frame = createEventFrame();

            frame.draw([
                ['create', 1, 'form'],
                ['create', 2, 'a'],
                ['attributes', 2, {linkAddress: 'https://example.com/a'}],
                ['create', 3, 'filefield'],
                ['attributes', 3, {fileField: describeFileField()}],
                ['append', 2, 3],
                ['append', 1, 2],
                ['create', 4, 'button'],
                ['attributes', 4, {type: 'submit'}],
                ['append', 1, 4],
                ['create', 5, 'textarea'],
                ['append', 0, 5],
                ['append', 0, 1],
            ]);

            const input = frame.root.querySelector<HTMLInputElement>('input[type=file]')!;

            return {
                ...frame,
                button: frame.root.querySelector('button')!,
                choose: (file: File) => choice.choose(input, file),
                input,
                textarea: frame.root.querySelector('textarea')!,
            };
        };

        const FILE = new File(['a'], 'a.txt');

        it('sends the event file and neither input nor change, and never a path', () => {
            const {choose, events, getTypes} = drawFileField();

            choose(FILE);

            expect(getTypes()).toEqual([['file', 3]]);
            expect(events[0]).toEqual({
                detail: {choice: 1, name: 'a.txt', state: 'preparing'},
                kind: 'event',
                nodeId: 3,
                sequence: 1,
                target: {id: '', name: '', type: '', value: undefined},
                type: 'file',
                version: 1,
            });
            expect(isEventMessage(events[0])).toBe(true);
            expect(structuredClone(events)).toEqual(events);
        });

        it('sends clicks, keys and the focus as events of the field, and follows no link around it', () => {
            const {getTypes, input, openLink} = drawFileField();

            fireEvent.focusIn(input);
            fireEvent.click(input);

            expect(fireEvent.keyDown(input, {key: 'Enter'})).toBe(true);

            expect(getTypes()).toEqual([
                ['focusin', 3],
                ['click', 3],
                ['keydown', 3],
            ]);
            expect(openLink).not.toHaveBeenCalled();
        });

        it('keeps the form while a file is uploaded or has failed', () => {
            const {button, choose, draw, fileRequests, getTypes} = drawFileField();

            choose(FILE);

            fireEvent.click(button);

            fileRequests.receive({canRetry: true, kind: 'fileFailed', message: 'x', requestId: 0, version: 1});

            fireEvent.click(button);

            expect(getTypes().filter(([type]) => type === 'submit')).toEqual([]);

            draw([['attributes', 3, {fileField: describeFileField({canceled: 1})}]]);

            fireEvent.click(button);

            expect(getTypes().filter(([type]) => type === 'submit')).toEqual([['submit', 1]]);
        });

        const fireAt = (event: Event, element: Element, time: number) => {
            Object.defineProperty(event, 'timeStamp', {value: time});

            return fireEvent(element, event);
        };

        it('shows no message of the browser over the buttons below a pending field, and goes to the field', () => {
            vi.useFakeTimers({toFake: ['performance']});

            const reportValidity = vi.spyOn(HTMLFormElement.prototype, 'reportValidity');

            const {button, choose, draw, getTypes, input} = drawFileField();

            choose(FILE);

            button.focus();

            fireEvent.click(button);

            expect(reportValidity).not.toHaveBeenCalled();
            expect(input).toHaveFocus();
            expect(fireAt(createEvent.keyDown(input, {key: 'Enter'}), input, performance.now() + 499)).toBe(false);
            expect(fireAt(createEvent.keyDown(input, {key: 'Enter'}), input, performance.now() + 500)).toBe(true);

            draw([['attributes', 3, {fileField: describeFileField({canceled: 1})}]]);

            fireEvent.click(button);

            expect(reportValidity).toHaveBeenCalledTimes(1);
            expect(getTypes().filter(([type]) => type === 'submit')).toHaveLength(1);
        });

        it.each(['its description', 'a block around it'])(
            'keeps the form and shows the field while a file is pending and %s is disabled',
            (place) => {
                vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(function (this: Element) {
                    const isInForm = this.closest('form') !== null;

                    return new DOMRect(0, isInForm ? 5000 : 0, 10, 10);
                });

                const {button, choose, draw, fileRequests, getTypes, input, root} = drawFileField();

                const countForms = () => getTypes().filter(([type]) => type === 'submit').length;

                const describeField = (changes: Record<string, unknown> = {}) =>
                    describeFileField({...changes, isDisabled: place === 'its description'});

                choose(FILE);

                draw([
                    ['create', 6, 'fieldset'],
                    ['attributes', 6, {disabled: place === 'a block around it'}],
                    ['append', 1, 6],
                    ['append', 6, 3],
                    ['attributes', 3, {fileField: describeField()}],
                ]);

                fireEvent.click(button);

                expect(input).toBeDisabled();
                expect(countForms()).toBe(0);
                expect(root.scrollTop).toBe(5000);

                fileRequests.receive({canRetry: true, kind: 'fileFailed', message: 'x', requestId: 0, version: 1});

                fireEvent.click(button);

                expect(countForms()).toBe(0);

                draw([['attributes', 3, {fileField: describeField({canceled: 1})}]]);

                fireEvent.click(button);

                expect(countForms()).toBe(1);
            }
        );

        const drawGroup = (changes: Record<string, unknown>, tabIndex?: number) => {
            const frame = drawFileField();

            frame.choose(FILE);

            frame.draw([
                ['create', 6, 'fieldset'],
                ['attributes', 6, {tabIndex}],
                ['append', 1, 6],
                ['append', 6, 3],
                ['attributes', 3, {fileField: describeFileField(changes)}],
            ]);

            return {...frame, group: frame.root.querySelector('fieldset')!};
        };

        it('gives the focus to the group of a pending field that is disabled', () => {
            const {button, getErrors, group} = drawGroup({isDisabled: true}, -1);

            fireEvent.click(button);

            expect(group).toHaveFocus();
            expect(getErrors()).toEqual([]);
        });

        it('tells the developer once that a form waits for a field that cannot be reached', () => {
            const {button, getErrors} = drawGroup({isDisabled: true});

            fireEvent.click(button);
            fireEvent.click(button);

            expect(getErrors()).toEqual([
                {
                    kind: 'renderError',
                    message: 'The form waits for the file of a file field that is hidden or disabled.',
                    op: 'submit',
                    version: 1,
                },
            ]);
        });

        it('gives the focus to the group when the app focuses a disabled field', () => {
            vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(true);

            const {draw, group} = drawGroup({isDisabled: true}, -1);

            draw([['focus', 3]]);

            expect(group).toHaveFocus();
        });

        it.each([
            ['a click', (input: Element) => createEvent.click(input)],
            ['the Enter key', (input: Element) => createEvent.keyDown(input, {key: 'Enter'})],
            ['the space key', (input: Element) => createEvent.keyDown(input, {key: ' '})],
        ])('opens no window by %s shortly after the app moved the focus to the field', (_, createFieldEvent) => {
            vi.useFakeTimers({toFake: ['performance']});
            vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(true);

            const {draw, input} = drawFileField();

            vi.advanceTimersByTime(1000);

            draw([['focus', 3]]);

            expect(input).toHaveFocus();

            const focusedAt = performance.now();

            vi.advanceTimersByTime(4000);

            expect(fireAt(createFieldEvent(input), input, focusedAt - 100)).toBe(false);
            expect(fireAt(createFieldEvent(input), input, focusedAt + 499)).toBe(false);
            expect(fireAt(createFieldEvent(input), input, focusedAt + 500)).toBe(true);
        });

        it('leaves other keys alone and opens nothing by a key that stays down', () => {
            vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(true);

            const {draw, input} = drawFileField();

            expect(fireEvent.keyDown(input, {key: 'Enter', repeat: true})).toBe(false);
            expect(fireEvent.keyDown(input, {key: ' ', repeat: true})).toBe(false);

            draw([['focus', 3]]);

            expect(fireEvent.keyDown(input, {key: 'Tab'})).toBe(true);
        });

        const fireWithTypes = (type: string, element: Element, types: string[]) => {
            const event = new Event(type, {bubbles: true, cancelable: true});

            Object.defineProperty(event, 'dataTransfer', {value: {dropEffect: 'copy', types}});

            element.dispatchEvent(event);

            return event as DragEvent;
        };

        it.each(['dragover', 'drop'])('cancels %s with files in the whole frame and leaves text alone', (type) => {
            const {input, textarea} = drawFileField();

            for (const element of [input, textarea, document.body]) {
                const event = fireWithTypes(type, element, ['Files', 'text/uri-list']);

                expect(event.defaultPrevented).toBe(true);
                expect(event.dataTransfer!.dropEffect).toBe('none');
                expect(fireWithTypes(type, element, ['text/plain']).defaultPrevented).toBe(false);
            }
        });

        it('cancels a paste only in a file field', () => {
            const {input, textarea} = drawFileField();

            expect(fireEvent.paste(input)).toBe(false);
            expect(fireEvent.paste(textarea)).toBe(true);
        });
    });

    describe('buttons that save a file', () => {
        const REQUEST = {...SAVED_FILE, kind: 'saveFile', version: 1};

        const drawSaveButton = (attributes: Record<string, unknown> = {savedFile: JSON.stringify(SAVED_FILE)}) => {
            const frame = createEventFrame();

            frame.draw([
                ['create', 1, 'button'],
                ['attributes', 1, attributes],
                ['create', 2, 'span'],
                ['append', 1, 2],
                ['append', 0, 1],
            ]);

            return {
                ...frame,
                answer: (answer: Record<string, unknown>) =>
                    frame.fileRequests.receive({requestId: 0, version: 1, ...answer} as unknown as FileAnswerType),
                button: frame.root.querySelector('button')!,
                getDetails: () => frame.events.flatMap(({detail}) => detail ?? []),
                label: frame.root.querySelector('span')!,
            };
        };

        it('asks for the file by a click on a part of the button and says that it is busy', () => {
            const {button, events, fileMessages, getTypes, label} = drawSaveButton();

            fireEvent.click(label);

            expect(fileMessages).toEqual([{...REQUEST, requestId: 0}]);
            expect(getTypes()).toEqual([
                ['click', 2],
                ['file', 1],
            ]);
            expect(events[1].detail).toEqual({state: 'busy'});
            expect(events.every(isEventMessage)).toBe(true);
            expect(button.getAttributeNames()).not.toContain('savedfile');
        });

        it('does nothing by a second click while it is busy, and asks again afterwards', () => {
            const {answer, button, fileMessages, getDetails} = drawSaveButton();

            fireEvent.click(button);
            fireEvent.click(button);

            answer({kind: 'fileProgress', percent: 50});

            fireEvent.click(button);

            expect(fileMessages).toHaveLength(1);

            answer({kind: 'fileReady'});

            fireEvent.click(button);

            expect(fileMessages).toHaveLength(2);
            expect(getDetails()).toEqual([{state: 'busy'}, {state: 'ready'}, {state: 'busy'}]);
        });

        it('tells the app why it failed', () => {
            const {answer, button, getDetails} = drawSaveButton();

            fireEvent.click(button);

            answer({canRetry: false, kind: 'fileFailed', message: 'The row does not exist'});

            expect(getDetails()).toEqual([
                {state: 'busy'},
                {canRetry: false, message: 'The row does not exist', state: 'failed'},
            ]);
        });

        it('asks for nothing by an event that no person caused or on a disabled button', () => {
            const {button, draw, fileMessages} = drawSaveButton();

            vi.mocked(isPersonEvent).mockReturnValue(false);

            fireEvent.click(button);

            vi.mocked(isPersonEvent).mockReturnValue(true);

            draw([['attributes', 1, {disabled: true, savedFile: JSON.stringify(SAVED_FILE)}]]);

            fireEvent(button, new MouseEvent('click', {bubbles: true}));

            expect(fileMessages).toEqual([]);
        });

        it('asks for nothing shortly after the app moved the focus to the button', () => {
            vi.useFakeTimers({toFake: ['performance']});
            vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(true);

            const {button, draw, fileMessages} = drawSaveButton();

            vi.advanceTimersByTime(1000);

            draw([['focus', 1]]);

            const focusedAt = performance.now();

            for (const [time, count] of [
                [focusedAt + 499, 0],
                [focusedAt + 500, 1],
            ]) {
                const event = createEvent.click(button);

                Object.defineProperty(event, 'timeStamp', {value: time});

                fireEvent(button, event);

                expect(fileMessages).toHaveLength(count);
            }
        });

        it('refuses a held key, so that one press asks once', () => {
            const {button} = drawSaveButton();

            expect(fireEvent.keyDown(button, {key: 'Enter'})).toBe(true);
            expect(fireEvent.keyDown(button, {key: 'Enter', repeat: true})).toBe(false);
        });

        it.each([
            ['text that is no JSON', '{'],
            ['an unknown field', JSON.stringify({...SAVED_FILE, purpose: 'SAVE'})],
            ['a row that is no id', JSON.stringify({...SAVED_FILE, rowId: {}})],
            ['an object', SAVED_FILE],
        ])('reports %s and asks for nothing', (_, savedFile) => {
            const {button, fileMessages, getErrors} = drawSaveButton({savedFile});

            fireEvent.click(button);

            expect(getErrors().map(({message}) => message)).toEqual([
                'The description of the saved file is not valid.',
            ]);
            expect(fileMessages).toEqual([]);
        });

        it('takes the attribute on a button only', () => {
            const frame = createEventFrame();

            const box = frame.drawElement('div', {savedFile: JSON.stringify(SAVED_FILE)});

            fireEvent.click(box);

            expect(frame.getErrors()).toHaveLength(1);
            expect(frame.fileMessages).toEqual([]);
        });

        it('goes on saving when the app removes the button, without an event', () => {
            const {answer, button, draw, fileMessages, getDetails} = drawSaveButton();

            fireEvent.click(button);

            draw([['remove', 1]]);

            answer({kind: 'fileReady'});

            expect(fileMessages).toHaveLength(1);
            expect(getDetails()).toEqual([{state: 'busy'}]);
        });

        it('cancels at the end of the app', () => {
            const {button, fileMessages, renderer} = drawSaveButton();

            fireEvent.click(button);

            renderer.end();

            expect(fileMessages.map(({kind}) => kind)).toEqual(['saveFile', 'cancelFile']);
        });
    });

    describe('an insertion into a field near its limit', () => {
        const LIMIT = 100_000;

        const drawField = (tag: string, length: number, attributes: object = {}) => {
            const frame = createEventFrame();

            const field = frame.drawElement(tag, {
                defaultValue: 'a'.repeat(length),
                ...attributes,
            }) as HTMLTextAreaElement;

            return {
                ...frame,
                field,
                insert: (data: null | string, inputType = 'insertText', init: InputEventInit = {}) =>
                    fireEvent(
                        field,
                        new InputEvent('beforeinput', {bubbles: true, cancelable: true, data, inputType, ...init})
                    ),
            };
        };

        it.each(['input', 'textarea'])('is refused as a whole above it in an element %s', (tag) => {
            const {events, field, getErrors, insert} = drawField(tag, LIMIT - 2);

            field.setSelectionRange(5, 5);

            expect(insert('bc')).toBe(true);
            expect(insert('bcd')).toBe(false);
            expect(insert('bcd', 'insertFromPaste')).toBe(false);
            expect(insert('bcd', 'insertFromDrop')).toBe(false);

            expect(field).toHaveValue('a'.repeat(LIMIT - 2));
            expect(field.readOnly).toBe(false);
            expect(events).toEqual([]);
            expect(getErrors()).toEqual([
                {
                    kind: 'renderError',
                    message: 'A field can have at most 100000 characters. The longer text was not inserted.',
                    op: 'input',
                    version: 1,
                },
            ]);
        });

        it('may replace the selected text, except by a drop', () => {
            const {field, insert} = drawField('textarea', LIMIT);

            field.setSelectionRange(10, 13);

            expect(insert('bcd')).toBe(true);
            expect(insert('bcde')).toBe(false);
            expect(insert('b', 'insertFromDrop')).toBe(false);
        });

        it('counts a line break as the field does', () => {
            const {insert} = drawField('textarea', LIMIT - 1);

            expect(insert(null, 'insertLineBreak')).toBe(true);
            expect(insert('\r\n', 'insertFromPaste')).toBe(true);
            expect(insert('\r\n\r\n', 'insertFromPaste')).toBe(false);

            expect(drawField('textarea', LIMIT).insert(null, 'insertLineBreak')).toBe(false);
        });

        it('reads a text that comes only with the data of a paste', () => {
            const {field, getErrors} = drawField('textarea', LIMIT);

            const event = new InputEvent('beforeinput', {
                bubbles: true,
                cancelable: true,
                inputType: 'insertFromPaste',
            });

            Object.defineProperty(event, 'dataTransfer', {value: {getData: () => 'b'}});

            expect(fireEvent(field, event)).toBe(false);
            expect(getErrors()).toHaveLength(1);
        });

        it('leaves deleting, undoing and composing alone', () => {
            const {getErrors, insert} = drawField('textarea', LIMIT);

            expect(insert(null, 'deleteContentBackward')).toBe(true);
            expect(insert(null, 'historyUndo')).toBe(true);
            expect(insert('b', 'insertCompositionText', {cancelable: false})).toBe(true);
            expect(getErrors()).toEqual([]);
        });

        it('lets a field that is too long become shorter', () => {
            const {field, insert} = drawField('textarea', LIMIT);

            field.value = 'a'.repeat(LIMIT + 50);

            field.setSelectionRange(0, 10);

            expect(insert('bc')).toBe(true);

            field.setSelectionRange(0, 1);

            expect(insert('bc')).toBe(false);
        });

        it('is left to the browser where the app asks for fewer characters', () => {
            expect(drawField('textarea', 5, {maxLength: 10}).insert('b'.repeat(LIMIT))).toBe(true);
            expect(drawField('input', 5, {maxLength: 10, type: 'number'}).insert('1'.repeat(LIMIT + 1))).toBe(false);
            expect(drawField('textarea', 5, {maxLength: LIMIT + 1}).insert('b'.repeat(LIMIT))).toBe(false);
        });
    });
});
