import {type Page} from '@playwright/test';

import {graphqlData, graphqlRequest} from './apiUtils';

export async function publishCustomComponent(page: Page, name: string, source: string): Promise<string> {
    const {createCustomComponent} = await graphqlData<{createCustomComponent: {id: string}}>(
        page,
        `mutation createCustomComponent($name: String!) {
            createCustomComponent(name: $name, language: JAVASCRIPT) { id }
        }`,
        {name}
    );

    const {id} = createCustomComponent;

    await graphqlData(
        page,
        `mutation updateCustomComponentSource($id: ID!, $content: String!) {
            updateCustomComponentSource(id: $id, content: $content) { id }
        }`,
        {content: source, id}
    );

    await graphqlData(page, 'mutation publishCustomComponent($id: ID!) { publishCustomComponent(id: $id) { id } }', {
        id,
    });

    return id;
}

export async function enableCustomComponent(page: Page, id: string, enable: boolean): Promise<void> {
    await graphqlData(
        page,
        `mutation enableCustomComponent($id: ID!, $enable: Boolean!) {
            enableCustomComponent(id: $id, enable: $enable)
        }`,
        {enable, id}
    );
}

export async function deleteCustomComponentQuietly(page: Page, id: string): Promise<void> {
    await graphqlRequest(page, 'mutation deleteCustomComponent($id: ID!) { deleteCustomComponent(id: $id) }', {id});
}
