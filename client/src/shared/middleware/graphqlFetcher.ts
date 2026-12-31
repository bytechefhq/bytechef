import {getCookie} from '@/shared/util/cookie-utils';

import {endpointUrl, fetchParams} from './config';

export type GraphQLErrorExtensionsType = Record<string, unknown>;

interface GraphQLResponseErrorBodyI {
    extensions?: GraphQLErrorExtensionsType;
    message?: string;
}

interface GraphQlRequestErrorOptionsI {
    classification?: string;
    status?: number;
}

export class GraphQlRequestError extends Error {
    classification?: string;
    status?: number;

    constructor(message: string, {classification, status}: GraphQlRequestErrorOptionsI = {}) {
        super(message);

        this.classification = classification;
        this.name = 'GraphQlRequestError';
        this.status = status;
    }
}

export class GraphQLResponseError extends GraphQlRequestError {
    readonly errorCode: string | undefined;
    readonly extensions?: GraphQLErrorExtensionsType;

    constructor(message: string, extensions?: GraphQLErrorExtensionsType, status?: number) {
        const classification = extensions?.classification;

        super(message, {classification: typeof classification === 'string' ? classification : undefined, status});

        const errorCode = extensions?.errorCode;

        this.errorCode = typeof errorCode === 'string' ? errorCode : undefined;
        this.extensions = extensions;
        this.name = 'GraphQLResponseError';
    }
}

export class GraphQLHttpError extends GraphQlRequestError {
    constructor(status: number) {
        super(`GraphQL request failed with status ${status}`, {status});

        this.name = 'GraphQLHttpError';
    }
}

const toGraphQLResponseError = (error: GraphQLResponseErrorBodyI, status?: number) =>
    new GraphQLResponseError(error.message ?? '', error.extensions, status);

interface FetcherOptionsI {
    signal?: AbortSignal;
}

const IGNORED_TOKEN_PATTERN = /"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|#[^\n]*/g;

const OPERATION_HEADER_PATTERN = /^\s*(?:query|mutation|subscription)\s+(\w+)/;

export const USER_GRAPHQL_OPERATION_NAMES: ReadonlySet<string> = new Set([
    'authorities',
    'createIdentityProvider',
    'deleteIdentityProvider',
    'deleteUser',
    'generateIdentityProviderScimKey',
    'identityProvider',
    'identityProviders',
    'inviteUser',
    'revokeIdentityProviderScimKey',
    'scimGroups',
    'updateIdentityProvider',
    'updateUser',
    'users',
]);

export function getOperationNames(document: string): string[] {
    const strippedDocument = document.replace(IGNORED_TOKEN_PATTERN, ' ');
    const operationNames: string[] = [];

    let braceDepth = 0;
    let definitionStart = 0;
    let parenthesisDepth = 0;

    for (let index = 0; index < strippedDocument.length; index++) {
        const character = strippedDocument[index];

        if (character === '(') {
            parenthesisDepth++;
        } else if (character === ')') {
            parenthesisDepth--;
        } else if (parenthesisDepth > 0) {
            continue;
        } else if (character === '{') {
            if (braceDepth === 0) {
                const operationName = OPERATION_HEADER_PATTERN.exec(strippedDocument.slice(definitionStart, index))?.[1];

                if (operationName) {
                    operationNames.push(operationName);
                }
            }

            braceDepth++;
        } else if (character === '}') {
            braceDepth--;

            if (braceDepth === 0) {
                definitionStart = index + 1;
            }
        }
    }

    return operationNames;
}

function getSchemaHeaders(query: string): Record<string, string> {
    const operationNames = getOperationNames(query);

    if (
        operationNames.length > 0 &&
        operationNames.every((operationName) => USER_GRAPHQL_OPERATION_NAMES.has(operationName))
    ) {
        return {'X-ByteChef-GraphQL-Schema': 'user'};
    }

    return {};
}

export function fetcher<TData, TVariables>(
    query: string | {toString(): string},
    variables?: TVariables,
    options?: FetcherOptionsI,
) {
    return async (): Promise<TData> => {
        const res = await fetch(endpointUrl as string, {
            method: 'POST',
            ...fetchParams,
            signal: options?.signal,
            body: JSON.stringify({query: query.toString(), variables}),
            headers: {
                ...fetchParams.headers,
                ...getSchemaHeaders(query.toString()),
                'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || '',
            },
        });

        if (!res.ok) {
            const errorJson = await res.json().catch(() => null);
            const serverError: GraphQLResponseErrorBodyI | undefined = errorJson?.errors?.[0];

            if (serverError?.message) {
                throw toGraphQLResponseError(serverError, res.status);
            }

            throw new GraphQLHttpError(res.status);
        }

        const json = await res.json();

        if (json.errors) {
            throw toGraphQLResponseError(json.errors[0]);
        }

        return json.data;
    };
}
