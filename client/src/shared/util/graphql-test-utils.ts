export type GraphQlResponderType = (variables: Record<string, unknown>) => unknown;

interface GraphQlRequestI {
    operationName: string;
    variables: Record<string, unknown>;
}

const OPERATION_NAME_PATTERN = /(?:query|mutation)\s+(\w+)/;

export const graphQlRequests: GraphQlRequestI[] = [];

let responders: Record<string, GraphQlResponderType> = {};

export const stubGraphQl = (nextResponders: Record<string, GraphQlResponderType>) => {
    graphQlRequests.length = 0;

    responders = nextResponders;
};

export const neverAnswer: GraphQlResponderType = () => new Promise(() => {});

export const stubbedFetcher = (query: {toString(): string}, variables: Record<string, unknown> = {}) => {
    return async () => {
        const operationName = OPERATION_NAME_PATTERN.exec(query.toString())?.[1] ?? '';

        graphQlRequests.push({operationName, variables});

        if (!responders[operationName]) {
            throw new Error(`No response for ${operationName}`);
        }

        return responders[operationName](variables);
    };
};
