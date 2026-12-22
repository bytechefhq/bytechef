import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';

const ORGANIZATION_TEMPLATE_NOT_FOUND_ERROR_CODE = 'error.project.115';

const TEMPLATE_PAGE_GRAPHQL_FIELDS = new Set(['projectTemplate', 'workflowTemplate']);

interface GraphQlErrorI {
    extensions?: {errorCode?: string};
    path?: Array<string | number>;
}

export function isInlineOrganizationTemplateGraphQlError(error: GraphQlErrorI): boolean {
    return (
        error.extensions?.errorCode === ORGANIZATION_TEMPLATE_NOT_FOUND_ERROR_CODE &&
        TEMPLATE_PAGE_GRAPHQL_FIELDS.has(String(error.path?.[0] ?? ''))
    );
}

export function isOrganizationTemplateNotFoundError(error: unknown): boolean {
    return (
        error instanceof GraphQLResponseError &&
        (error.extensions?.classification === 'NOT_FOUND' ||
            error.errorCode === ORGANIZATION_TEMPLATE_NOT_FOUND_ERROR_CODE)
    );
}
