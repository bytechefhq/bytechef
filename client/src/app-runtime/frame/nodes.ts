import type {TallyType} from './budgets';

interface NodeI {
    node: Node;
    nodeId: number;
    parent: ElementNodeI | null;
    textLength: number;
}

export interface ElementNodeI extends NodeI {
    attributes: ReadonlyMap<string, string>;
    children: Set<NodeType>;
    hasValues: boolean;
    height: number;
    lastSequence: number;
    node: HTMLElement;
    style: string;
    tag: string;
    tallies: [tally: TallyType, amount: number][];
    wantedChecked?: boolean;
    wantedValue?: string | string[];
}

export interface TextNodeI extends NodeI {
    node: Text;
}

export type NodeType = ElementNodeI | TextNodeI;

export function createElementNode(nodeId: number, node: HTMLElement, tag: string): ElementNodeI {
    return {
        attributes: new Map(),
        children: new Set(),
        hasValues: false,
        height: 1,
        lastSequence: 0,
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
