import {type Page, type Route} from '@playwright/test';

export const CATALOG_ENTRIES = [
    {
        authentication: {
            authorizationUrl: null,
            clientIdMetadataDocument: null,
            dynamicClientRegistration: null,
            headers: null,
            pkce: null,
            scopes: null,
            tokenUrl: null,
            type: 'none',
        },
        component: 'notion',
        description: 'Read and write Notion pages.',
        slug: 'notion',
        title: 'Notion',
        transportType: 'httpStreamable',
        url: 'https://mcp.notion.com/mcp',
        urlParameters: null,
        websiteUrl: 'https://www.notion.so',
    },
    {
        authentication: {
            authorizationUrl: null,
            clientIdMetadataDocument: null,
            dynamicClientRegistration: null,
            headers: null,
            pkce: null,
            scopes: null,
            tokenUrl: null,
            type: 'none',
        },
        component: 'linear',
        description: 'Track Linear issues.',
        slug: 'linear',
        title: 'Linear',
        transportType: 'httpStreamable',
        url: 'https://mcp.linear.app/mcp',
        urlParameters: null,
        websiteUrl: 'https://linear.app',
    },
];

export async function setCatalogFlag(page: Page, enabled: boolean): Promise<void> {
    await page.route('**/actuator/info', async (route) => {
        const response = await route.fetch();
        const applicationInfo = await response.json();

        await route.fulfill({
            json: {...applicationInfo, mcpServerCatalog: {enabled: String(enabled)}},
            response,
        });
    });
}

export async function mockCatalog(page: Page, catalogEntries: unknown[]): Promise<void> {
    await page.route('**/graphql', async (route: Route) => {
        const requestBody = route.request().postData() ?? '';

        if (requestBody.includes('query mcpServerCatalog')) {
            await route.fulfill({json: {data: {mcpServerCatalog: catalogEntries}}});

            return;
        }

        await route.continue();
    });
}
