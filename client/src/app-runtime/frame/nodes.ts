import {getLayoutFactor} from './layoutCost';

import type {TallyType} from './budgets';
import type {ShownTextI} from './shownText';

export interface FlowI {
    characters: number;
    edgeChanges: number;
    edgeLength: number;
}

interface ShownI {
    flow?: FlowI;
    font: string;
    texts: ShownTextI[];
}

interface NodeI {
    node: Node;
    nodeId: number;
    parent: ElementNodeI | null;
    shown?: ShownI;
    textLength: number;
}

export interface ElementNodeI extends NodeI {
    attributes: ReadonlyMap<string, string>;
    childHeights: number[];
    children: Set<NodeType>;
    childrenCost: number;
    flow: FlowI;
    fontStyle: string;
    fullValue?: string;
    hasValues: boolean;
    height: number;
    lastSequence: number;
    layoutFactor: number;
    node: HTMLElement;
    shownValue?: string;
    style: string;
    tag: string;
    tallies: [tally: TallyType, amount: number][];
    wantedChecked?: boolean;
    wantedValue?: string | string[];
}

export interface TextNodeI extends NodeI {
    fullText: string;
    node: Text;
    writtenText: string;
}

export type NodeType = ElementNodeI | TextNodeI;

export function createElementNode(nodeId: number, node: HTMLElement, tag: string): ElementNodeI {
    return {
        attributes: new Map(),
        childHeights: [],
        children: new Set(),
        childrenCost: 0,
        flow: {characters: 0, edgeChanges: 0, edgeLength: 0},
        fontStyle: '',
        hasValues: false,
        height: 1,
        lastSequence: 0,
        layoutFactor: getLayoutFactor(tag, '', []),
        node,
        nodeId,
        parent: null,
        style: '',
        tag,
        tallies: [],
        textLength: 0,
    };
}

export function findPart(elementNode: ElementNodeI, tag: string): ElementNodeI | undefined {
    for (let node: ElementNodeI | null = elementNode; node; node = node.parent) {
        if (node.tag === tag) {
            return node;
        }
    }

    return undefined;
}

export function getHeight(node: NodeType) {
    return isElementNode(node) ? node.height : 0;
}

export function isElementNode(node: NodeType): node is ElementNodeI {
    return 'children' in node;
}

export function listNodes(topNode: NodeType) {
    const foundNodes = [topNode];

    for (const node of foundNodes) {
        if (isElementNode(node)) {
            for (const child of node.children) {
                foundNodes.push(child);
            }
        }
    }

    return foundNodes;
}

export function measureText(measuredNodes: NodeType[]) {
    return measuredNodes.reduce((sum, node) => sum + node.textLength, 0);
}

export function replaceChildHeight(parent: ElementNodeI, previousHeight: number, nextHeight: number) {
    let previous = previousHeight;
    let next = nextHeight;

    for (let node: ElementNodeI | null = parent; node && previous !== next; node = node.parent) {
        const {childHeights, height} = node;

        if (previous > 0) {
            childHeights[previous]--;
        }

        if (next > 0) {
            childHeights[next] = (childHeights[next] || 0) + 1;
        }

        while (childHeights.length > 0 && !childHeights[childHeights.length - 1]) {
            childHeights.pop();
        }

        node.height = Math.max(1, childHeights.length);

        previous = height;
        next = node.height;
    }
}
