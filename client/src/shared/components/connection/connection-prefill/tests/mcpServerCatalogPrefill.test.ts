import {describe, expect, it} from 'vitest';

import {
    McpServerCatalogEntryType,
    getMcpServerCatalogPrefill,
    getMcpServerCatalogPrefillOption,
} from '../mcp-client/mcpServerCatalogPrefill';

type AuthenticationType = McpServerCatalogEntryType['authentication'];

type HeaderType = NonNullable<AuthenticationType['headers']>[number];

const createAuthentication = (overrides: Partial<AuthenticationType> & {type: string}): AuthenticationType => ({
    authorizationUrl: null,
    clientIdMetadataDocument: null,
    dynamicClientRegistration: null,
    headers: null,
    pkce: null,
    scopes: null,
    tokenUrl: null,
    ...overrides,
});

const createHeader = (name: string, prefix: string | null = null): HeaderType => ({
    description: null,
    name,
    prefix,
    secret: true,
});

const createEntry = (overrides: Partial<McpServerCatalogEntryType> = {}): McpServerCatalogEntryType => ({
    authentication: createAuthentication({type: 'none'}),
    component: null,
    description: null,
    slug: 'example',
    title: 'Example',
    transportType: 'httpStreamable',
    url: 'https://mcp.example.com/mcp',
    urlParameters: null,
    websiteUrl: null,
    ...overrides,
});

const BILL_ENTRY = createEntry({
    authentication: createAuthentication({
        authorizationUrl: 'https://auth.bill.com/authorize',
        clientIdMetadataDocument: true,
        dynamicClientRegistration: false,
        pkce: true,
        tokenUrl: 'https://auth.bill.com/token',
        type: 'oauth2',
    }),
    slug: 'bill',
    title: 'BILL',
    url: 'https://mcp.bill.com/mcp',
});

const LINEAR_ENTRY = createEntry({
    authentication: createAuthentication({
        authorizationUrl: 'https://linear.app/oauth/authorize',
        dynamicClientRegistration: false,
        scopes: ['read'],
        tokenUrl: 'https://api.linear.app/oauth/token',
        type: 'oauth2',
    }),
    component: 'linear',
    slug: 'linear',
    title: 'Linear',
    url: 'https://mcp.linear.app/mcp',
});

describe('getMcpServerCatalogPrefill', () => {
    it('maps an oauth2 entry with dynamic client registration to the automatic OAuth2 authorization', () => {
        const prefill = getMcpServerCatalogPrefill(
            createEntry({
                authentication: createAuthentication({
                    dynamicClientRegistration: true,
                    scopes: ['read'],
                    type: 'oauth2',
                }),
                url: 'https://mcp.notion.com/mcp',
            })
        );

        expect(prefill).toEqual({
            authorizationType: 'OAUTH2_AUTHORIZATION_CODE_PKCE',
            credentialsRequired: false,
            parameters: {transportType: 'httpStreamable', url: 'https://mcp.notion.com/mcp'},
        });
    });

    it('maps an oauth2 entry without dynamic client registration to the manual OAuth2 authorization', () => {
        const prefill = getMcpServerCatalogPrefill(
            createEntry({
                authentication: createAuthentication({
                    authorizationUrl: 'https://github.com/login/oauth/authorize',
                    dynamicClientRegistration: false,
                    scopes: ['repo', 'read:org'],
                    tokenUrl: 'https://github.com/login/oauth/access_token',
                    type: 'oauth2',
                }),
            })
        );

        expect(prefill).toEqual({
            authorizationType: 'OAUTH2_AUTHORIZATION_CODE',
            credentialsRequired: true,
            parameters: {
                authorizationUrl: 'https://github.com/login/oauth/authorize',
                scopes: 'repo,read:org',
                tokenUrl: 'https://github.com/login/oauth/access_token',
                transportType: 'httpStreamable',
                url: 'https://mcp.example.com/mcp',
            },
        });
    });

    it('maps a manual oauth2 entry that requires PKCE to the PKCE authorization with its endpoints', () => {
        const prefill = getMcpServerCatalogPrefill(
            createEntry({
                authentication: createAuthentication({
                    authorizationUrl: 'https://elevenlabs.io/app/oauth/authorize',
                    dynamicClientRegistration: false,
                    pkce: true,
                    tokenUrl: 'https://api.us.elevenlabs.io/v1/oauth/token',
                    type: 'oauth2',
                }),
                slug: 'elevenlabs',
                title: 'ElevenLabs',
                url: 'https://api.elevenlabs.io/mcp',
            })
        );

        expect(prefill).toEqual({
            authorizationType: 'OAUTH2_AUTHORIZATION_CODE_PKCE',
            credentialsRequired: true,
            parameters: {
                authorizationUrl: 'https://elevenlabs.io/app/oauth/authorize',
                tokenUrl: 'https://api.us.elevenlabs.io/v1/oauth/token',
                transportType: 'httpStreamable',
                url: 'https://api.elevenlabs.io/mcp',
            },
        });
    });

    it('signs in with the predefined app of the entry component when the server has no dynamic client registration', () => {
        const prefill = getMcpServerCatalogPrefill(LINEAR_ENTRY, ['github', 'linear']);

        expect(prefill).toEqual({
            authorizationType: 'OAUTH2_AUTHORIZATION_CODE_PKCE',
            credentialsRequired: false,
            parameters: {
                authorizationUrl: 'https://linear.app/oauth/authorize',
                scopes: 'read',
                tokenUrl: 'https://api.linear.app/oauth/token',
                transportType: 'httpStreamable',
                url: 'https://mcp.linear.app/mcp',
            },
        });
    });

    it('signs in automatically with the client metadata document when this instance can use one', () => {
        expect(getMcpServerCatalogPrefill(BILL_ENTRY, [], true)).toEqual({
            authorizationType: 'OAUTH2_AUTHORIZATION_CODE_PKCE',
            credentialsRequired: false,
            parameters: {transportType: 'httpStreamable', url: 'https://mcp.bill.com/mcp'},
        });
    });

    it('signs in with the predefined app rather than the client metadata document when both apply', () => {
        const entry = {...BILL_ENTRY, component: 'bill'};

        expect(getMcpServerCatalogPrefill(entry, ['bill'], true).parameters).toEqual(
            expect.objectContaining({
                authorizationUrl: 'https://auth.bill.com/authorize',
                tokenUrl: 'https://auth.bill.com/token',
            })
        );
        expect(getMcpServerCatalogPrefillOption(entry, ['bill']).notes).toEqual([]);
    });

    it('asks for credentials of a client metadata document entry when this instance cannot use one', () => {
        expect(getMcpServerCatalogPrefill(BILL_ENTRY)).toEqual({
            authorizationType: 'OAUTH2_AUTHORIZATION_CODE_PKCE',
            credentialsRequired: true,
            parameters: {
                authorizationUrl: 'https://auth.bill.com/authorize',
                tokenUrl: 'https://auth.bill.com/token',
                transportType: 'httpStreamable',
                url: 'https://mcp.bill.com/mcp',
            },
        });
    });

    it('asks for credentials when the entry component has no predefined app', () => {
        expect(getMcpServerCatalogPrefill(LINEAR_ENTRY, ['github'])).toEqual(
            expect.objectContaining({authorizationType: 'OAUTH2_AUTHORIZATION_CODE', credentialsRequired: true})
        );
    });

    it('asks for credentials when an entry with a predefined app lacks its endpoints', () => {
        const entry = createEntry({
            authentication: createAuthentication({
                authorizationUrl: 'https://linear.app/oauth/authorize',
                dynamicClientRegistration: false,
                type: 'oauth2',
            }),
            component: 'linear',
        });

        expect(getMcpServerCatalogPrefill(entry, ['linear']).credentialsRequired).toBe(true);
    });

    it('maps a header entry that only needs the Authorization header to the bearer token authorization', () => {
        const prefill = getMcpServerCatalogPrefill(
            createEntry({
                authentication: createAuthentication({headers: [createHeader('Authorization')], type: 'header'}),
                transportType: 'sse',
            })
        );

        expect(prefill).toEqual({
            authorizationType: 'BEARER_TOKEN',
            parameters: {transportType: 'sse', url: 'https://mcp.example.com/mcp'},
        });
    });

    it('maps a header entry whose Authorization header has a Bearer prefix to the bearer token authorization', () => {
        const prefill = getMcpServerCatalogPrefill(
            createEntry({
                authentication: createAuthentication({
                    headers: [createHeader('Authorization', 'Bearer')],
                    type: 'header',
                }),
            })
        );

        expect(prefill.authorizationType).toBe('BEARER_TOKEN');
    });

    it('maps a header entry with one other header to the API key authorization with that header name', () => {
        const prefill = getMcpServerCatalogPrefill(
            createEntry({authentication: createAuthentication({headers: [createHeader('x-api-key')], type: 'header'})})
        );

        expect(prefill).toEqual({
            authorizationType: 'API_KEY',
            parameters: {key: 'x-api-key', transportType: 'httpStreamable', url: 'https://mcp.example.com/mcp'},
        });
    });

    it('maps an Authorization header with another prefix to the API key authorization with that prefix', () => {
        const prefill = getMcpServerCatalogPrefill(
            createEntry({
                authentication: createAuthentication({headers: [createHeader('Authorization', 'App')], type: 'header'}),
            })
        );

        expect(prefill).toEqual({
            authorizationType: 'API_KEY',
            parameters: {
                headerPrefix: 'App',
                key: 'Authorization',
                transportType: 'httpStreamable',
                url: 'https://mcp.example.com/mcp',
            },
        });
    });

    it('leaves the authorization unset for a header entry with more than one header', () => {
        const prefill = getMcpServerCatalogPrefill(
            createEntry({
                authentication: createAuthentication({
                    headers: [createHeader('X-Api-Key'), createHeader('X-Workspace-Id')],
                    type: 'header',
                }),
            })
        );

        expect(prefill.authorizationType).toBeUndefined();
    });

    it('maps a none entry to no authorization', () => {
        expect(getMcpServerCatalogPrefill(createEntry())).toEqual({
            authorizationType: undefined,
            parameters: {transportType: 'httpStreamable', url: 'https://mcp.example.com/mcp'},
        });
    });

    it('skips an unknown transport type', () => {
        expect(getMcpServerCatalogPrefill(createEntry({transportType: 'websocket'})).parameters).toEqual({
            url: 'https://mcp.example.com/mcp',
        });
    });
});

describe('getMcpServerCatalogPrefillOption', () => {
    it('carries the entry details', () => {
        const option = getMcpServerCatalogPrefillOption(
            createEntry({
                description: 'Official server',
                websiteUrl: 'https://example.com/docs',
            })
        );

        expect(option).toEqual(
            expect.objectContaining({
                description: 'Official server',
                label: 'Example',
                notes: [],
                value: 'example',
                websiteUrl: 'https://example.com/docs',
            })
        );
    });

    it('asks only for the client id, and an optional client secret, of a manual PKCE entry', () => {
        expect(
            getMcpServerCatalogPrefillOption(
                createEntry({
                    authentication: createAuthentication({
                        dynamicClientRegistration: false,
                        pkce: true,
                        type: 'oauth2',
                    }),
                })
            ).notes
        ).toEqual([
            'Enter the Client Id of an OAuth app registered with this server, and its Client Secret if it has one.',
        ]);
    });

    it('does not ask for credentials of a client metadata document entry when this instance can use one', () => {
        expect(getMcpServerCatalogPrefillOption(BILL_ENTRY, [], true).notes).toEqual([]);
    });

    it('explains why a client metadata document entry needs credentials when this instance cannot use one', () => {
        expect(getMcpServerCatalogPrefillOption(BILL_ENTRY).notes).toEqual([
            'Automatic sign-in to this server needs ByteChef at a public HTTPS URL.',
            'Enter the Client Id of an OAuth app registered with this server, and its Client Secret if it has one.',
        ]);
    });

    it('does not ask for credentials of an entry whose component has a predefined app', () => {
        expect(getMcpServerCatalogPrefillOption(LINEAR_ENTRY, ['linear']).notes).toEqual([]);
    });

    it('explains URL placeholders, manual OAuth2 credentials and more headers than the connection can send', () => {
        expect(
            getMcpServerCatalogPrefillOption(
                createEntry({
                    authentication: createAuthentication({dynamicClientRegistration: false, type: 'oauth2'}),
                    url: 'https://{host}/api/2.0/mcp/genie',
                    urlParameters: ['host'],
                })
            ).notes
        ).toEqual([
            'Replace {host} in the server URL.',
            'Enter the Client Id and Client Secret of an OAuth app registered with this server.',
        ]);

        expect(
            getMcpServerCatalogPrefillOption(
                createEntry({
                    authentication: createAuthentication({
                        headers: [createHeader('X-Api-Key'), createHeader('X-Workspace-Id')],
                        type: 'header',
                    }),
                })
            ).notes
        ).toEqual([
            'This server expects the X-Api-Key, X-Workspace-Id headers, and this connection can send only one.',
        ]);
    });

    it('does not add a note for a header entry with one header', () => {
        expect(
            getMcpServerCatalogPrefillOption(
                createEntry({
                    authentication: createAuthentication({headers: [createHeader('x-api-key')], type: 'header'}),
                })
            ).notes
        ).toEqual([]);
    });
});
