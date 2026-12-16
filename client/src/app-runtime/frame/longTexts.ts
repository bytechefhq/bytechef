import {getDisplay, hasChildrenInBoxes} from './displays';
import {type ElementNodeI, type NodeType, type TextNodeI, isElementNode} from './nodes';

import type {DomFunctionsType} from './domFunctions';

interface TextRunsI {
    endLength: number;
    hasSpace: boolean;
    longestLength: number;
    startLength: number;
}

const MAXIMUM_RUN_LENGTH = 30_000;
const NOTE = 'This text is too long to show.';
const VALUE_TAGS = ['select', 'textarea'];

const SPACE_PATTERN = /[ \t\n\r]+/;

export function createLongTexts(
    dom: DomFunctionsType,
    rootNode: ElementNodeI,
    findNode: (node: Node) => NodeType | undefined,
    refuse: (message: string) => void
) {
    const textRuns = new WeakMap<TextNodeI, TextRunsI>();

    let hasNotes = false;
    let runLength = 0;

    const getTextRuns = (textNode: TextNodeI) => {
        const textRun = textRuns.get(textNode) || measureRuns(textNode.text);

        textRuns.set(textNode, textRun);

        return textRun;
    };

    const isTooLong = (textNode: TextNodeI) => {
        const {endLength, hasSpace, longestLength, startLength} = getTextRuns(textNode);

        if (Math.max(runLength + startLength, longestLength) > MAXIMUM_RUN_LENGTH) {
            refuse(`A text without a space can have at most ${MAXIMUM_RUN_LENGTH} characters in one block.`);

            hasNotes = true;
            runLength = 0;

            return true;
        }

        runLength = hasSpace ? endLength : runLength + startLength;

        return false;
    };

    const showText = (textNode: TextNodeI, isValue: boolean) => {
        const isReplaced = !isValue && isTooLong(textNode);

        if (textNode.isReplaced !== isReplaced) {
            textNode.isReplaced = isReplaced;

            dom.textData.write(textNode.node, isReplaced ? NOTE : textNode.text);
        }
    };

    const showElement = (elementNode: ElementNodeI, isInBoxes: boolean, isInValue: boolean) => {
        const {node: topNode, tag} = elementNode;

        const display = getDisplay(elementNode);
        const outerLength = runLength;

        const isBox = display === 'none' || (display !== 'contents' && (isInBoxes || display !== 'inline'));
        const isValue = isInValue || VALUE_TAGS.includes(tag);

        if (isBox) {
            runLength = 0;
        }

        for (let node = dom.firstChild.read(topNode); node; node = dom.nextSibling.read(node)) {
            const child = findNode(node);

            if (child && isElementNode(child)) {
                showElement(child, hasChildrenInBoxes(tag, display, isInBoxes), isValue);
            } else if (child) {
                showText(child, isValue);
            }
        }

        if (isBox) {
            runLength = display === 'none' ? outerLength : 0;
        }
    };

    return {
        forget: (textNode: TextNodeI) => {
            textRuns.delete(textNode);
        },
        show: (textLength: number) => {
            if (hasNotes || textLength > MAXIMUM_RUN_LENGTH) {
                hasNotes = false;

                showElement(rootNode, false, false);
            }
        },
    };
}

function measureRuns(text: string): TextRunsI {
    const lengths = text.split(SPACE_PATTERN).map((run) => run.length);

    return {
        endLength: lengths[lengths.length - 1],
        hasSpace: lengths.length > 1,
        longestLength: lengths.reduce((longest, length) => Math.max(longest, length), 0),
        startLength: lengths[0],
    };
}
