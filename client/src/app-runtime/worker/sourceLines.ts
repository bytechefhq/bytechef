import * as React from 'react';

type CreateElementType = (...elementArguments: unknown[]) => React.ReactElement;

const MAXIMUM_LINE = 1_000_000;

const lines = new WeakMap<object, number>();

let isNotingLines = false;

export function createReactWithLines(): typeof React {
    const createElement = React.createElement as CreateElementType;
    const cloneElement = React.cloneElement as CreateElementType;

    isNotingLines = true;

    const reactWithLines = {
        ...React,
        cloneElement: (...elementArguments: unknown[]) => {
            const clonedElement = cloneElement(...elementArguments);

            noteLine(clonedElement, getLine((elementArguments[0] as React.ReactElement).props));

            return clonedElement;
        },
        createElement: (...elementArguments: unknown[]) => {
            const element = createElement(...elementArguments);

            noteLine(element, readLine(elementArguments[1]));

            return element;
        },
    };

    return {...reactWithLines, default: reactWithLines} as unknown as typeof React;
}

export function getLine(props: unknown) {
    return typeof props === 'object' && props !== null ? lines.get(props) : undefined;
}

export function hasLines() {
    return isNotingLines;
}

function noteLine({props}: React.ReactElement, line: number | undefined) {
    if (line !== undefined) {
        lines.set(props as object, line);
    }
}

function readLine(config: unknown) {
    const source = (config as {__source?: {lineNumber?: unknown}} | null | undefined)?.__source;

    const line = source?.lineNumber;

    return Number.isSafeInteger(line) && (line as number) > 0 && (line as number) <= MAXIMUM_LINE
        ? (line as number)
        : undefined;
}
