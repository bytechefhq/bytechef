/* eslint-disable react-hooks/rules-of-hooks -- Playwright fixtures use 'use' callback, not React hooks */
import {type Page, expect, test as base} from '@playwright/test';
import {randomInt} from 'crypto';

import {
    type AiAgentI,
    addAiAgentChannelThroughApi,
    addAiAgentElementThroughApi,
    createAiAgentThroughApi,
    readAiAgent,
} from '../utils/aiAgentUtils';
import {
    deleteAiHubChatThroughApi,
    deleteConnectionThroughApi,
    listConnections,
    listProjectDeployments,
    trackCreatedAiHubChats,
} from '../utils/aiHubUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../utils/apiUtils';
import {ensureAuthenticated} from '../utils/auth';
import {waitForAppWorkspaceId} from '../utils/copilotUtils';
import {
    type DeployedProjectI,
    createConnection,
    createProjectViaApi,
    deleteDeployment,
    deleteProjectViaApi,
    deployProject,
} from '../utils/deploymentUtils';
import getRandomString from '../utils/getRandomString';
import {type TestProjectI} from '../utils/projectUtils';
import {type HeldAnswerI, SCRIPTED_MODEL_NAME, startScriptedModel} from '../utils/scriptedModel';

export const ADDER_MODEL_NAME = SCRIPTED_MODEL_NAME;

export const ADDER_TOOL_NAME = 'MATHHELPER_ADDITION';

const ADDER_TOOL_PARAMETERS = {
    actionName: 'addition',
    componentName: 'mathHelper',
    componentVersion: 1,
    parameters: {
        firstNumber: "=fromAi('firstNumber', 'NUMBER', {'required': true})",
        secondNumber: "=fromAi('secondNumber', 'NUMBER', {'required': true})",
    },
};

interface CreateAdderOptionsI {
    connected?: boolean;
    projectId?: string;
    requiresApproval?: boolean;
    schedulePrompt?: string;
    title: string;
}

export interface ScriptedAgentsHelperI {
    connection: {id: number; name: string};
    createAdder: (options: CreateAdderOptionsI) => Promise<AiAgentI>;
    createListener: (title: string) => Promise<AiAgentI>;
    createProject: () => Promise<TestProjectI>;
    deploy: (projectId?: string) => Promise<DeployedProjectI>;
    holdNextAnswer: () => HeldAnswerI;
    project: TestProjectI;
    sum: number;
    toolArguments: string;
    workspaceId: number;
}

export type ScriptedAgentsFixturesType = {
    scriptedAgents: ScriptedAgentsHelperI;
};

async function createProject(page: Page, workspaceId: number): Promise<TestProjectI> {
    const name = `project_${getRandomString()}`;

    return {id: await createProjectViaApi(page, workspaceId, name), name};
}

export const scriptedAgentsTest = base.extend<ScriptedAgentsFixturesType>({
    scriptedAgents: async ({page}, use) => {
        await ensureAuthenticated(page);

        const {chats} = trackCreatedAiHubChats(page);

        const workspaceIdPromise = waitForAppWorkspaceId(page);

        await page.goto('/automation/projects');

        const workspaceId = await workspaceIdPromise;

        const project = await createProject(page, workspaceId);
        const projectIds = [project.id];

        const numbers = {firstNumber: randomInt(1000, 1000000), secondNumber: 23};

        const model = await startScriptedModel({arguments: numbers, name: ADDER_TOOL_NAME});

        const connectionId = await createConnection(page, workspaceId, 'ollama', {url: model.baseUrl});

        const connections = await listConnections(page, {
            componentName: 'ollama',
            environmentId: DEVELOPMENT_ENVIRONMENT_ID,
            workspaceId,
        });

        const connection = connections.find((ollamaConnection) => ollamaConnection.id === connectionId);

        expect(connection, `the Ollama connection ${connectionId} is listed`).toBeDefined();

        const addModel = (aiAgentId: string, modelConnectionId?: number) =>
            addAiAgentElementThroughApi(page, {
                aiAgentId,
                connectionId: modelConnectionId,
                kind: 'MODEL',
                parameters: {model: ADDER_MODEL_NAME, provider: 'ollama'},
            });

        await use({
            connection: connection!,
            createAdder: async ({
                connected = true,
                projectId = project.id,
                requiresApproval,
                schedulePrompt,
                title,
            }) => {
                const aiAgentId = await createAiAgentThroughApi(page, {projectId, title, workspaceId});

                await addModel(aiAgentId, connected ? connectionId : undefined);

                await addAiAgentElementThroughApi(page, {
                    aiAgentId,
                    kind: 'TOOL',
                    parameters: {...ADDER_TOOL_PARAMETERS, requiresApproval},
                });

                if (requiresApproval) {
                    await addAiAgentElementThroughApi(page, {aiAgentId, kind: 'APPROVAL_GATE'});
                }

                if (schedulePrompt) {
                    await addAiAgentChannelThroughApi(page, {
                        aiAgentId,
                        channelType: 'schedule',
                        parameters: {
                            expression: '0/1 * * * ?',
                            name: 'Every minute',
                            prompt: schedulePrompt,
                            timezone: 'UTC',
                        },
                    });
                }

                return readAiAgent(page, aiAgentId);
            },
            createListener: async (title) => {
                const aiAgentId = await createAiAgentThroughApi(page, {projectId: project.id, title, workspaceId});

                await addModel(aiAgentId, connectionId);

                return readAiAgent(page, aiAgentId);
            },
            createProject: async () => {
                const newProject = await createProject(page, workspaceId);

                projectIds.push(newProject.id);

                return newProject;
            },
            deploy: (projectId = project.id) =>
                deployProject({connectionIdResolver: async () => connectionId, page, projectId}),
            holdNextAnswer: model.holdNextAnswer,
            project,
            sum: numbers.firstNumber + numbers.secondNumber,
            toolArguments: JSON.stringify(numbers),
            workspaceId,
        });

        const warnOnFailure = (resource: string) => (error: unknown) =>
            console.warn(`Failed to delete ${resource} after the test:`, error);

        try {
            for (const projectId of projectIds) {
                const deployments = await listProjectDeployments(page, {projectId: Number(projectId), workspaceId});

                for (const deployment of deployments) {
                    await deleteDeployment(page, deployment.id).catch(warnOnFailure(`deployment ${deployment.id}`));
                }
            }

            for (const projectId of projectIds) {
                await deleteProjectViaApi(page, projectId).catch(warnOnFailure(`project ${projectId}`));
            }

            for (const chat of chats) {
                await deleteAiHubChatThroughApi(page, chat);
            }

            await deleteConnectionThroughApi(page, connectionId);
        } finally {
            await model.close();
        }
    },
});
