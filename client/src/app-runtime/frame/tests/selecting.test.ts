import {fireEvent} from '@testing-library/dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {captureDomFunctions} from '../domFunctions';
import {listenToEvents} from '../events';
import {createSelecting} from '../selecting';
import {createTestRenderer} from './testRenderer';

import type {EventMessageI} from '../../worker/protocol';
import type {FrameLocatedMessageI} from '../frameProtocol';

const POINT = {x: 5, y: 6};

describe('createSelecting', () => {
    let answers: FrameLocatedMessageI[];
    let events: EventMessageI[];
    let pointedElement: Element | null;
    let questions: [questionId: number, nodeId: number][];
    let root: HTMLElement;
    let selecting: ReturnType<typeof createSelecting>;

    const answer = (line: unknown, column?: unknown, requestId: unknown = questions.at(-1)![0]) =>
        selecting.receive({column, line, requestId});

    const locate = (target: object, requestId = 1) =>
        selecting.locate({kind: 'locate', requestId, version: 1, withLine: true, ...target});

    beforeEach(() => {
        Object.defineProperty(Document.prototype, 'elementFromPoint', {
            configurable: true,
            value: () => pointedElement,
            writable: true,
        });

        vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(function (this: Element) {
            const size = this.id.includes('empty') ? 0 : 20;

            return {bottom: 30, height: size, left: 10, right: 30, top: 10, width: size} as DOMRect;
        });

        answers = [];
        events = [];
        pointedElement = null;
        questions = [];

        const testRenderer = createTestRenderer();

        ({root} = testRenderer);

        const {draw, renderer} = testRenderer;

        draw([
            ['create', 1, 'section'],
            ['create', 2, 'button'],
            ['attributes', 2, {disabled: true}],
            ['create', 3, 'b'],
            ['attributes', 3, {id: 'empty'}],
            ['create', 4, 'i'],
            ['createText', 5, 'text'],
            ['append', 4, 5],
            ['append', 1, 2],
            ['append', 1, 3],
            ['append', 1, 4],
            ['append', 0, 1],
        ]);

        selecting = createSelecting(
            captureDomFunctions(),
            root,
            renderer,
            (questionId, nodeId) => questions.push([questionId, nodeId]),
            (message) => answers.push(message)
        );

        listenToEvents(root, renderer, (message) => events.push(message), vi.fn(), selecting.isOn);

        selecting.change(true);
    });

    afterEach(() => {
        vi.restoreAllMocks();

        Reflect.deleteProperty(Document.prototype, 'elementFromPoint');

        document.body.replaceChildren();
    });

    it('answers a hover alone, with the rectangle only', () => {
        pointedElement = root.querySelector('button');

        locate({point: POINT, withLine: false});

        expect(questions).toEqual([]);
        expect(answers).toEqual([
            {kind: 'located', rect: {height: 20, width: 20, x: 10, y: 10}, requestId: 1, version: 1},
        ]);
    });

    it('asks the worker about the element at a point, also when it is disabled', () => {
        pointedElement = root.querySelector('button');

        locate({point: POINT});

        expect(questions).toEqual([[1, 2]]);
        expect(answer(7, 'status')).toBe(true);
        expect(answers).toMatchObject([{column: 'status', line: 7, rect: {x: 10}, requestId: 1}]);
    });

    it('answers a point beside the app without a rectangle', () => {
        locate({point: POINT});

        expect(answers).toEqual([{kind: 'located', requestId: 1, version: 1}]);
    });

    it('takes only the answer to its open question', () => {
        pointedElement = root.querySelector('i');

        expect(answer(7, undefined, 0)).toBe(false);

        locate({point: POINT}, 1);
        locate({point: POINT}, 2);

        expect(answer(7, undefined, 1)).toBe(false);
        expect(answer(8, undefined, 2)).toBe(true);
        expect(answer(9, undefined, 2)).toBe(false);
        expect(answers).toMatchObject([{line: 8, requestId: 2}]);
    });

    it.each([[0], [-1], [1.5], [1_000_001], ['7'], [{}], [undefined]])('leaves out the line %s', (line) => {
        pointedElement = root.querySelector('i');

        locate({point: POINT});
        answer(line, 'status');

        expect(answers[0]).not.toHaveProperty('line');
        expect(answers[0]).not.toHaveProperty('column');
    });

    it.each([['a b'], ['a'.repeat(65)], [7], ['<b>']])('leaves out the column %s', (column) => {
        pointedElement = root.querySelector('i');

        locate({point: POINT});
        answer(7, column);

        expect(answers[0].line).toBe(7);
        expect(answers[0]).not.toHaveProperty('column');
    });

    it('steps through the elements that have a size and passes over the same place', () => {
        locate({step: 'next'}, 1);
        answer(3);
        locate({step: 'next'}, 2);
        answer(3);
        answer(4);

        expect(questions.map(([, nodeId]) => nodeId)).toEqual([1, 2, 4]);
        expect(answers.map(({line, requestId}) => [requestId, line])).toEqual([
            [1, 3],
            [2, 4],
        ]);

        locate({step: 'next'}, 3);

        expect(answers.at(-1)).toEqual({kind: 'located', requestId: 3, version: 1});

        locate({step: 'previous'}, 4);

        expect(questions.at(-1)![1]).toBe(2);
    });

    it('goes to the first and the last element', () => {
        locate({step: 'last'});

        expect(questions.at(-1)![1]).toBe(4);

        answer(4);
        locate({step: 'first'});

        expect(questions.at(-1)![1]).toBe(1);
    });

    it('sends no events to the app while selecting', () => {
        const element = root.querySelector('i')!;

        expect(fireEvent.click(element)).toBe(false);
        expect(fireEvent.focusOut(element)).toBe(true);
        expect(events).toEqual([]);

        selecting.change(false);
        fireEvent.click(element);

        expect(events).toMatchObject([{type: 'click'}]);
    });

    it('does nothing when the person does not select', () => {
        selecting.change(false);

        locate({point: POINT});
        locate({step: 'next'});

        expect(answers).toEqual([]);
        expect(questions).toEqual([]);
    });

    it('scrolls the nearest part that can move', () => {
        const section = root.querySelector('section')!;

        section.style.overflowY = 'auto';
        pointedElement = root.querySelector('i');

        selecting.scroll({deltaX: 0, deltaY: 40, kind: 'scroll', version: 1, ...POINT});

        expect(section.scrollTop).toBe(40);
    });
});
