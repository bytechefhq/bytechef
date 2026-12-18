import {type Page, expect, mergeTests} from '@playwright/test';

import {loginTest, projectTest, workflowDeploymentTest} from '../../fixtures';
import {ApiConnectorsPage} from '../../pages/apiConnectorsPage';
import {listConnections} from '../../utils/aiHubUtils';
import {
    createConnectorConnection,
    deleteApiConnectorsByName,
    enableApiConnector,
    findApiConnector,
    importApiConnector,
    toConnectorName,
    toConnectorWorkflow,
    toPetStoreSpecification,
} from '../../utils/apiConnectorUtils';
import {DEVELOPMENT_ENVIRONMENT_ID, apiJson} from '../../utils/apiUtils';
import {deleteConnection} from '../../utils/deploymentUtils';
import {type CaughtRequestI, type RequestCatcherI, startRequestCatcher} from '../../utils/requestCatcher';

const test = mergeTests(loginTest(), projectTest, workflowDeploymentTest);

const ACCESS_TOKEN = 'playwright-access-token';

const CLIENT_PARAMETERS = {clientId: 'playwright-client', clientSecret: 'playwright-secret'};

const BASIC_CLIENT_CREDENTIALS = `Basic ${Buffer.from('playwright-client:playwright-secret').toString('base64')}`;

interface SecuritySchemeI {
    [key: string]: unknown;
    type: string;
}

const toSecuredSpecification = (baseUrl: string, securityScheme: SecuritySchemeI) =>
    `${toPetStoreSpecification(baseUrl)}components: ${JSON.stringify({securitySchemes: {login: securityScheme}})}\n`;

test.describe('API connector logins', () => {
    let cleanups: Array<() => Promise<unknown>> = [];
    let name: string;
    let requestCatcher: RequestCatcherI;

    test.beforeEach(async ({authenticatedPage: page}) => {
        test.setTimeout(180000);

        requestCatcher = await startRequestCatcher();

        cleanups.push(requestCatcher.close);

        requestCatcher.respondWith('/pets/', 200, JSON.stringify({name: 'Rex'}));
        requestCatcher.respondWith('/token', 200, JSON.stringify({access_token: ACCESS_TOKEN, token_type: 'Bearer'}));

        name = toConnectorName();

        cleanups.push(() => deleteApiConnectorsByName(page, [name]));
    });

    test.afterEach(async () => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup();
        }

        cleanups = [];
    });

    const importSecuredConnector = async (page: Page, securityScheme: SecuritySchemeI) => {
        const id = await importApiConnector(page, name, toSecuredSpecification(requestCatcher.baseUrl, securityScheme));

        await enableApiConnector(page, id);
    };

    const getPetWorkflow = () => toConnectorWorkflow(name, 'getPet', {petId: 'rex'});

    for (const {authorizationType, expectLogin, parameters, securityScheme, title} of [
        {
            authorizationType: 'API_KEY',
            expectLogin: ({headers}: CaughtRequestI) => expect(headers['x-pet-key']).toBe('secret-key'),
            parameters: {key: 'X-Pet-Key', value: 'secret-key'},
            securityScheme: {in: 'header', name: 'X-Pet-Key', type: 'apiKey'},
            title: 'an API key header',
        },
        {
            authorizationType: 'API_KEY',
            expectLogin: ({path}: CaughtRequestI) => expect(path).toContain('pet_key=secret-key'),
            parameters: {addTo: 'QUERY_PARAMETERS', key: 'pet_key', value: 'secret-key'},
            securityScheme: {in: 'query', name: 'pet_key', type: 'apiKey'},
            title: 'an API key query parameter',
        },
        {
            authorizationType: 'BEARER_TOKEN',
            expectLogin: ({headers}: CaughtRequestI) => expect(headers.authorization).toBe('Bearer secret-token'),
            parameters: {token: 'secret-token'},
            securityScheme: {scheme: 'bearer', type: 'http'},
            title: 'a bearer token',
        },
        {
            authorizationType: 'BASIC_AUTH',
            expectLogin: ({headers}: CaughtRequestI) =>
                expect(headers.authorization).toBe(`Basic ${Buffer.from('ann:secret').toString('base64')}`),
            parameters: {password: 'secret', username: 'ann'},
            securityScheme: {scheme: 'basic', type: 'http'},
            title: 'a user name and password',
        },
    ]) {
        test(`an action logs in with ${title}`, async ({authenticatedPage: page, deployer}) => {
            await importSecuredConnector(page, securityScheme);

            const connectionId = await createConnectorConnection({
                authorizationType,
                name,
                page,
                parameters,
                workspaceId: deployer.workspaceId,
            });

            cleanups.push(() => deleteConnection(page, connectionId));

            const deployedProject = await deployer.deploy([getPetWorkflow()], {connectionIds: {[name]: connectionId}});

            await deployer.triggerWebhookAndWaitForJob(deployedProject);

            expectLogin(await requestCatcher.waitForRequest('/pets/rex'));
        });
    }

    test('an action logs in with OAuth2 client credentials', async ({authenticatedPage: page, deployer}) => {
        await importSecuredConnector(page, {
            flows: {
                clientCredentials: {
                    scopes: {'pets:read': 'Read pets'},
                    tokenUrl: `${requestCatcher.baseUrl}/token`,
                },
            },
            type: 'oauth2',
        });

        const connectionDialog = await new ApiConnectorsPage(page).openConnectionDialog('Pet Store');

        const getField = (label: string) => connectionDialog.getByLabel(label).and(page.locator('input'));

        await connectionDialog.getByLabel(/^Name/).fill(`playwright-${name}`);

        await expect(getField('Token URL')).toHaveValue(`${requestCatcher.baseUrl}/token`);
        await expect(getField('Scopes')).toHaveValue('pets:read');

        await getField('Client Id').fill(CLIENT_PARAMETERS.clientId);
        await getField('OAuth2 Client Secret').fill(CLIENT_PARAMETERS.clientSecret);

        await connectionDialog.getByRole('button', {exact: true, name: 'Save'}).click();

        await expect(connectionDialog).toBeHidden({timeout: 30000});

        const [{id: connectionId}] = await listConnections(page, {
            componentName: name,
            environmentId: DEVELOPMENT_ENVIRONMENT_ID,
            workspaceId: deployer.workspaceId,
        });

        cleanups.push(() => deleteConnection(page, connectionId));

        const deployedProject = await deployer.deploy([getPetWorkflow()], {connectionIds: {[name]: connectionId}});

        await deployer.triggerWebhookAndWaitForJob(deployedProject);

        const tokenRequest = await requestCatcher.waitForRequest('/token');

        expect(tokenRequest.headers.authorization).toBe(BASIC_CLIENT_CREDENTIALS);
        expect(Object.fromEntries(new URLSearchParams(tokenRequest.body))).toEqual({
            grant_type: 'client_credentials',
            scope: 'pets:read',
        });

        const petRequest = await requestCatcher.waitForRequest('/pets/rex');

        expect(petRequest.headers.authorization).toBe(`Bearer ${ACCESS_TOKEN}`);
    });

    test('an action logs in with an OAuth2 authorization code', async ({authenticatedPage: page, deployer}) => {
        await importSecuredConnector(page, {
            flows: {
                authorizationCode: {
                    authorizationUrl: `${requestCatcher.baseUrl}/authorize`,
                    scopes: {'pets:read': 'Read pets'},
                    tokenUrl: `${requestCatcher.baseUrl}/token`,
                },
            },
            type: 'oauth2',
        });

        const authorizationParameters = await apiJson<{authorizationUrl: string; scopes: unknown}>({
            body: {
                authorizationType: 'OAUTH2_AUTHORIZATION_CODE',
                componentName: name,
                connectionVersion: 1,
                parameters: CLIENT_PARAMETERS,
                type: 'AUTOMATION',
            },
            method: 'POST',
            page,
            path: '/api/platform/internal/oauth2/authorization-parameters',
        });

        expect(authorizationParameters.authorizationUrl).toBe(`${requestCatcher.baseUrl}/authorize`);
        expect(JSON.stringify(authorizationParameters.scopes)).toContain('pets:read');

        const connectionId = await createConnectorConnection({
            authorizationType: 'OAUTH2_AUTHORIZATION_CODE',
            name,
            page,
            parameters: {...CLIENT_PARAMETERS, code: 'playwright-code'},
            workspaceId: deployer.workspaceId,
        });

        cleanups.push(() => deleteConnection(page, connectionId));

        const tokenRequest = await requestCatcher.waitForRequest('/token');

        expect(new URLSearchParams(tokenRequest.body).get('code')).toBe('playwright-code');

        const deployedProject = await deployer.deploy([getPetWorkflow()], {connectionIds: {[name]: connectionId}});

        await deployer.triggerWebhookAndWaitForJob(deployedProject);

        const petRequest = await requestCatcher.waitForRequest('/pets/rex');

        expect(petRequest.headers.authorization).toBe(`Bearer ${ACCESS_TOKEN}`);
    });

    test('OAuth2 client credentials without scopes send no scope', async ({authenticatedPage: page, deployer}) => {
        const tokenUrl = `${requestCatcher.baseUrl}/token`;

        await importSecuredConnector(page, {flows: {clientCredentials: {scopes: {}, tokenUrl}}, type: 'oauth2'});

        const connectionId = await createConnectorConnection({
            authorizationType: 'OAUTH2_CLIENT_CREDENTIALS',
            name,
            page,
            parameters: {...CLIENT_PARAMETERS, tokenUrl},
            workspaceId: deployer.workspaceId,
        });

        cleanups.push(() => deleteConnection(page, connectionId));

        const deployedProject = await deployer.deploy([getPetWorkflow()], {connectionIds: {[name]: connectionId}});

        await deployer.triggerWebhookAndWaitForJob(deployedProject);

        const tokenRequest = await requestCatcher.waitForRequest('/token');

        expect(new URLSearchParams(tokenRequest.body).get('scope') ?? '').toBe('');

        const petRequest = await requestCatcher.waitForRequest('/pets/rex');

        expect(petRequest.headers.authorization).toBe(`Bearer ${ACCESS_TOKEN}`);
    });

    test('an OAuth2 implicit login uses the address of the document', async ({authenticatedPage: page}) => {
        await importSecuredConnector(page, {
            flows: {implicit: {authorizationUrl: `${requestCatcher.baseUrl}/authorize`, scopes: {}}},
            type: 'oauth2',
        });

        const {authorizationUrl} = await apiJson<{authorizationUrl: string}>({
            body: {
                authorizationType: 'OAUTH2_IMPLICIT_CODE',
                componentName: name,
                connectionVersion: 1,
                parameters: CLIENT_PARAMETERS,
                type: 'AUTOMATION',
            },
            method: 'POST',
            page,
            path: '/api/platform/internal/oauth2/authorization-parameters',
        });

        expect(authorizationUrl).toBe(`${requestCatcher.baseUrl}/authorize`);
    });

    test('a document with the OAuth2 password flow imports', async ({authenticatedPage: page}) => {
        await importSecuredConnector(page, {
            flows: {password: {scopes: {}, tokenUrl: `${requestCatcher.baseUrl}/token`}},
            type: 'oauth2',
        });

        const apiConnector = await findApiConnector(page, name);

        expect(apiConnector?.endpoints.map((endpoint) => endpoint.name).sort()).toEqual(['createPet', 'getPet']);
        expect(apiConnector?.definition).toContain('OAUTH2_RESOURCE_OWNER_PASSWORD');
    });
});
