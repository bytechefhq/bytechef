import {type Locator, type Page, expect, mergeTests} from '@playwright/test';

import {aiHubChatsTest, loginTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {ChatsPage} from '../../pages/chatsPage';
import {type AiAgentI, findAiAgentElements, findAiAgentTool, listProjectAiAgents} from '../../utils/aiAgentUtils';
import {
    answerInteractiveCards,
    createAnthropicConnectionThroughApi,
    createProjectThroughApi,
    deleteConnectionThroughApi,
    deleteProjectDeploymentThroughApi,
    deleteProjectThroughApi,
    findProjectByName,
    listProjectDeployments,
    readAppEnvironmentId,
    waitForHubWorkspaceId,
} from '../../utils/aiHubUtils';
import {hideReactQueryDevtools} from '../../utils/copilotUtils';
import getRandomString from '../../utils/getRandomString';
import {connectManagementMcp, deleteAdminApiKey, readStructuredResult} from '../../utils/managementMcpUtils';
import {callAgentToolAnsweringQuestions, toolResultText} from '../../utils/mcpClient';

const test = mergeTests(loginTest(), aiHubChatsTest);

const ANTHROPIC_API_KEY = process.env.PLAYWRIGHT_ANTHROPIC_API_KEY ?? '';

const LIVE_TURN_TIMEOUT = 840000;

const TURN_START_TIMEOUT = 15000;

const AGENT_TITLE = 'Expense Adder';

const INSTRUCTION =
    `An AI agent called "${AGENT_TITLE}" that uses an Anthropic Claude model and adds up the expenses people send it ` +
    'with an addition tool. A human must approve every calculation in the chat before it runs.';

const SECOND_VERSION_INSTRUCTION =
    'Keep everything it has, and let it also run every weekday at 18:00 UTC with the prompt "Add up 120 and 80".';

const shortName = (prefix: string) => `${prefix}_${getRandomString().slice(0, 8)}`;

function checkFirstVersion(aiAgent: AiAgentI) {
    expect(findAiAgentElements(aiAgent, 'MODEL')[0].connectionId).not.toBeNull();
    expect(findAiAgentElements(aiAgent, 'APPROVAL_GATE')).toHaveLength(1);
    expect(findAiAgentTool(aiAgent, 'mathHelper')?.parameters?.requiresApproval).toBe(true);
}

async function readOnlyAgent(page: Page, projectId: number, workspaceId: number): Promise<AiAgentI> {
    const aiAgents = await listProjectAiAgents(page, {projectId, workspaceId});

    expect(aiAgents.map((aiAgent) => aiAgent.title)).toEqual([AGENT_TITLE]);

    return aiAgents[0];
}

async function readOnlyDeployment(page: Page, projectId: number, workspaceId: number) {
    const deployments = await listProjectDeployments(page, {projectId, workspaceId});

    expect(deployments).toHaveLength(1);

    return deployments[0];
}

async function useDeployedAgent(page: Page, projectName: string) {
    const aiHubPage = new AiHubPage(page);
    const chatsPage = new ChatsPage(page);

    await aiHubPage.startWorkflowChat(`${projectName} - ${AGENT_TITLE}`);

    await aiHubPage.send('Add up 412 and 219.');

    await chatsPage.approveButton.click({timeout: 120000});

    await expect(chatsPage.approvedStatus).toBeVisible({timeout: 30000});

    await expect(aiHubPage.assistantMessages.last()).toContainText('631', {timeout: 120000});
}

test.describe('@live AI agent from prompt to use', () => {
    test.skip(!process.env.PLAYWRIGHT_LIVE, 'Set PLAYWRIGHT_LIVE=1 to run against a live server and model');
    test.skip(!ANTHROPIC_API_KEY, "Set PLAYWRIGHT_ANTHROPIC_API_KEY for the agents' model connection");

    test.describe.configure({timeout: 1800000});

    let cleanUps: Array<() => Promise<unknown>> = [];

    const createConnection = async (page: Page, workspaceId: number) => {
        const connectionId = await createAnthropicConnectionThroughApi(page, {
            apiKey: ANTHROPIC_API_KEY,
            environmentId: await readAppEnvironmentId(page),
            name: shortName('agent_lifecycle_anthropic'),
            workspaceId,
        });

        cleanUps.push(() => deleteConnectionThroughApi(page, connectionId));
    };

    const deleteProjectWithDeployments = async (page: Page, projectId: number, workspaceId: number) => {
        for (const deployment of await listProjectDeployments(page, {projectId, workspaceId})) {
            await deleteProjectDeploymentThroughApi(page, deployment.id);
        }

        await deleteProjectThroughApi(page, projectId);
    };

    test.afterEach(async () => {
        for (const cleanUp of cleanUps.reverse()) {
            await cleanUp().catch((error) => console.warn('Failed to clean up:', error));
        }

        cleanUps = [];
    });

    test('AI Hub - builds, publishes, deploys and upgrades the agent', async ({authenticatedPage: page}) => {
        await hideReactQueryDevtools(page);

        const aiHubPage = new AiHubPage(page);
        const hubWorkspaceId = waitForHubWorkspaceId(page);

        await aiHubPage.goto();

        const workspaceId = await hubWorkspaceId;
        const projectName = shortName('hub_expenses');

        await createConnection(page, workspaceId);

        cleanUps.push(async () => {
            const project = await findProjectByName(page, workspaceId, projectName);

            if (project) {
                await deleteProjectWithDeployments(page, project.id, workspaceId);
            }
        });

        const ask = async (prompt: string): Promise<Locator> => {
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

            const lastMessage = aiHubPage.assistantMessages.last();

            return lastMessage;
        };

        await aiHubPage.setBuildMode(true);

        await ask(`Create a new project "${projectName}" with this AI agent. ${INSTRUCTION}`);

        const project = (await findProjectByName(page, workspaceId, projectName))!;

        checkFirstVersion(await readOnlyAgent(page, project.id, workspaceId));

        await ask('Publish the project, deploy it to Development and turn the deployment on.');

        expect(await readOnlyDeployment(page, project.id, workspaceId)).toMatchObject({
            enabled: true,
            projectVersion: 1,
        });

        await ask(
            `${SECOND_VERSION_INSTRUCTION} Then publish the project again and move the deployment to the new version.`
        );

        const upgradedAgent = await readOnlyAgent(page, project.id, workspaceId);

        checkFirstVersion(upgradedAgent);

        expect(upgradedAgent.channels.map((channel) => channel.channelType)).toContain('schedule');
        expect(await readOnlyDeployment(page, project.id, workspaceId)).toMatchObject({
            enabled: true,
            projectVersion: 2,
        });

        await useDeployedAgent(page, projectName);
    });

    test('Management MCP - builds, publishes, deploys and upgrades the agent', async ({
        authenticatedPage: page,
        request,
    }) => {
        await hideReactQueryDevtools(page);

        const apiKeyName = shortName('mcp_expenses_key');
        const hubWorkspaceId = waitForHubWorkspaceId(page);

        await new AiHubPage(page).goto();

        const workspaceId = await hubWorkspaceId;
        const projectName = shortName('mcp_expenses');
        const scope = {environment: 'DEVELOPMENT', workspaceId};

        await createConnection(page, workspaceId);

        const projectId = await createProjectThroughApi(page, {name: projectName, workspaceId});

        cleanUps.push(() => deleteProjectWithDeployments(page, projectId, workspaceId));
        cleanUps.push(() => deleteAdminApiKey(page, apiKeyName));

        const mcpClient = await connectManagementMcp(page, request, apiKeyName);

        const build = async (target: Record<string, unknown>, instruction: string) => {
            const buildResult = await callAgentToolAnsweringQuestions(mcpClient, 'buildAiAgent', 'instruction', {
                ...target,
                ...scope,
                instruction,
            });

            expect(buildResult.isError ?? false, toolResultText(buildResult)).toBe(false);
        };

        const callTool = async (toolName: string, toolArguments: Record<string, unknown>) => {
            const toolResult = readStructuredResult<Record<string, unknown>>(
                await mcpClient.callTool(toolName, toolArguments)
            );

            return toolResult;
        };

        await build({projectId}, INSTRUCTION);

        const aiAgent = await readOnlyAgent(page, projectId, workspaceId);

        checkFirstVersion(aiAgent);

        await callTool('publishProject', {projectId});
        await callTool('createProjectDeployment', {environment: 'DEVELOPMENT', projectId, projectVersion: 1});

        const {id: projectDeploymentId} = await readOnlyDeployment(page, projectId, workspaceId);

        await callTool('toggleProjectDeployment', {enabled: true, projectDeploymentId, ...scope});

        await build({aiAgentId: Number(aiAgent.id)}, SECOND_VERSION_INSTRUCTION);

        await callTool('publishProject', {projectId});
        await callTool('rollbackProjectDeployment', {projectDeploymentId, projectVersion: 2, ...scope});

        expect(await readOnlyDeployment(page, projectId, workspaceId)).toMatchObject({
            enabled: true,
            projectVersion: 2,
        });

        await useDeployedAgent(page, projectName);
    });
});
