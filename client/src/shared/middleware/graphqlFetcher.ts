import {getCookie} from '@/shared/util/cookie-utils';

import {endpointUrl, fetchParams} from './config';

export type GraphQLErrorExtensionsType = Record<string, unknown>;

interface GraphQLResponseErrorBodyI {
    extensions?: GraphQLErrorExtensionsType;
    message?: string;
}

export class GraphQLResponseError extends Error {
    readonly errorCode: string | undefined;
    readonly extensions?: GraphQLErrorExtensionsType;

    constructor(message: string, extensions?: GraphQLErrorExtensionsType) {
        super(message);

        const errorCode = extensions?.errorCode;

        this.errorCode = typeof errorCode === 'string' ? errorCode : undefined;
        this.extensions = extensions;
        this.name = 'GraphQLResponseError';
    }
}

export class GraphQLHttpError extends Error {
    readonly status: number;

    constructor(status: number) {
        super(`GraphQL request failed with status ${status}`);

        this.name = 'GraphQLHttpError';
        this.status = status;
    }
}

const toGraphQLResponseError = (error: GraphQLResponseErrorBodyI) =>
    new GraphQLResponseError(error.message ?? '', error.extensions);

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
                throw toGraphQLResponseError(serverError);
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
