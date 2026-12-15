import {type Page} from '@playwright/test';

import {graphqlData} from './apiUtils';

const buildOrdersSpecification = (title: string) =>
    JSON.stringify({
        info: {title, version: '1.0.0'},
        openapi: '3.0.0',
        paths: {
            '/orders': {
                get: {operationId: 'listOrders', responses: {'200': {description: 'OK'}}, summary: 'List orders'},
            },
        },
        servers: [{url: 'https://api.example.com'}],
    });

export async function importApiConnector(page: Page, name: string): Promise<string> {
    const data = await graphqlData<{importOpenApiSpecification: {id: string}}>(
        page,
        `mutation importOpenApiSpecification($input: ImportOpenApiSpecificationInput!) {
            importOpenApiSpecification(input: $input) { id }
        }`,
        {input: {name, specification: buildOrdersSpecification(name)}}
    );

    return data.importOpenApiSpecification.id;
}

export async function deleteApiConnector(page: Page, apiConnectorId: string): Promise<void> {
    await graphqlData(page, 'mutation deleteApiConnector($id: ID!) { deleteApiConnector(id: $id) }', {
        id: apiConnectorId,
    });
}
