import {expect, mergeTests} from '@playwright/test';

import {aiHubChatsTest, loginTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {postGraphQl, prepareAiHub, readAppEnvironmentId, waitForHubWorkspaceId} from '../../utils/aiHubUtils';
import {lastUsedModelStorageKey} from '../../utils/copilotUtils';
import getRandomString from '../../utils/getRandomString';
import {
    SCRIPTED_MODEL_SELECTION,
    SCRIPTED_PROVIDER_CATALOG,
    type ScriptedHubModelI,
    TOOL_SEARCH_TOOL_NAME,
    pointOllamaAt,
    startScriptedHubModel,
} from '../../utils/scriptedHubModel';

const test = mergeTests(loginTest(), aiHubChatsTest);

const DELETE_PROJECT_QUERY = 'Delete a project and all its workflows';

const RANDOM_INTEGER_QUERY = 'Random Integer. Generates a random integer value.';

const RANDOM_INTEGER_TOOL_NAME = 'randomHelper_randomInt';

test.describe('AI Hub tool search with a scripted model', () => {
    let aiHubPage: AiHubPage;
    let cleanups: Array<() => Promise<void>> = [];
    let model: ScriptedHubModelI;
    let turnNumber: number;
    let workspaceId: number;

    const callTool = async (name: string, toolArguments: Record<string, unknown>) => {
        model.callTools({arguments: toolArguments, name});

        turnNumber += 1;

        await aiHubPage.sendAndWaitForTurnEnd(`Request ${turnNumber}`, 60000);

        await expect(aiHubPage.runErrors).toHaveCount(0);

        return model.lastMessage();
    };

    const searchTools = async (query: string): Promise<string[]> =>
        JSON.parse(await callTool(TOOL_SEARCH_TOOL_NAME, {query}));

    const runApprovedTool = async (name: string, toolArguments: Record<string, unknown>) => {
        await callTool(name, toolArguments);

        await aiHubPage.page.getByRole('button', {exact: true, name: 'Allow'}).click();

        await expect.poll(() => model.lastMessage(), {timeout: 30000}).toContain(`Tool: ${name}`);

        await aiHubPage.waitForTurnEnd(60000);

        return model.lastMessage();
    };

    test.beforeEach(async ({authenticatedPage: page}) => {
        test.setTimeout(360000);

        await expect(page).not.toHaveURL(/login/);

        model = await startScriptedHubModel();

        cleanups.push(model.close);

        cleanups.push(await pointOllamaAt(page, model.baseUrl, await readAppEnvironmentId(page)));

        await prepareAiHub(page, {
            defaultModel: SCRIPTED_MODEL_SELECTION,
            providerCatalog: SCRIPTED_PROVIDER_CATALOG,
        });

        aiHubPage = new AiHubPage(page);

        turnNumber = 0;

        const hubWorkspaceId = waitForHubWorkspaceId(page);

        await aiHubPage.goto();

        workspaceId = await hubWorkspaceId;

        await page.evaluate(
            ({model: storedModel, storageKey}) => window.localStorage.setItem(storageKey, JSON.stringify(storedModel)),
            {model: SCRIPTED_MODEL_SELECTION, storageKey: lastUsedModelStorageKey(workspaceId)}
        );

        await aiHubPage.goto();

        await aiHubPage.setBuildMode(true);

        await aiHubPage.sendAndWaitForTurnEnd('Hello', 120000);

        test.skip(
            !model.offeredToolNames().includes(TOOL_SEARCH_TOOL_NAME),
            'Needs a server with AI Hub tool search turned on; see the Playwright README'
        );
    });

    test.afterEach(async () => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup();
        }

        cleanups = [];
    });

    test('finds a workspace tool and a component tool and runs both after an approval', async () => {
        const projectName = `tool_search_${getRandomString()}`;

        const {id: projectId} = JSON.parse(await callTool('createProject', {name: projectName}));

        expect(model.offeredToolNames()).not.toContain('deleteProject');

        expect(await searchTools(DELETE_PROJECT_QUERY)).toContain('deleteProject');
        expect(model.offeredToolNames()).toContain('deleteProject');

        await runApprovedTool('deleteProject', {projectId});

        expect(await callTool('searchProjects', {query: projectName})).not.toContain(projectName);

        expect(await searchTools(RANDOM_INTEGER_QUERY)).toContain(RANDOM_INTEGER_TOOL_NAME);
        expect(model.offeredToolNames()).toContain(RANDOM_INTEGER_TOOL_NAME);

        expect(await runApprovedTool(RANDOM_INTEGER_TOOL_NAME, {endInclusive: 7, startInclusive: 7})).toMatch(
            /Result:\s*7/
        );
    });

    test('Ask mode neither finds nor runs a tool that changes something', async () => {
        await aiHubPage.setBuildMode(false);

        expect(await searchTools('deleteProject')).not.toContain('deleteProject');
        expect(await searchTools(RANDOM_INTEGER_TOOL_NAME)).not.toContain(RANDOM_INTEGER_TOOL_NAME);
        expect(await searchTools('listDataSyncs')).toContain('listDataSyncs');

        expect(await callTool('deleteProject', {projectId: 1})).toContain('No ToolCallback found');
        expect(await callTool(RANDOM_INTEGER_TOOL_NAME, {})).toContain('No ToolCallback found');
    });

    test('does not find or run a component that is switched off in the chat', async ({authenticatedPage: page}) => {
        const {aiHubChats} = await postGraphQl<{aiHubChats: Array<{id: string; threadId: string}>}>(
            page,
            `query aiHubChats($workspaceId: ID!, $environment: Int!) {
                aiHubChats(workspaceId: $workspaceId, environment: $environment) {id threadId}
            }`,
            {environment: await readAppEnvironmentId(page), workspaceId: String(workspaceId)}
        );

        const threadId = aiHubChats.find(({id}) => Number(id) === aiHubPage.currentChatId())?.threadId;

        const setRandomHelperEnabled = (enabled: boolean) =>
            postGraphQl(
                page,
                `mutation updateAiHubToolEnabled(
                    $workspaceId: ID!, $threadId: String, $componentName: String!, $enabled: Boolean!
                ) {
                    updateAiHubToolEnabled(
                        workspaceId: $workspaceId, threadId: $threadId, componentName: $componentName, enabled: $enabled
                    )
                }`,
                {componentName: 'randomHelper', enabled, threadId, workspaceId: String(workspaceId)}
            );

        expect(threadId).toBeTruthy();

        await setRandomHelperEnabled(false);

        expect(await searchTools(RANDOM_INTEGER_TOOL_NAME)).not.toContain(RANDOM_INTEGER_TOOL_NAME);
        expect(await callTool(RANDOM_INTEGER_TOOL_NAME, {})).toContain('No ToolCallback found');

        await setRandomHelperEnabled(true);

        expect(await searchTools(RANDOM_INTEGER_TOOL_NAME)).toContain(RANDOM_INTEGER_TOOL_NAME);
    });

    test('keeps the chat working when a search fails', async () => {
        model.setEmbeddingAvailable(false);

        expect(await callTool(TOOL_SEARCH_TOOL_NAME, {query: DELETE_PROJECT_QUERY})).not.toMatch(/^\[/);

        expect(JSON.parse(await callTool('listProjects', {}))).toBeInstanceOf(Array);

        model.setEmbeddingAvailable(true);

        expect(await searchTools(DELETE_PROJECT_QUERY)).toContain('deleteProject');
    });
});
