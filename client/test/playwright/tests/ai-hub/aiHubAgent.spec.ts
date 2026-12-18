import {expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAgentsTest, scriptedAssistantTest} from '../../fixtures';
import {ADDER_MODEL_NAME} from '../../fixtures/scriptedAgents';
import {AiHubPage} from '../../pages/aiHubPage';
import {findAiAgentElements, readAiAgent} from '../../utils/aiAgentUtils';

const test = mergeTests(loginTest(), scriptedAgentsTest, scriptedAssistantTest);

test.describe('AI Hub creating an AI agent with a scripted model', () => {
    test('is told that the agent has no model, lets the user pick a connection and adds the model', async ({
        authenticatedPage: page,
        scriptedAgents,
        scriptedAssistant,
    }) => {
        test.setTimeout(300000);

        const {connection, project} = scriptedAgents;

        const aiHubPage = new AiHubPage(page);

        const callTool = async (name: string, toolArguments: Record<string, unknown>, message: string) => {
            scriptedAssistant.callTools({arguments: toolArguments, name});

            await aiHubPage.sendAndWaitForTurnEnd(message, 60000);

            await expect(aiHubPage.runErrors).toHaveCount(0);

            return scriptedAssistant.lastMessage();
        };

        await aiHubPage.goto();

        await aiHubPage.setBuildMode(true);

        const createdAgent = JSON.parse(
            await callTool(
                'createAiAgent',
                {projectId: Number(project.id), title: `Greeter ${project.name}`},
                'Create an agent that greets people'
            )
        );

        expect(createdAgent.nextStep).toContain('This agent has no MODEL');

        await callTool('selectConnection', {componentName: 'ollama'}, 'Use Ollama');

        scriptedAssistant.callTools({
            arguments: {
                agentId: createdAgent.id,
                connectionId: connection.id,
                kind: 'MODEL',
                parameters: {model: ADDER_MODEL_NAME, provider: 'ollama'},
            },
            name: 'addAiAgentElement',
        });

        await aiHubPage.assistantMessages.getByRole('combobox').click();

        await page.getByRole('option', {name: connection.name}).click();

        await expect(aiHubPage.userMessage(`User picked: ${connection.name} (ID: ${connection.id})`)).toBeVisible();

        await aiHubPage.waitForTurnEnd(60000);

        const aiAgent = await readAiAgent(page, createdAgent.id);

        expect(findAiAgentElements(aiAgent, 'MODEL')).toEqual([
            expect.objectContaining({
                connectionId: String(connection.id),
                parameters: expect.objectContaining({model: ADDER_MODEL_NAME, provider: 'ollama'}),
            }),
        ]);
    });
});
