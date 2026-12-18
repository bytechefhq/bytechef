import {expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAgentsTest} from '../../fixtures';
import {ADDER_MODEL_NAME} from '../../fixtures/scriptedAgents';
import {AiAgentPage} from '../../pages/aiAgentPage';
import {AiHubPage} from '../../pages/aiHubPage';
import {ChatsPage} from '../../pages/chatsPage';
import {findAiAgentElements, findAiAgentTool, readAiAgent} from '../../utils/aiAgentUtils';

const test = mergeTests(loginTest(), scriptedAgentsTest);

const INSTRUCTIONS = 'Add the numbers you are given.';

test.describe('AI agent built by hand', () => {
    test('is created, tested, published, deployed and used', async ({authenticatedPage: page, scriptedAgents}) => {
        test.setTimeout(240000);

        const {connection, project, sum} = scriptedAgents;

        const aiAgentPage = new AiAgentPage(page);
        const aiHubPage = new AiHubPage(page);
        const chatsPage = new ChatsPage(page);
        const title = `Adder ${project.name}`;

        let aiAgentId = '';

        await test.step('Build the agent', async () => {
            aiAgentId = await aiAgentPage.createInProject({
                description: 'Adds numbers',
                projectName: project.name,
                title,
            });

            await aiAgentPage.writeInstructions(INSTRUCTIONS);
            await aiAgentPage.chooseModel({
                connectionName: connection.name,
                model: ADDER_MODEL_NAME,
                providerLabel: 'Ollama',
            });
            await aiAgentPage.addTool({componentLabel: 'Math Helper', toolLabel: 'Addition'});
        });

        await test.step('Test it before it is published', async () => {
            await aiAgentPage.sendTestMessage('Add the numbers');

            await expect(page.getByText(`The tool answered: ${sum}`)).toBeVisible({timeout: 60000});
        });

        await test.step('Ask for approval and run on a schedule', async () => {
            await aiAgentPage.turnOnSetting('Tool approval');
            await aiAgentPage.requireApproval('mathHelper', 'addition');
            await aiAgentPage.addDailySchedule({name: 'Daily sum', prompt: 'Add the numbers', time: '09:00'});
        });

        await test.step('Publish and deploy it', async () => {
            await aiAgentPage.publish();
            await aiAgentPage.deploy(title);

            await page.goto(`/automation/projects?projectId=${project.id}&tab=deployments`);

            const enableSwitch = page.getByRole('switch', {name: `Enable ${project.name}`});

            await enableSwitch.click();

            await expect(enableSwitch).toBeChecked();
        });

        await test.step('Everything set in the UI is stored', async () => {
            const aiAgent = await readAiAgent(page, aiAgentId);

            expect(aiAgent.description).toBe('Adds numbers');
            expect(aiAgent.instructions).toBe(INSTRUCTIONS);
            expect(aiAgent.channels.map((channel) => channel.channelType).sort()).toEqual([
                'chat',
                'schedule',
                'workflowCall',
            ]);
            expect(findAiAgentElements(aiAgent, 'APPROVAL_GATE')).toHaveLength(1);
            expect(findAiAgentElements(aiAgent, 'MODEL')[0].connectionId).toBe(String(connection.id));
            expect(findAiAgentTool(aiAgent, 'mathHelper')?.parameters).toMatchObject({requiresApproval: true});
        });

        await test.step('Chat with the deployed agent and approve its tool call', async () => {
            await aiHubPage.startWorkflowChat(`${project.name} - ${title}`);

            await aiHubPage.send('Add the numbers');

            await chatsPage.approveButton.click({timeout: 60000});

            await expect(chatsPage.approvedStatus).toBeVisible();
            await expect(aiHubPage.assistantMessages.last()).toContainText(`"result":"${sum}.0"`, {
                timeout: 60000,
            });
        });
    });
});
