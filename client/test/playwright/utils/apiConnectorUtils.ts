import {type Page} from '@playwright/test';

import {AUTOMATION_API_PATH, DEVELOPMENT_ENVIRONMENT_ID, apiJson, graphqlData, graphqlRequest} from './apiUtils';
import getRandomString from './getRandomString';

export const API_CONNECTORS_PATH = '/automation/settings/components/api-connectors';

export interface ApiConnectorI {
    definition: string;
    enabled: boolean;
    endpoints: Array<{httpMethod: string; name: string; path: string}>;
    icon: string | null;
    id: string;
    name: string;
    specification: string;
    title: string;
    version: number;
}

const API_CONNECTOR_FIELDS =
    'id name title icon enabled version specification definition endpoints { name path httpMethod }';

export const toConnectorName = () => `pets.${getRandomString().replaceAll('-', '').slice(0, 10)}`;

const toOrdersSpecification = (title: string) =>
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

export function toPetStoreSpecification(baseUrl: string, title = 'Pet Store'): string {
    return `openapi: 3.0.0
info:
  title: ${title}
  description: Manages pets.
  version: 1.0.0
servers:
  - url: ${baseUrl}
paths:
  /pets/{petId}:
    get:
      operationId: getPet
      summary: Get a pet
      parameters:
        - name: petId
          in: path
          required: true
          schema:
            type: string
        - name: verbose
          in: query
          schema:
            type: boolean
      responses:
        '200':
          description: The pet.
          content:
            application/json:
              schema:
                type: object
                properties:
                  name:
                    type: string
  /pets:
    post:
      operationId: createPet
      summary: Create a pet
      requestBody:
        required: true
        content:
          application/json:
            schema:
              type: object
              properties:
                name:
                  type: string
      responses:
        '200':
          description: The created pet.
          content:
            application/json:
              schema:
                type: object
                properties:
                  id:
                    type: integer
`;
}

export async function listApiConnectors(page: Page): Promise<ApiConnectorI[]> {
    const {apiConnectors} = await graphqlData<{apiConnectors: ApiConnectorI[]}>(
        page,
        `query { apiConnectors { ${API_CONNECTOR_FIELDS} } }`
    );

    return apiConnectors;
}

export async function findApiConnector(page: Page, name: string): Promise<ApiConnectorI | undefined> {
    const apiConnectors = await listApiConnectors(page);

    return apiConnectors.find((apiConnector) => apiConnector.name === name);
}

export async function importApiConnector(
    page: Page,
    name: string,
    specification = toOrdersSpecification(name)
): Promise<string> {
    const {importOpenApiSpecification} = await graphqlData<{importOpenApiSpecification: {id: string}}>(
        page,
        `mutation importOpenApiSpecification($input: ImportOpenApiSpecificationInput!) {
            importOpenApiSpecification(input: $input) { id }
        }`,
        {input: {name, specification}}
    );

    return importOpenApiSpecification.id;
}

export async function enableApiConnector(page: Page, id: string, enable = true): Promise<void> {
    await graphqlData(
        page,
        'mutation enableApiConnector($id: ID!, $enable: Boolean!) { enableApiConnector(id: $id, enable: $enable) }',
        {enable, id}
    );
}

export async function deleteApiConnector(page: Page, id: string): Promise<void> {
    await graphqlData(page, 'mutation deleteApiConnector($id: ID!) { deleteApiConnector(id: $id) }', {id});
}

export async function deleteApiConnectorsByName(page: Page, names: string[]): Promise<void> {
    const {data} = await graphqlRequest<{apiConnectors: ApiConnectorI[]}>(
        page,
        `query { apiConnectors { ${API_CONNECTOR_FIELDS} } }`
    );

    for (const {id, name} of data?.apiConnectors ?? []) {
        if (names.includes(name)) {
            await graphqlRequest(page, 'mutation deleteApiConnector($id: ID!) { deleteApiConnector(id: $id) }', {id});
        }
    }
}

interface ConnectorConnectionPropsI {
    authorizationType?: string;
    name: string;
    page: Page;
    parameters?: Record<string, unknown>;
    workspaceId: number;
}

export function createConnectorConnection({
    authorizationType,
    name,
    page,
    parameters = {},
    workspaceId,
}: ConnectorConnectionPropsI): Promise<number> {
    return apiJson<number>({
        body: {
            authorizationType,
            componentName: name,
            connectionVersion: 1,
            environmentId: DEVELOPMENT_ENVIRONMENT_ID,
            name: `playwright-${name}`,
            parameters,
            workspaceId,
        },
        method: 'POST',
        page,
        path: `${AUTOMATION_API_PATH}/connections`,
    });
}

export const toConnectorWorkflow = (name: string, actionName: string, parameters: Record<string, unknown>) => ({
    label: `api_connector_${getRandomString()}`,
    tasks: [{name: `${actionName}_1`, parameters, type: `${name}/v1/${actionName}`}],
    triggers: [{name: 'trigger_1', type: 'webhook/v1/autoRespondWithHTTP200'}],
});
