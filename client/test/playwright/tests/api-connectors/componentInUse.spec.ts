import {type Page, expect, mergeTests} from '@playwright/test';

import {loginTest, projectTest, workflowDeploymentTest} from '../../fixtures';
import {ApiConnectorsPage} from '../../pages/apiConnectorsPage';
import {
    createConnectorConnection,
    deleteApiConnector,
    deleteApiConnectorsByName,
    enableApiConnector,
    findApiConnector,
    importApiConnector,
    toConnectorName,
    toConnectorWorkflow,
    toPetStoreSpecification,
} from '../../utils/apiConnectorUtils';
import {DEVELOPMENT_ENVIRONMENT_ID, apiFetch, apiJson, graphqlData, graphqlRequest} from '../../utils/apiUtils';
import {
    deleteCustomComponentQuietly,
    enableCustomComponent,
    publishCustomComponent,
} from '../../utils/customComponentUtils';
import {deleteConnection} from '../../utils/deploymentUtils';
import getRandomString from '../../utils/getRandomString';
import {waitForJobStatus} from '../../utils/jobUtils';
import {
    createIntegrationInstanceConfiguration,
    createPublishedEmbeddedIntegration,
    deleteEmbeddedIntegrationQuietly,
    deleteIntegrationInstanceConfigurationQuietly,
} from '../../utils/promotionUtils';
import {type RequestCatcherI, startRequestCatcher} from '../../utils/requestCatcher';

const test = mergeTests(loginTest(), projectTest, workflowDeploymentTest);

const EMBEDDED_INTERNAL_API_PATH = '/api/embedded/internal';

const toCustomComponentSource = (name: string, baseUrl: string) => `({
    name: "${name}",
    title: "Greeter",
    version: 1,
    connection: {
        baseUri: "${baseUrl}",
        authorizations: [{type: "BEARER_TOKEN"}],
        properties: [{name: "token", type: "STRING", label: "Token", required: true}]
    },
    actions: [
        {
            name: "greet",
            title: "Greet",
            properties: [{name: "person", type: "STRING", label: "Person", required: true}],
            perform: function (input, connection, context) {
                const response = context.http({
                    method: "GET",
                    url: "/greetings/" + input.person,
                    configuration: {responseType: "JSON"}
                });

                return response.body;
            }
        }
    ]
})
`;

async function expectRunToOpen(page: Page, path: string, componentTitle: string): Promise<void> {
    await page.goto(path);

    const runDialog = page.getByRole('dialog');

    await expect(runDialog.getByText(componentTitle, {exact: true}).first()).toBeVisible({timeout: 30000});
}

const expectAutomationRunToOpen = (page: Page, jobId: string, componentTitle: string) =>
    expectRunToOpen(page, `/automation/workflow-executions?id=${jobId}`, componentTitle);

test.describe('Components that workflows use', () => {
    let cleanups: Array<() => Promise<unknown>> = [];
    let requestCatcher: RequestCatcherI;

    test.beforeEach(async () => {
        test.setTimeout(240000);

        requestCatcher = await startRequestCatcher();

        cleanups.push(requestCatcher.close);

        requestCatcher.respondWith('/pets/', 200, JSON.stringify({name: 'Rex'}));
        requestCatcher.respondWith('/greetings/', 200, JSON.stringify({text: 'Hello'}));
    });

    test.afterEach(async () => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup();
        }

        cleanups = [];
    });

    test('a workflow outlives a disabled API connector, and its runs outlive a deleted one', async ({
        authenticatedPage: page,
        deployer,
    }) => {
        const apiConnectorsPage = new ApiConnectorsPage(page);
        const name = toConnectorName();

        cleanups.push(() => deleteApiConnectorsByName(page, [name]));

        const apiConnectorId = await importApiConnector(page, name, toPetStoreSpecification(requestCatcher.baseUrl));

        await enableApiConnector(page, apiConnectorId);

        const connectionId = await createConnectorConnection({name, page, workspaceId: deployer.workspaceId});

        cleanups.push(() => deleteConnection(page, connectionId));

        const deployedProject = await deployer.deploy([toConnectorWorkflow(name, 'getPet', {petId: 'rex'})], {
            connectionIds: {[name]: connectionId},
        });

        const firstJob = await deployer.triggerWebhookAndWaitForJob(deployedProject);

        await waitForJobStatus(page, firstJob.id, 'COMPLETED');

        await test.step('A disabled connector still runs, and both runs open', async () => {
            await apiConnectorsPage.goto();

            await apiConnectorsPage
                .row(name)
                .getByRole('switch', {name: `Enable ${name}`})
                .click();

            await expect.poll(async () => (await findApiConnector(page, name))?.enabled).toBe(false);

            const secondJob = await deployer.triggerWebhookAndWaitForJob(deployedProject);

            await waitForJobStatus(page, secondJob.id, 'COMPLETED');

            await expectAutomationRunToOpen(page, firstJob.id, 'Pet Store');
            await expectAutomationRunToOpen(page, secondJob.id, 'Pet Store');
        });

        await test.step('A deleted connector fails the next run, and all runs still open', async () => {
            await deleteApiConnector(page, apiConnectorId);

            const thirdJob = await deployer.triggerWebhookAndWaitForJob(deployedProject);

            await waitForJobStatus(page, thirdJob.id, 'FAILED');

            await expectAutomationRunToOpen(page, firstJob.id, name);
            await expectAutomationRunToOpen(page, thirdJob.id, name);
        });
    });

    test('a workflow outlives a disabled custom component, and its runs outlive a deleted one', async ({
        authenticatedPage: page,
        deployer,
    }) => {
        const name = `greeter${getRandomString().replaceAll('-', '').slice(0, 10)}`;

        const customComponentId = await publishCustomComponent(
            page,
            name,
            toCustomComponentSource(name, requestCatcher.baseUrl)
        );

        cleanups.push(() => deleteCustomComponentQuietly(page, customComponentId));

        await enableCustomComponent(page, customComponentId, true);

        const connectionId = await createConnectorConnection({
            authorizationType: 'BEARER_TOKEN',
            name,
            page,
            parameters: {token: 'secret-token'},
            workspaceId: deployer.workspaceId,
        });

        cleanups.push(() => deleteConnection(page, connectionId));

        const deployedProject = await deployer.deploy([toConnectorWorkflow(name, 'greet', {person: 'ann'})], {
            connectionIds: {[name]: connectionId},
        });

        const firstJob = await deployer.triggerWebhookAndWaitForJob(deployedProject);

        await waitForJobStatus(page, firstJob.id, 'COMPLETED');

        await test.step('A disabled component still runs with its login, and its run opens', async () => {
            await enableCustomComponent(page, customComponentId, false);

            const secondJob = await deployer.triggerWebhookAndWaitForJob(deployedProject);

            await waitForJobStatus(page, secondJob.id, 'COMPLETED');

            const caughtRequest = await requestCatcher.waitForRequest('/greetings/ann');

            expect(caughtRequest.headers.authorization).toBe('Bearer secret-token');

            await expectAutomationRunToOpen(page, secondJob.id, 'Greeter');
        });

        await test.step('The run of a deleted component still opens', async () => {
            await deleteCustomComponentQuietly(page, customComponentId);

            await expectAutomationRunToOpen(page, firstJob.id, name);
        });
    });

    test('an embedded run opens after its API connector was disabled and deleted', async ({
        authenticatedPage: page,
        request,
    }) => {
        const name = toConnectorName();
        const label = `embedded_${getRandomString()}`;

        cleanups.push(() => deleteApiConnectorsByName(page, [name]));

        const apiConnectorId = await importApiConnector(page, name, toPetStoreSpecification(requestCatcher.baseUrl));

        await enableApiConnector(page, apiConnectorId);

        const integration = await createPublishedEmbeddedIntegration(page, label, {
            componentName: name,
            definition: JSON.stringify({
                label,
                tasks: [{name: 'getPet_1', parameters: {petId: 'rex'}, type: `${name}/v1/getPet`}],
                triggers: [{name: 'trigger_1', type: 'request/v1/autoRespondWithHTTP200'}],
            }),
        });

        cleanups.push(() => deleteEmbeddedIntegrationQuietly(page, integration.id));

        const configurationId = await createIntegrationInstanceConfiguration(page, integration, label, {});

        cleanups.push(() => deleteIntegrationInstanceConfigurationQuietly(page, configurationId));

        const externalUserId = `user-${getRandomString()}`;

        const {id: connectedUserId} = await apiJson<{id: number}>({
            body: {environmentId: DEVELOPMENT_ENVIRONMENT_ID, externalId: externalUserId},
            method: 'POST',
            page,
            path: `${EMBEDDED_INTERNAL_API_PATH}/connected-users`,
        });

        cleanups.push(() =>
            apiFetch({method: 'DELETE', page, path: `${EMBEDDED_INTERNAL_API_PATH}/connected-users/${connectedUserId}`})
        );

        const {createApiKey: apiKey} = await graphqlData<{createApiKey: string}>(
            page,
            `mutation createApiKey($name: String!, $environmentId: ID) {
                createApiKey(name: $name, environmentId: $environmentId, type: EMBEDDED)
            }`,
            {environmentId: DEVELOPMENT_ENVIRONMENT_ID, name: label}
        );

        cleanups.push(async () => {
            const {data} = await graphqlRequest<{apiKeys: Array<{id: string; name: string}>}>(
                page,
                'query apiKeys($environmentId: ID!) { apiKeys(environmentId: $environmentId, type: EMBEDDED) { id name } }',
                {environmentId: DEVELOPMENT_ENVIRONMENT_ID}
            );

            for (const {id} of (data?.apiKeys ?? []).filter((candidate) => candidate.name === label)) {
                await graphqlRequest(page, 'mutation deleteApiKey($id: ID!) { deleteApiKey(id: $id) }', {id});
            }
        });

        const postAsConnectedUser = async (path: string, data: unknown = {}) => {
            const response = await request.post(`/api/embedded/v1/${externalUserId}${path}`, {
                data,
                headers: {Authorization: `Bearer ${apiKey}`, 'X-Environment': 'DEVELOPMENT'},
            });

            expect(response.ok(), `${path} answered ${response.status()}: ${await response.text()}`).toBe(true);

            return response;
        };

        const [{workflowUuid}] = integration.workflows;

        const instanceResponse = await postAsConnectedUser(`/integrations/${integration.id}/instances`, {
            connection: {parameters: {}},
        });

        await postAsConnectedUser(
            `/integration-instances/${await instanceResponse.text()}/workflows/${workflowUuid}/enable`
        );

        const runWorkflow = async (knownJobCount: number) => {
            await postAsConnectedUser(`/workflows/${workflowUuid}`);

            let jobs: Array<{id: string; status: string}> = [];

            await expect(async () => {
                const executionsPage = await apiJson<{content: Array<{job: {id: string; status: string}}>}>({
                    method: 'GET',
                    page,
                    path: `${EMBEDDED_INTERNAL_API_PATH}/workflow-executions?integrationId=${integration.id}`,
                });

                jobs = executionsPage.content.map(({job}) => job);

                expect(jobs).toHaveLength(knownJobCount + 1);
                expect(jobs.map(({status}) => status)).toEqual(jobs.map(() => 'COMPLETED'));
            }).toPass({timeout: 60000});

            return Math.max(...jobs.map(({id}) => Number(id)));
        };

        const firstJobId = await runWorkflow(0);

        await enableApiConnector(page, apiConnectorId, false);

        const secondJobId = await runWorkflow(1);

        await expectRunToOpen(page, `/embedded/workflow-executions?id=${secondJobId}`, 'Pet Store');

        await deleteApiConnector(page, apiConnectorId);

        await expectRunToOpen(page, `/embedded/workflow-executions?id=${firstJobId}`, name);
    });
});
