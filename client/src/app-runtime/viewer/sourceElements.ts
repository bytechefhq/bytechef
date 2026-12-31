import type {Program} from 'acorn';

export interface SourceElementI {
    line: number;
    name: string;
    parent?: number;
}

interface NodeI {
    [name: string]: unknown;
    start: number;
    type: string;
}

const MAXIMUM_ELEMENTS = 5000;
const NAME_PATTERN = /^[A-Za-z_$][\w$-]*(\.[A-Za-z_$][\w$]*)*$/;

export function readElements(program: Program, code: string) {
    const elements: SourceElementI[] = [];
    const lineStarts = getLineStarts(code);

    const waiting: {parent?: number; value: unknown}[] = [{value: program}];

    while (waiting.length > 0 && elements.length < MAXIMUM_ELEMENTS) {
        const {parent, value} = waiting.pop()!;

        let nextParent = parent;

        if (isNode(value) && value.type === 'JSXElement') {
            const name = getName((value.openingElement as NodeI).name as NodeI);

            if (NAME_PATTERN.test(name)) {
                nextParent = elements.length;

                elements.push({
                    line: findLine(lineStarts, value.start),
                    name,
                    ...(parent !== undefined && {parent}),
                });
            }
        }

        for (const child of getChildren(value).reverse()) {
            waiting.push({parent: nextParent, value: child});
        }
    }

    return elements;
}

function findLine(lineStarts: number[], position: number) {
    let first = 0;
    let last = lineStarts.length - 1;

    while (first < last) {
        const middle = Math.ceil((first + last) / 2);

        if (lineStarts[middle] <= position) {
            first = middle;
        } else {
            last = middle - 1;
        }
    }

    return first + 1;
}

function getChildren(value: unknown): unknown[] {
    if (Array.isArray(value)) {
        return [...value];
    }

    return isNode(value) ? Object.values(value).filter((child) => Array.isArray(child) || isNode(child)) : [];
}

function getLineStarts(code: string) {
    const lineStarts = [0];

    for (let index = code.indexOf('\n'); index !== -1; index = code.indexOf('\n', index + 1)) {
        lineStarts.push(index + 1);
    }

    return lineStarts;
}

function getName({name, object, property, type}: NodeI): string {
    return type === 'JSXMemberExpression' ? `${getName(object as NodeI)}.${getName(property as NodeI)}` : String(name);
}

function isNode(value: unknown): value is NodeI {
    return typeof value === 'object' && value !== null && 'type' in value && typeof value.type === 'string';
}
