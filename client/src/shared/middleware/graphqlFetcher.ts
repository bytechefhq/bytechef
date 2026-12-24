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
