import {type Page, expect, mergeTests} from '@playwright/test';

import {aiHubChatsTest, loginTest, projectTest, workflowDeploymentTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {
    createAiAgentThroughApi,
    deleteKnowledgeBaseThroughApi,
    listKnowledgeBasesThroughApi,
} from '../../utils/aiAgentUtils';
import {answerInteractiveCards} from '../../utils/aiHubUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../../utils/apiUtils';
import {deleteAssetFile, uploadAssetFile} from '../../utils/assetFileUtils';
import {hideReactQueryDevtools} from '../../utils/copilotUtils';
import {uniqueName} from '../../utils/getRandomString';
import {apiGreeterWorkflow, webhookGreeterWorkflow} from '../../utils/greeterWorkflows';
import {waitForJobStatus} from '../../utils/jobUtils';
import {
    createA2aServer,
    createWorkspaceMcpServer,
    deleteA2aServerQuietly,
    deleteApiCollectionQuietly,
    deleteWorkspaceMcpServerQuietly,
    listApiCollections,
} from '../../utils/promotionUtils';

const test = mergeTests(loginTest(), projectTest, workflowDeploymentTest, aiHubChatsTest);

const LIVE_TURN_TIMEOUT = 840000;

const TURN_START_TIMEOUT = 15000;

test.describe('@live Resources in the AI Hub', () => {
    test.skip(!process.env.PLAYWRIGHT_LIVE, 'Set PLAYWRIGHT_LIVE=1 to run against a live server and model');

    test.describe.configure({timeout: 1800000});

    let aiHubPage: AiHubPage;
    let cleanUps: Array<() => Promise<unknown>>;

    const ask = async (page: Page, prompt: string) => {
        await aiHubPage.sendAndWaitForTurnEnd(prompt, LIVE_TURN_TIMEOUT);

        await answerInteractiveCards(page, {
            readLastMessage: () => aiHubPage.assistantMessages.last(),
            waitForTurnEnd: async () => {
                await expect(aiHubPage.stopGeneratingButton)
                    .toBeVisible({timeout: TURN_START_TIMEOUT})
                    .catch(() => undefined);

                await aiHubPage.waitForTurnEnd(LIVE_TURN_TIMEOUT);
            },
        });

        await expect(aiHubPage.runErrors).toHaveCount(0);
    };

    test.beforeEach(async ({authenticatedPage: page}) => {
        await hideReactQueryDevtools(page);

        aiHubPage = new AiHubPage(page);
        cleanUps = [];
    });

    test.afterEach(async () => {
        for (const cleanUp of cleanUps.reverse()) {
            await cleanUp();
        }
    });

    test('opens the resources the user asks to see', async ({authenticatedPage: page, deployer, project}) => {
        const {workspaceId} = deployer;

        const workflowLabel = uniqueName('Greet ');

        const deployedProject = await deployer.deploy([webhookGreeterWorkflow(workflowLabel)]);
        const startedJob = await deployer.triggerWebhookAndWaitForJob(deployedProject, {}, workflowLabel);

        await waitForJobStatus(page, startedJob.id, 'COMPLETED');

        const a2aServerName = uniqueName('Partners ');
        const a2aServerId = await createA2aServer(page, workspaceId, a2aServerName);

        cleanUps.push(() => deleteA2aServerQuietly(page, a2aServerId));

        const mcpServerName = uniqueName('Team tools ');
        const mcpServerId = await createWorkspaceMcpServer(page, workspaceId, mcpServerName);

        cleanUps.push(() => deleteWorkspaceMcpServerQuietly(page, mcpServerId));

        const fileName = `${uniqueName('launch-notes-')}.md`;
        const assetFileId = await uploadAssetFile(page, workspaceId, {content: '# Launch notes', name: fileName});

        cleanUps.push(() => deleteAssetFile(page, assetFileId));

        const aiAgentTitle = uniqueName('Adder ');

        await createAiAgentThroughApi(page, {projectId: project.id, title: aiAgentTitle, workspaceId});

        await aiHubPage.goto();

        await aiHubPage.setBuildMode(false);

        await ask(page, `Open the project "${project.name}".`);

        await expect(aiHubPage.resourcePanel).toContainText(workflowLabel);

        await ask(page, 'Open its deployment in Development.');

        await expect(aiHubPage.resourcePanel).toContainText(/completed/i);

        await ask(page, `Show me the last run of the workflow "${workflowLabel}".`);

        await expect(aiHubPage.resourcePanel).toContainText('1 task executed');

        await ask(page, `Open the AI agent "${aiAgentTitle}" of that project.`);

        await expect(aiHubPage.resourcePanel.getByRole('button', {name: 'Test'})).toBeVisible();

        await ask(page, `Open the MCP server "${mcpServerName}".`);

        await expect(aiHubPage.resourcePanel).toContainText('No components added to this server.');

        await ask(page, `Open the A2A server "${a2aServerName}".`);

        await expect(aiHubPage.resourcePanel).toContainText('Workflow Skills');

        await ask(page, `Open the file "${fileName}".`);

        await expect(aiHubPage.resourcePanel.getByRole('heading', {name: 'Launch notes'})).toBeVisible();
    });

    test('creates a knowledge base and an API collection and opens them', async ({
        authenticatedPage: page,
        deployer,
        project,
    }) => {
        const {workspaceId} = deployer;

        await deployer.deploy([apiGreeterWorkflow(uniqueName('Greet '))]);

        const collectionName = uniqueName('Greetings ');
        const knowledgeBaseName = uniqueName('Handbook ');

        cleanUps.push(async () => {
            for (const apiCollection of await listApiCollections(page, workspaceId)) {
                if (apiCollection.name === collectionName) {
                    await deleteApiCollectionQuietly(page, apiCollection.id);
                }
            }
        });

        cleanUps.push(async () => {
            for (const knowledgeBase of await listKnowledgeBasesThroughApi(page, {
                environmentId: DEVELOPMENT_ENVIRONMENT_ID,
                workspaceId,
            })) {
                if (knowledgeBase.name === knowledgeBaseName) {
                    await deleteKnowledgeBaseThroughApi(page, knowledgeBase.id);
                }
            }
        });

        await aiHubPage.goto();

        await aiHubPage.setBuildMode(true);

        await ask(page, `Create a knowledge base "${knowledgeBaseName}" and open it.`);

        await expect(aiHubPage.resourceTab(knowledgeBaseName)).toBeVisible();

        await ask(
            page,
            `Create an API collection "${collectionName}" from version 1 of the project "${project.name}" in ` +
                'Development, and open it.'
        );

        await expect(aiHubPage.resourceTab(collectionName)).toBeVisible();
    });
});
