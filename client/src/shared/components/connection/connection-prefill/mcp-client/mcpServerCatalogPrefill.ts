import {McpServerCatalogQuery} from '@/shared/middleware/graphql';

import {ConnectionPrefillI, ConnectionPrefillOptionI} from '../types';

export type McpServerCatalogEntryType = McpServerCatalogQuery['mcpServerCatalog'][number];

type McpServerCatalogHeaderType = NonNullable<McpServerCatalogEntryType['authentication']['headers']>[number];

export const MCP_CLIENT_COMPONENT_NAME = 'mcpClient';

const TRANSPORT_TYPES = ['httpStreamable', 'sse'];

const isBearerHeader = ({name, prefix}: McpServerCatalogHeaderType) =>
    name.toLowerCase() === 'authorization' && (!prefix || prefix.toLowerCase() === 'bearer');

const hasPredefinedApp = ({authentication, component}: McpServerCatalogEntryType, predefinedApps: string[]) =>
    authentication.type === 'oauth2' &&
    !authentication.dynamicClientRegistration &&
    !!authentication.authorizationUrl &&
    !!authentication.tokenUrl &&
    !!component &&
    predefinedApps.includes(component);

const signsInWithClientIdMetadataDocument = (entry: McpServerCatalogEntryType, predefinedApps: string[]) =>
    entry.authentication.type === 'oauth2' &&
    !entry.authentication.dynamicClientRegistration &&
    !!entry.authentication.clientIdMetadataDocument &&
    !hasPredefinedApp(entry, predefinedApps);

export function getMcpServerCatalogPrefill(
    entry: McpServerCatalogEntryType,
    predefinedApps: string[] = [],
    clientIdMetadataDocumentAvailable = false
): ConnectionPrefillI {
    const {authentication} = entry;

    const parameters: Record<string, string> = {url: entry.url};

    if (TRANSPORT_TYPES.includes(entry.transportType)) {
        parameters.transportType = entry.transportType;
    }

    if (authentication.type === 'oauth2') {
        if (
            authentication.dynamicClientRegistration ||
            (clientIdMetadataDocumentAvailable && signsInWithClientIdMetadataDocument(entry, predefinedApps))
        ) {
            return {authorizationType: 'OAUTH2_AUTHORIZATION_CODE_PKCE', credentialsRequired: false, parameters};
        }

        if (authentication.authorizationUrl) {
            parameters.authorizationUrl = authentication.authorizationUrl;
        }

        if (authentication.tokenUrl) {
            parameters.tokenUrl = authentication.tokenUrl;
        }

        if (authentication.scopes?.length) {
            parameters.scopes = authentication.scopes.join(',');
        }

        if (hasPredefinedApp(entry, predefinedApps)) {
            return {authorizationType: 'OAUTH2_AUTHORIZATION_CODE_PKCE', credentialsRequired: false, parameters};
        }

        return {
            authorizationType: authentication.pkce ? 'OAUTH2_AUTHORIZATION_CODE_PKCE' : 'OAUTH2_AUTHORIZATION_CODE',
            credentialsRequired: true,
            parameters,
        };
    }

    if (authentication.type === 'header' && authentication.headers?.length === 1) {
        const [header] = authentication.headers;

        if (isBearerHeader(header)) {
            return {authorizationType: 'BEARER_TOKEN', parameters};
        }

        parameters.key = header.name;

        if (header.prefix) {
            parameters.headerPrefix = header.prefix;
        }

        return {authorizationType: 'API_KEY', parameters};
    }

    return {authorizationType: undefined, parameters};
}

function getMcpServerCatalogNotes(
    entry: McpServerCatalogEntryType,
    predefinedApps: string[],
    clientIdMetadataDocumentAvailable: boolean
): string[] {
    const {authentication} = entry;

    const notes: string[] = [];

    if (entry.urlParameters?.length) {
        notes.push(
            `Replace ${entry.urlParameters.map((urlParameter) => `{${urlParameter}}`).join(', ')} in the server URL.`
        );
    }

    if (signsInWithClientIdMetadataDocument(entry, predefinedApps) && !clientIdMetadataDocumentAvailable) {
        notes.push('Automatic sign-in to this server needs ByteChef at a public HTTPS URL.');
    }

    if (
        authentication.type === 'oauth2' &&
        !authentication.dynamicClientRegistration &&
        !(clientIdMetadataDocumentAvailable && signsInWithClientIdMetadataDocument(entry, predefinedApps)) &&
        !hasPredefinedApp(entry, predefinedApps)
    ) {
        notes.push(
            authentication.pkce
                ? 'Enter the Client Id of an OAuth app registered with this server, and its Client Secret if it has one.'
                : 'Enter the Client Id and Client Secret of an OAuth app registered with this server.'
        );
    }

    const headers = authentication.headers ?? [];

    if (authentication.type === 'header' && headers.length > 1) {
        notes.push(
            `This server expects the ${headers.map((header) => header.name).join(', ')} headers, and this connection can send only one.`
        );
    }

    return notes;
}

export function getMcpServerCatalogPrefillOption(
    entry: McpServerCatalogEntryType,
    predefinedApps: string[] = [],
    clientIdMetadataDocumentAvailable = false
): ConnectionPrefillOptionI {
    return {
        description: entry.description ?? undefined,
        label: entry.title,
        notes: getMcpServerCatalogNotes(entry, predefinedApps, clientIdMetadataDocumentAvailable),
        prefill: getMcpServerCatalogPrefill(entry, predefinedApps, clientIdMetadataDocumentAvailable),
        value: entry.slug,
        websiteUrl: entry.websiteUrl ?? undefined,
    };
}
