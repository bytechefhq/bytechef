import {expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAgentsTest, scriptedAssistantTest} from '../../fixtures';
import {ADDER_MODEL_NAME} from '../../fixtures/scriptedAgents';
import {AiAgentPage} from '../../pages/aiAgentPage';
import {CopilotPanel} from '../../pages/copilotPanel';
import {createAiAgentThroughApi, findAiAgentElements, findAiAgentTool, readAiAgent} from '../../utils/aiAgentUtils';
import {openWorkflowEditorCopilot} from '../../utils/copilotUtils';
import {getProjectWorkflow, importWorkflowDefinition} from '../../utils/deploymentUtils';
import {heardReply} from '../../utils/scriptedModel';
import {runWorkflowInEditor} from '../../utils/workflowRunUtils';

const test = mergeTests(loginTest(), scriptedAgentsTest, scriptedAssistantTest);

const CALLER_LABEL = 'Caller';

const callerDefinition = (agentUuid: string, message: string) => ({
    description: '',
    inputs: [],
    label: CALLER_LABEL,
    tasks: [{label: 'Call AI Agent', name: 'callAiAgent_1', parameters: {agentUuid, message}, type: 'callAiAgent/v1'}],
    triggers: [{label: 'Manual', name: 'trigger_1', parameters: {}, type: 'manual/v1/manual'}],
});

test.describe('Copilot and AI agents', () => {
    test.beforeEach(() => {
        test.setTimeout(300000);
    });

    test('the workflow Copilot changes the called agent in Build mode and nothing in Ask mode', async ({
        authenticatedPage: page,
        scriptedAgents,
        scriptedAssistant,
    }) => {
        const {project} = scriptedAgents;

        const firstAgent = await scriptedAgents.createListener(`First ${project.name}`);
        const secondAgent = await scriptedAgents.createListener(`Second ${project.name}`);

        await importWorkflowDefinition(page, project.id, callerDefinition(firstAgent.uuid, 'Hello'));

        const workflow = await getProjectWorkflow(page, project.id, CALLER_LABEL);

        const copilotPanel = await openWorkflowEditorCopilot(page, {
            projectId: project.id,
            workflowId: String(workflow.projectWorkflowId),
            workflowName: CALLER_LABEL,
        });

        const callTool = async (name: string, toolArguments: Record<string, unknown>, message: string) => {
            scriptedAssistant.callTools({arguments: toolArguments, name});

            await copilotPanel.sendAndWaitForTurnEnd(message);

            return scriptedAssistant.lastMessage();
        };

        const updateWorkflowArguments = async () => {
            const {version} = JSON.parse(
                await callTool('getWorkflow', {workflowId: workflow.id}, `Read the workflow ${Date.now()}`)
            );

            return {
                definition: JSON.stringify(callerDefinition(secondAgent.uuid, 'Hello again')),
                version,
                workflowId: workflow.id,
            };
        };

        await test.step('Ask mode', async () => {
            await expect(copilotPanel.buildModeSwitch).not.toBeChecked();

            const unknownToolResult = await callTool(
                'updateWorkflow',
                await updateWorkflowArguments(),
                'Call the second agent'
            );

            expect(unknownToolResult).toContain('The tool is not available in this chat');
            expect(unknownToolResult).toContain('switch to Build mode');

            await expect(copilotPanel.runErrors).toHaveCount(0);

            expect(scriptedAssistant.offeredToolNames()).not.toContain('updateWorkflow');

            expect(await runWorkflowInEditor(page, workflow.id)).toMatchObject({
                callAiAgent_1: {message: heardReply('Hello')},
            });
        });

        await test.step('Build mode', async () => {
            await copilotPanel.setBuildMode(true);

            const aiAgents = JSON.parse(await callTool('listAiAgents', {}, 'Which agents are there?'));

            expect(aiAgents).toContainEqual(
                expect.objectContaining({title: secondAgent.title, uuid: secondAgent.uuid})
            );

            const savedWorkflow = JSON.parse(
                await callTool('updateWorkflow', await updateWorkflowArguments(), 'Now call the second agent')
            );

            expect(savedWorkflow.warnings).toEqual([]);

            const changedWorkflow = await getProjectWorkflow(page, project.id, CALLER_LABEL);

            expect(changedWorkflow.tasks?.[0]).toMatchObject({
                parameters: {agentUuid: secondAgent.uuid, message: 'Hello again'},
            });

            expect(await runWorkflowInEditor(page, workflow.id)).toMatchObject({
                callAiAgent_1: {message: heardReply('Hello again')},
            });
        });
    });

    test('the agent Copilot adds a model and a tool, and the open page shows them', async ({
        authenticatedPage: page,
        scriptedAgents,
        scriptedAssistant,
    }) => {
        const {connection, project, workspaceId} = scriptedAgents;

        const aiAgentId = await createAiAgentThroughApi(page, {
            projectId: project.id,
            title: `Empty ${project.name}`,
            workspaceId,
        });

        const aiAgentPage = new AiAgentPage(page);
        const copilotPanel = new CopilotPanel(page);

        await aiAgentPage.goto(project.id, aiAgentId);

        await page.getByRole('button', {name: 'Ask Copilot'}).click();

        await copilotPanel.setBuildMode(true);

        scriptedAssistant.callTools({
            arguments: {
                agentId: Number(aiAgentId),
                connectionId: connection.id,
                kind: 'MODEL',
                parameters: {model: ADDER_MODEL_NAME, provider: 'ollama'},
            },
            name: 'addAiAgentElement',
        });

        await copilotPanel.sendAndWaitForTurnEnd('Use my Ollama connection');

        await expect(aiAgentPage.modelButton).toContainText(ADDER_MODEL_NAME);

        scriptedAssistant.callTools({
            arguments: {
                agentId: Number(aiAgentId),
                kind: 'TOOL',
                parameters: {
                    actionName: 'addition',
                    componentName: 'mathHelper',
                    componentVersion: 1,
                    modelFilledInputs: ['firstNumber', 'secondNumber'],
                },
            },
            name: 'addAiAgentElement',
        });

        await copilotPanel.sendAndWaitForTurnEnd('Let it add numbers');

        await expect(aiAgentPage.toolRow('mathHelper', 'addition')).toBeVisible();

        const aiAgent = await readAiAgent(page, aiAgentId);

        expect(findAiAgentElements(aiAgent, 'MODEL')[0].connectionId).toBe(String(connection.id));
        expect(findAiAgentTool(aiAgent, 'mathHelper')).toBeDefined();
    });
});
