import {type LocatedMessageI, PROTOCOL_VERSION} from '../worker/protocol';
import {type ElementNodeI} from './nodes';
import {scrollAtPoint, scrollInsideFrame} from './scrolling';

import type {DomFunctionsType} from './domFunctions';
import type {FrameLocatedMessageI, LocateElementMessageI, ScrollMessageI, StepType} from './frameProtocol';
import type {RendererType} from './renderer';

type PlaceType = Pick<LocatedMessageI, 'column' | 'line'>;

interface QuestionI {
    elementNode: ElementNodeI;
    findNext?: () => ElementNodeI | undefined;
    questionId: number;
    requestId: number;
}

const COLUMN_PATTERN = /^[A-Za-z_]\w{0,63}$/;
const MAXIMUM_LINE = 1_000_000;
const MAXIMUM_STEPS = 200;

export function createSelecting(
    dom: DomFunctionsType,
    root: HTMLElement,
    renderer: RendererType,
    askWorker: (questionId: number, nodeId: number) => void,
    post: (message: FrameLocatedMessageI) => void
) {
    let currentNode: ElementNodeI | undefined;
    let currentPlace: PlaceType = {};
    let isOn = false;
    let lastQuestionId = 0;
    let question: QuestionI | undefined;

    return {
        change: (isSelecting: boolean) => {
            currentNode = undefined;
            currentPlace = {};
            isOn = isSelecting;
            question = undefined;
        },
        isAsking: () => question !== undefined,
        isOn: () => isOn,
        locate: ({point, requestId, step, withLine}: LocateElementMessageI) => {
            question = undefined;

            if (!isOn) {
                return;
            }

            if (step) {
                const findNext = createStep(step);

                ask(requestId, findNext(), findNext);

                return;
            }

            const elementNode = point && renderer.findElement(dom.elementFromPoint(document, point.x, point.y));

            if (withLine) {
                ask(requestId, elementNode);
            } else {
                answer(requestId, elementNode);
            }
        },
        receive: (message: Record<string, unknown>) => {
            if (!question || message.requestId !== question.questionId) {
                return false;
            }

            const {elementNode, findNext, requestId} = question;

            const place = readPlace(message);

            question = undefined;

            if (findNext && (place.line === undefined || isSamePlace(place, currentPlace))) {
                ask(requestId, findNext(), findNext);

                return true;
            }

            currentNode = elementNode;
            currentPlace = place;

            if (findNext) {
                scrollInsideFrame(dom, elementNode.node, 'nearest');
            }

            answer(requestId, elementNode, place);

            return true;
        },
        scroll: ({deltaX, deltaY, x, y}: ScrollMessageI) => {
            if (isOn) {
                scrollAtPoint(dom, dom.elementFromPoint(document, x, y), deltaX, deltaY);
            }
        },
    };

    function answer(requestId: number, elementNode: ElementNodeI | undefined, place: PlaceType = {}) {
        const message: FrameLocatedMessageI = {...place, kind: 'located', requestId, version: PROTOCOL_VERSION};

        if (elementNode) {
            const {height, left, top, width} = dom.getBoundingClientRect(elementNode.node);

            message.rect = {height, width, x: left, y: top};
        }

        post(message);
    }

    function ask(requestId: number, elementNode: ElementNodeI | undefined, findNext?: () => ElementNodeI | undefined) {
        if (!elementNode) {
            answer(requestId, undefined);

            return;
        }

        question = {elementNode, findNext, questionId: ++lastQuestionId, requestId};

        askWorker(question.questionId, elementNode.nodeId);
    }

    function createStep(step: StepType) {
        const elements = [...dom.querySelectorAll(root, '*')];

        const direction = step === 'first' || step === 'next' ? 1 : -1;

        const startIndex = step === 'next' || step === 'previous' ? findCurrentIndex(elements) : -1;

        let index = startIndex === -1 && direction === -1 ? elements.length : startIndex;
        let stepCount = 0;

        if (step === 'first' || step === 'last') {
            currentPlace = {};
        }

        return () => {
            if (++stepCount > MAXIMUM_STEPS) {
                return undefined;
            }

            for (index += direction; index >= 0 && index < elements.length; index += direction) {
                const element = elements[index];

                const elementNode = renderer.findElement(element);

                if (elementNode?.node === element && hasSize(element)) {
                    return elementNode;
                }
            }

            return undefined;
        };
    }

    function findCurrentIndex(elements: Element[]) {
        return currentNode ? elements.indexOf(currentNode.node) : -1;
    }

    function hasSize(element: Element) {
        const {height, width} = dom.getBoundingClientRect(element);

        return height > 0 && width > 0;
    }
}

function isSamePlace(place: PlaceType, otherPlace: PlaceType) {
    return place.line === otherPlace.line && place.column === otherPlace.column;
}

function readPlace({column, line}: Record<string, unknown>): PlaceType {
    if (!Number.isSafeInteger(line) || (line as number) < 1 || (line as number) > MAXIMUM_LINE) {
        return {};
    }

    return {
        ...(typeof column === 'string' && COLUMN_PATTERN.test(column) && {column}),
        line: line as number,
    };
}
