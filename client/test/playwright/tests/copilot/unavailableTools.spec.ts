import {expect, mergeTests} from '@playwright/test';

import {loginTest, projectTest, scriptedAssistantTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {type CopilotPanel} from '../../pages/copilotPanel';
import {openWorkflowEditorCopilot} from '../../utils/copilotUtils';
import {getProjectWorkflow, importWorkflowDefinition} from '../../utils/deploymentUtils';

import type {Page} from '@playwright/test';

const test = mergeTests(loginTest(), projectTest, scriptedAssistantTest);

const HUB_TURN_TIMEOUT = 60000;

const MAX_UNAVAILABLE_TOOL_ROUNDS = 5;

const UNAVAILABLE_TOOL_NAME = 'orderPizza';

const UNAVAILABLE_TOOL_RESULT = `No ToolCallback found for tool name: ${UNAVAILABLE_TOOL_NAME}. The tool is not available in this chat`;

const LIMIT_MESSAGE = `The model kept calling tools that are not available in this chat (${UNAVAILABLE_TOOL_NAME}), so this turn was stopped.`;

const WORKFLOW_LABEL = 'Unavailable tools';

const workflowDefinition = (description: string) => ({
    description,
    inputs: [],
    label: WORKFLOW_LABEL,
    tasks: [],
    triggers: [{label: 'Manual', name: 'trigger_1', parameters: {}, type: 'manual/v1/manual'}],
});

const orderPizzas = (count: number) =>
    Array.from({length: count}, (_, index) => ({arguments: {size: index + 1}, name: UNAVAILABLE_TOOL_NAME}));

interface TestWorkflowCopilotI {
    copilotPanel: CopilotPanel;
    workflowId: string;
}

async function openCopilotOnNewWorkflow(page: Page, projectId: string): Promise<TestWorkflowCopilotI> {
    await importWorkflowDefinition(page, projectId, workflowDefinition('Before'));

    const workflow = await getProjectWorkflow(page, projectId, WORKFLOW_LABEL);

    const copilotPanel = await openWorkflowEditorCopilot(page, {
        projectId,
        workflowId: String(workflow.projectWorkflowId),
        workflowName: WORKFLOW_LABEL,
    });

    return {copilotPanel, workflowId: workflow.id};
}

test.describe('Model calls to tools that a chat does not have', () => {
    test.beforeEach(() => {
        test.setTimeout(300000);
    });

    test('the workflow Copilot runs no tool of a batch that also names an unavailable one', async ({
        authenticatedPage: page,
        project,
        scriptedAssistant,
    }) => {
        const {copilotPanel, workflowId} = await openCopilotOnNewWorkflow(page, project.id);

        await copilotPanel.setBuildMode(true);

        scriptedAssistant.callTools({arguments: {workflowId}, name: 'getWorkflow'});

        await copilotPanel.sendAndWaitForTurnEnd('Read the workflow');

        const {version} = JSON.parse(scriptedAssistant.lastMessage());

        const updateWorkflow = {
            arguments: {definition: JSON.stringify(workflowDefinition('After')), version, workflowId},
            name: 'updateWorkflow',
        };

        await test.step('The batch changes nothing', async () => {
            scriptedAssistant.callToolsTogether(updateWorkflow, ...orderPizzas(1));

            await copilotPanel.sendAndWaitForTurnEnd('Change the description and order a pizza');

            const [updateWorkflowResult, unavailableToolResult] = scriptedAssistant.toolResults().slice(-2);

            expect(updateWorkflowResult).toContain('updateWorkflow was not run');
            expect(unavailableToolResult).toContain(UNAVAILABLE_TOOL_RESULT);

            await expect(copilotPanel.runErrors).toHaveCount(0);

            expect(await getProjectWorkflow(page, project.id, WORKFLOW_LABEL)).toMatchObject({description: 'Before'});
        });

        await test.step('The same call on its own changes the workflow', async () => {
            scriptedAssistant.callTools(updateWorkflow);

            await copilotPanel.sendAndWaitForTurnEnd('Only change the description');

            await expect(copilotPanel.runErrors).toHaveCount(0);

            expect(await getProjectWorkflow(page, project.id, WORKFLOW_LABEL)).toMatchObject({description: 'After'});
        });
    });

    test('the workflow Copilot stops a turn that keeps calling an unavailable tool and answers the next one', async ({
        authenticatedPage: page,
        project,
        scriptedAssistant,
    }) => {
        const {copilotPanel} = await openCopilotOnNewWorkflow(page, project.id);

        scriptedAssistant.callTools(...orderPizzas(MAX_UNAVAILABLE_TOOL_ROUNDS + 1));

        await copilotPanel.sendAndWaitForTurnEnd('Order pizzas');

        await expect(copilotPanel.assistantMessages.last()).toContainText(LIMIT_MESSAGE);
        await expect(copilotPanel.runErrors).toHaveCount(0);

        expect(scriptedAssistant.agentRequests()).toHaveLength(MAX_UNAVAILABLE_TOOL_ROUNDS + 1);

        await copilotPanel.sendAndWaitForTurnEnd('Forget the pizzas');

        await expect(copilotPanel.assistantMessages.last()).toContainText('Done.');
        await expect(copilotPanel.runErrors).toHaveCount(0);
    });

    test('the AI Hub stops a turn that keeps calling an unavailable tool and answers the next one', async ({
        authenticatedPage: page,
        scriptedAssistant,
    }) => {
        const aiHubPage = new AiHubPage(page);

        await aiHubPage.goto();

        scriptedAssistant.callTools(...orderPizzas(MAX_UNAVAILABLE_TOOL_ROUNDS + 1));

        await aiHubPage.sendAndWaitForTurnEnd('Order pizzas', HUB_TURN_TIMEOUT);

        await expect(aiHubPage.assistantMessages.last()).toContainText(LIMIT_MESSAGE);
        await expect(aiHubPage.runErrors).toHaveCount(0);

        expect(scriptedAssistant.agentRequests()).toHaveLength(MAX_UNAVAILABLE_TOOL_ROUNDS + 1);

        await aiHubPage.sendAndWaitForTurnEnd('Forget the pizzas', HUB_TURN_TIMEOUT);

        await expect(aiHubPage.assistantMessages.last()).toContainText('Done.');
        await expect(aiHubPage.runErrors).toHaveCount(0);
    });

    test('a specialist of the AI Hub goes on after a call to an unavailable tool', async ({
        authenticatedPage: page,
        scriptedAssistant,
    }) => {
        const specialistRequest = 'Explain how a workflow orders a pizza';

        const aiHubPage = new AiHubPage(page);

        await aiHubPage.goto();

        scriptedAssistant.callTools(
            {arguments: {request: specialistRequest}, name: 'buildWorkflow'},
            ...orderPizzas(1)
        );

        await aiHubPage.sendAndWaitForTurnEnd('Ask the workflow specialist', HUB_TURN_TIMEOUT);

        const agentRequests = scriptedAssistant.agentRequests();

        expect(agentRequests).toHaveLength(4);

        const [hubFirstRequest, specialistFirstRequest, specialistSecondRequest, hubLastRequest] = agentRequests;

        expect(specialistFirstRequest).toContain(specialistRequest);
        expect(specialistFirstRequest.startsWith(hubFirstRequest)).toBe(false);
        expect(specialistSecondRequest.startsWith(specialistFirstRequest)).toBe(true);
        expect(specialistSecondRequest).toContain(UNAVAILABLE_TOOL_RESULT);
        expect(hubLastRequest.startsWith(hubFirstRequest)).toBe(true);
        expect(hubLastRequest).not.toContain(UNAVAILABLE_TOOL_RESULT);

        expect(scriptedAssistant.lastMessage()).toContain('Done.');

        await expect(aiHubPage.assistantMessages.last()).toContainText('Done.');
        await expect(aiHubPage.runErrors).toHaveCount(0);
    });
});
