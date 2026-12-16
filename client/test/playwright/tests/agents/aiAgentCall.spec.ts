import {expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAgentsTest} from '../../fixtures';
import {WorkflowPage} from '../../pages/workflowPage';
import {createAiAgentThroughApi, readAiAgent} from '../../utils/aiAgentUtils';
import {getProjectWorkflow, importWorkflowDefinition} from '../../utils/deploymentUtils';
import {getTaskOutput, postWebhook, waitForJobStatus, waitForNewProjectJob} from '../../utils/jobUtils';
import {heardReply} from '../../utils/scriptedModel';
import {runWorkflowInEditor} from '../../utils/workflowRunUtils';

const test = mergeTests(loginTest(), scriptedAgentsTest);

const CALLER_LABEL = 'Caller';

const INTRODUCTION = 'My name is Ana';

const QUESTION = 'What is my name?';

const callAiAgentTask = (name: string, parameters: {agentUuid: string; conversationId?: string; message: string}) => ({
    name,
    parameters,
    type: 'callAiAgent/v1',
});

const callerWorkflow = (...tasks: Array<ReturnType<typeof callAiAgentTask>>) => ({
    label: CALLER_LABEL,
    tasks,
    triggers: [{name: 'trigger_1', parameters: {}, type: 'webhook/v1/autoRespondWithHTTP200'}],
});

test.describe('An AI agent called from a workflow', () => {
    test.beforeEach(() => {
        test.setTimeout(240000);
    });

    test('remembers its own conversation, apart from other agents and from the editor', async ({
        authenticatedPage: page,
        scriptedAgents,
    }) => {
        const {project, workspaceId} = scriptedAgents;

        const conversationId = `conversation-${project.name}`;

        const introducedAgent = await scriptedAgents.createListener(`Introduced ${project.name}`);
        const otherAgent = await scriptedAgents.createListener(`Other ${project.name}`);

        await importWorkflowDefinition(
            page,
            project.id,
            callerWorkflow(
                callAiAgentTask('introduce', {agentUuid: introducedAgent.uuid, conversationId, message: INTRODUCTION}),
                callAiAgentTask('askOther', {agentUuid: otherAgent.uuid, conversationId, message: QUESTION}),
                callAiAgentTask('askIntroduced', {agentUuid: introducedAgent.uuid, conversationId, message: QUESTION})
            )
        );

        const expectedReplies = {
            askIntroduced: {message: heardReply(INTRODUCTION, QUESTION)},
            askOther: {message: heardReply(QUESTION)},
            introduce: {message: heardReply(INTRODUCTION)},
        };

        await test.step('Run it in the editor before the agents are published', async () => {
            const {id: workflowId} = await getProjectWorkflow(page, project.id, CALLER_LABEL);

            expect(await runWorkflowInEditor(page, workflowId)).toMatchObject(expectedReplies);
        });

        await test.step('Run it deployed, with none of the messages of the editor run', async () => {
            const deployedProject = await scriptedAgents.deploy();

            const caller = deployedProject.workflows.find((workflow) => workflow.label === CALLER_LABEL)!;

            await postWebhook(page.request, caller.webhookUrl, {});

            const jobId = await waitForNewProjectJob({knownJobIds: [], page, projectId: project.id, workspaceId});

            await waitForJobStatus(page, jobId, 'COMPLETED');

            for (const [taskName, expectedReply] of Object.entries(expectedReplies)) {
                expect(await getTaskOutput(page, jobId, taskName), taskName).toMatchObject(expectedReply);
            }
        });
    });

    test('tells the user in the editor that the called agent has no model', async ({
        authenticatedPage: page,
        scriptedAgents,
    }) => {
        const {project, workspaceId} = scriptedAgents;

        const aiAgentId = await createAiAgentThroughApi(page, {
            projectId: project.id,
            title: `Without a model ${project.name}`,
            workspaceId,
        });

        const {uuid: agentUuid} = await readAiAgent(page, aiAgentId);

        await importWorkflowDefinition(
            page,
            project.id,
            callerWorkflow(callAiAgentTask('callAiAgent_1', {agentUuid, message: QUESTION}))
        );

        const {projectWorkflowId} = await getProjectWorkflow(page, project.id, CALLER_LABEL);

        const workflowPage = new WorkflowPage(page);

        await workflowPage.goToWorkflowEditor(project.id, String(projectWorkflowId));

        await page.getByRole('button', {exact: true, name: 'Test'}).click();

        await expect(page.getByText('The AI agent has no model. Select a model and try again.').first()).toBeVisible({
            timeout: 60000,
        });
    });
});
