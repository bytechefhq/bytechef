import type {SourceElementI} from './sourceElements';

export interface SelectedPartI {
    column?: string;
    line: number;
    names: string[];
    parents: string[];
}

const CHAT_NAME_PATTERN = /(^|\.)Chat$/;
const MAXIMUM_NAMES = 3;
const MAXIMUM_PARENTS = 4;

export function describePart({column, names, parents}: SelectedPartI) {
    const text = [names.join(' or '), ...parents].join(' in ');

    return column ? `${text}, column "${column}"` : text;
}

export function findChatLine(elements: SourceElementI[]) {
    return elements.find(({name}) => CHAT_NAME_PATTERN.test(name))?.line;
}

export function findPart(elements: SourceElementI[], line: number, column?: string): SelectedPartI | undefined {
    const lineElements = elements.filter((element) => element.line === line);

    if (lineElements.length === 0) {
        return undefined;
    }

    const names = [...new Set(lineElements.map(({name}) => name))].slice(0, MAXIMUM_NAMES);
    const parents: string[] = [];

    let parentIndex = lineElements[0].parent;

    while (parentIndex !== undefined && parents.length < MAXIMUM_PARENTS) {
        const {name, parent}: SourceElementI = elements[parentIndex];

        parents.push(name);

        parentIndex = parent;
    }

    return {...(column !== undefined && {column}), line, names, parents};
}
