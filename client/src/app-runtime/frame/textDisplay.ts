import {FONT_TAGS, INLINE_TAGS, MAXIMUM_FIELD_LENGTH} from './allowlist';
import {type ElementNodeI, type FlowI, type NodeType, type TextNodeI, isElementNode} from './nodes';
import {DIRECTION_BREAK, LINE_BREAK, type ShownTextI, hasRightToLeftText, toShownText} from './shownText';

import type {BudgetsType} from './budgets';
import type {DomFunctionsType} from './domFunctions';

interface PlaceI {
    font: string;
    inlineDepth: number;
    isConnected: boolean;
    root: ElementNodeI | null;
}

const CHARACTERS_PER_WORK = 10;
const MAXIMUM_BROKEN_CHARACTERS = 100_000;
const MAXIMUM_BROKEN_SELECTORS = 100;
const MAXIMUM_BROKEN_SHAPED_CHARACTERS = 5000;
const MAXIMUM_EDGE_CHANGES = 200;
const MAXIMUM_EDGE_LENGTH = 5000;
const MAXIMUM_FLOW_LENGTH = 25_000;
const MAXIMUM_FONTS = 200;
const MAXIMUM_INLINE_DEPTH = 10;
const MAXIMUM_RETRIES = 100;
const SHOWN_ATTRIBUTES = ['label', 'placeholder'];
const TEXT_TAGS = ['input', 'optgroup', 'option', 'textarea'];

export function createTextDisplay(
    dom: DomFunctionsType,
    budgets: BudgetsType,
    rootNode: ElementNodeI,
    refuse: (message: string) => void
) {
    const cutNodes = new Set<NodeType>();
    const fontCounts = new Map<string, number>();
    const waitingNodes = new Set<NodeType>();

    let areWordsWhole = false;
    let hasRightToLeft = false;
    let hasRoom = false;
    let isRightToLeftNext = false;

    const addFont = (font: string) => {
        const count = fontCounts.get(font) || 0;

        if (count === 0 && fontCounts.size === MAXIMUM_FONTS) {
            refuse(`The app uses more than ${MAXIMUM_FONTS} different fonts, so a text was left out.`);

            return false;
        }

        fontCounts.set(font, count + 1);

        return true;
    };

    const release = (node: NodeType) => {
        const {shown} = node;

        if (!shown) {
            return;
        }

        for (const {tallies} of shown.texts) {
            for (const [tally, amount] of tallies) {
                budgets.release(tally, amount);
            }
        }

        if (shown.flow) {
            changeFlow(shown.flow, shown.texts[0], -1);
        }

        const fontCount = fontCounts.get(shown.font)! - 1;

        if (fontCount > 0) {
            fontCounts.set(shown.font, fontCount);
        } else {
            fontCounts.delete(shown.font);
        }

        node.shown = undefined;
    };

    const take = (node: NodeType, shownText: ShownTextI) => {
        for (const [tally, amount] of shownText.tallies) {
            budgets.take(tally, amount);
        }

        node.shown!.texts.push(shownText);

        if (shownText.isCut) {
            cutNodes.add(node);
        }

        return shownText.text;
    };

    const showText = (textNode: TextNodeI, {inlineDepth, root}: PlaceI) => {
        const {flow} = root!;

        if (inlineDepth > MAXIMUM_INLINE_DEPTH) {
            refuse(`A text can be inside at most ${MAXIMUM_INLINE_DEPTH} inline elements, so one was left out.`);

            return '';
        }

        const hasBreaks = root!.tag !== 'option';

        const shownText = toShownText(textNode.fullText, budgets, {
            hasBreaks,
            hasRightToLeft,
            maximumLength: MAXIMUM_FLOW_LENGTH - flow.characters,
            refuse,
        });

        if (hasBreaks) {
            if (flow.edgeChanges + shownText.edgeChanges > MAXIMUM_EDGE_CHANGES) {
                separate(shownText, DIRECTION_BREAK);
            } else if (flow.edgeLength + shownText.edgeLength > MAXIMUM_EDGE_LENGTH) {
                separate(shownText, LINE_BREAK);
            }
        }

        textNode.shown!.flow = flow;

        changeFlow(flow, shownText, 1);

        return take(textNode, shownText);
    };

    const showElement = (elementNode: ElementNodeI, isShown: boolean) => {
        const showField = (text: string) =>
            isShown &&
            take(
                elementNode,
                toShownText(text, budgets, {
                    hasBreaks: false,
                    hasRightToLeft,
                    maximumLength: MAXIMUM_FIELD_LENGTH,
                    refuse,
                })
            );

        for (const name of SHOWN_ATTRIBUTES) {
            const text = elementNode.attributes.get(name);

            if (text) {
                dom.setAttribute(elementNode.node, name, showField(text) || '');
            }
        }

        elementNode.shownValue = showField(elementNode.fullValue || '') || '';
    };

    const show = (node: NodeType) => {
        const place = readPlace(node, rootNode);

        if (!place.isConnected || !budgets.work(place.font.length / CHARACTERS_PER_WORK)) {
            return;
        }

        const isShown = measureTexts(node) > 0 && addFont(place.font);

        if (isShown) {
            node.shown = {font: place.font, texts: []};
        }

        if (isElementNode(node)) {
            showElement(node, isShown);

            return;
        }

        const text = isShown ? showText(node, place) : '';

        if (node.writtenText !== text) {
            node.writtenText = text;

            dom.textData.write(node.node, text);
        }
    };

    const showNodes = (shownNodes: NodeType[]) => {
        const previousCounts = shownNodes.map(countShownCharacters);

        for (const node of shownNodes) {
            cutNodes.delete(node);

            release(node);
        }

        shownNodes.forEach((node, index) => {
            if (!budgets.isExceeded()) {
                show(node);

                hasRoom ||= countShownCharacters(node) < previousCounts[index];
            }
        });
    };

    const updateBreaks = () => {
        const areWordsWholeNext =
            budgets.getTaken('characters') > MAXIMUM_BROKEN_CHARACTERS ||
            budgets.getTaken('shapedCharacters') > MAXIMUM_BROKEN_SHAPED_CHARACTERS ||
            budgets.getTaken('variationSelectors') > MAXIMUM_BROKEN_SELECTORS;

        if (areWordsWhole !== areWordsWholeNext) {
            areWordsWhole = areWordsWholeNext;

            dom.setAttribute(rootNode.node, 'class', areWordsWhole ? 'app-whole-words' : '');
        }
    };

    const workOnTexts = (node: NodeType) => budgets.work(1 + measureTexts(node) / CHARACTERS_PER_WORK);

    return {
        add: (node: NodeType) => {
            isRightToLeftNext ||= !hasRightToLeft && isElementNode(node) && node.attributes.get('dir') === 'rtl';

            if (!isElementNode(node) || TEXT_TAGS.includes(node.tag)) {
                waitingNodes.add(node);
            }
        },
        forget: (node: NodeType) => {
            hasRoom ||= node.shown !== undefined;

            release(node);

            cutNodes.delete(node);
            waitingNodes.delete(node);
        },
        show: (nodes: ReadonlyMap<number, NodeType>) => {
            for (const node of waitingNodes) {
                if (!workOnTexts(node)) {
                    return;
                }

                isRightToLeftNext ||= !hasRightToLeft && listTexts(node).some(hasRightToLeftText);
            }

            if (isRightToLeftNext) {
                hasRightToLeft = true;
                isRightToLeftNext = false;

                for (const node of nodes.values()) {
                    if (!waitingNodes.has(node)) {
                        if (!workOnTexts(node)) {
                            return;
                        }

                        waitingNodes.add(node);
                    }
                }
            }

            showNodes([...waitingNodes]);

            waitingNodes.clear();

            if (hasRoom) {
                showNodes([...cutNodes].slice(0, MAXIMUM_RETRIES).filter(workOnTexts));

                hasRoom = false;
            }

            updateBreaks();
        },
    };
}

function changeFlow(flow: FlowI, {edgeChanges, edgeLength, tallies}: ShownTextI, sign: number) {
    const [[, characterCount]] = tallies;

    flow.characters += sign * characterCount;
    flow.edgeChanges += sign * edgeChanges;
    flow.edgeLength += sign * edgeLength;
}

function countShownCharacters({shown}: NodeType) {
    return shown ? shown.texts.reduce((sum, {tallies: [[, characterCount]]}) => sum + characterCount, 0) : 0;
}

function listTexts(node: NodeType) {
    return isElementNode(node)
        ? [node.fullValue || '', ...SHOWN_ATTRIBUTES.map((name) => node.attributes.get(name) || '')]
        : [node.fullText];
}

function measureTexts(node: NodeType) {
    return listTexts(node).reduce((sum, text) => sum + text.length, 0);
}

function readPlace(node: NodeType, rootNode: ElementNodeI): PlaceI {
    const fonts: string[] = [];

    let elementNode: ElementNodeI | null = isElementNode(node) ? node : node.parent;
    let inlineDepth = 0;
    let lastNode: NodeType = node;
    let root: ElementNodeI | null = null;

    while (elementNode) {
        const {fontStyle, parent, tag} = elementNode;

        if (FONT_TAGS.has(tag) || fontStyle) {
            fonts.push(`${FONT_TAGS.has(tag) ? tag : ''} ${fontStyle}`);
        }

        if (!root) {
            if (INLINE_TAGS.has(tag)) {
                inlineDepth++;
            } else {
                root = elementNode;
            }
        }

        lastNode = elementNode;
        elementNode = parent;
    }

    return {font: fonts.join('|'), inlineDepth, isConnected: lastNode === rootNode, root};
}

function separate(shownText: ShownTextI, separator: string) {
    shownText.edgeChanges = separator === DIRECTION_BREAK ? 0 : shownText.edgeChanges;
    shownText.edgeLength = 0;
    shownText.text = separator + shownText.text + separator;
}
