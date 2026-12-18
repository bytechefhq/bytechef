import {type Page, expect, mergeTests} from '@playwright/test';

import {loginTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {CopilotPanel} from '../../pages/copilotPanel';
import {WorkflowPage} from '../../pages/workflowPage';
import {
    calledToolNames,
    createEnabledProjectDeploymentThroughApi,
    createProjectThroughApi,
    createProjectWorkflowThroughApi,
    deleteProjectDeploymentThroughApi,
    deleteProjectThroughApi,
    listProjectWorkflowIds,
    publishProjectThroughApi,
    readAppEnvironmentId,
    readChatToolEvents,
    readWorkflowNodes,
    readXsrfToken,
    waitForHubWorkspaceId,
} from '../../utils/aiHubUtils';
import {enableCopilotInApplicationInfo, hideReactQueryDevtools} from '../../utils/copilotUtils';
import getRandomString from '../../utils/getRandomString';

const test = mergeTests(loginTest());

const LIVE_TURN_TIMEOUT = 840000;

const TURN_START_TIMEOUT = 15000;

const AUTOMATION_API_PATH = '/api/automation/internal';

const WORKFLOW_LABEL = 'Sync orders';

const FAILING_WORKFLOW = {
    description: 'Fetches the latest orders',
    inputs: [],
    label: WORKFLOW_LABEL,
    tasks: [
        {
            label: 'Fetch orders',
            name: 'httpClient_1',
            parameters: {responseType: {responseFormat: 'JSON'}, uri: 'https://api.example.com/orders'},
            type: 'httpClient/v1/get',
        },
    ],
    triggers: [],
};

const DIAGNOSIS = /response(Type|Format)/;

const APPLY_THE_FIX = 'Yes, apply the fix you recommend. Do not ask questions.';

const EXECUTION_READING_TOOL_NAMES = new Set(['debugWorkflowExecution', 'getWorkflowExecution']);

interface ProjectRefI {
    projectId: number;
    projectName: string;
    workspaceId: number;
}

interface FailedRunI extends ProjectRefI {
    projectDeploymentId: number;
    workflowExecutionId: number;
}

async function seedProject(page: Page): Promise<ProjectRefI> {
    await hideReactQueryDevtools(page);

    const hubWorkspaceId = waitForHubWorkspaceId(page);

    await new AiHubPage(page).goto();

    const workspaceId = await hubWorkspaceId;
    const projectName = `debug_sample_${getRandomString().slice(0, 8)}`;
    const projectId = await createProjectThroughApi(page, {name: projectName, workspaceId});

    await createProjectWorkflowThroughApi(page, {definition: FAILING_WORKFLOW, projectId});

    return {projectId, projectName, workspaceId};
}

async function runDeployedWorkflow(page: Page, project: ProjectRefI): Promise<FailedRunI> {
    const {projectId, projectName, workspaceId} = project;
    const environmentId = await readAppEnvironmentId(page);

    const [publishedWorkflowId] = await listProjectWorkflowIds(page, projectId);

    await publishProjectThroughApi(page, projectId, 'v1');

    const projectDeploymentId = await createEnabledProjectDeploymentThroughApi(page, {
        connections: [],
        environmentId,
        name: projectName,
        projectId,
        projectVersion: 1,
        workflowId: publishedWorkflowId,
    });

    const runResponse = await page.request.post(
        `${AUTOMATION_API_PATH}/project-deployments/${projectDeploymentId}/workflows/${publishedWorkflowId}/jobs`,
        {headers: {'X-XSRF-TOKEN': await readXsrfToken(page)}}
    );

    expect(runResponse.ok(), `running the deployed workflow answered ${runResponse.status()}`).toBe(true);

    let workflowExecutionId: number | undefined;

    await expect
        .poll(
            async () => {
                const response = await page.request.get(
                    `${AUTOMATION_API_PATH}/workspaces/${workspaceId}/workflow-executions?projectId=${projectId}` +
                        `&jobStatus=FAILED&environmentId=${environmentId}`
                );

                if (response.ok()) {
                    const {content} = (await response.json()) as {content?: Array<{id: number}>};

                    workflowExecutionId = content?.[0]?.id;
                }

                return workflowExecutionId;
            },
            {message: 'the deployed run failed', timeout: 60000}
        )
        .toBeDefined();

    return {...project, projectDeploymentId, workflowExecutionId: workflowExecutionId!};
}

async function readDraftProjectWorkflowId(page: Page, projectId: number): Promise<number> {
    const response = await page.request.get(`${AUTOMATION_API_PATH}/projects/${projectId}/workflows`);
    const [draftWorkflow] = (await response.json()) as Array<{projectWorkflowId: number}>;

    return draftWorkflow.projectWorkflowId;
}

async function sendLiveTurn(copilotPanel: CopilotPanel, text: string): Promise<void> {
    await copilotPanel.send(text);

    await expect(copilotPanel.stopGeneratingButton)
        .toBeVisible({timeout: TURN_START_TIMEOUT})
        .catch(() => undefined);

    await expect(copilotPanel.stopGeneratingButton).toBeHidden({timeout: LIVE_TURN_TIMEOUT});

    await expect(copilotPanel.sendButton).toBeVisible();

    await expect(copilotPanel.runErrors).toHaveCount(0);
}

async function readDraftResponseType(page: Page, projectId: number): Promise<unknown> {
    const [draftWorkflowId] = await listProjectWorkflowIds(page, projectId);
    const workflowNodes = await readWorkflowNodes(page, draftWorkflowId);

    return workflowNodes.find((workflowNode) => workflowNode.name === 'httpClient_1')?.parameters.responseType;
}

async function cleanUp(page: Page, project: ProjectRefI | undefined, failedRun: FailedRunI | undefined): Promise<void> {
    if (failedRun) {
        await deleteProjectDeploymentThroughApi(page, failedRun.projectDeploymentId);
    }

    if (project) {
        await deleteProjectThroughApi(page, project.projectId);
    }
}

test.describe('@live Debugging a failed run', () => {
    test.skip(!process.env.PLAYWRIGHT_LIVE, 'Set PLAYWRIGHT_LIVE=1 to run against a live server and model');

    test.describe.configure({timeout: 1200000});

    test('the AI Hub explains a failed run, changes nothing until told, then applies the fix', async ({
        authenticatedPage: page,
    }) => {
        let project: ProjectRefI | undefined;
        let failedRun: FailedRunI | undefined;

        try {
            project = await seedProject(page);
            failedRun = await runDeployedWorkflow(page, project);

            const aiHubPage = new AiHubPage(page);

            await aiHubPage.goto();
            await aiHubPage.setBuildMode(true);

            await test.step('Diagnose without changing anything', async () => {
                await aiHubPage.sendAndWaitForTurnEnd(
                    `Debug the latest failed execution of the "${WORKFLOW_LABEL}" workflow in the ` +
                        `${failedRun!.projectName} project. Explain what failed, then suggest a fix before changing ` +
                        'anything.',
                    LIVE_TURN_TIMEOUT
                );

                await expect(aiHubPage.runErrors).toHaveCount(0);

                await expect(aiHubPage.assistantMessages.last()).toContainText(DIAGNOSIS);

                const toolNames = calledToolNames(
                    await readChatToolEvents(page, {id: aiHubPage.currentChatId(), workspaceId: failedRun!.workspaceId})
                );

                expect(
                    toolNames.some((toolName) => EXECUTION_READING_TOOL_NAMES.has(toolName)),
                    `the agent read the failed run, it called ${toolNames.join(', ')}`
                ).toBe(true);
                expect(toolNames, 'nothing was changed before the user agreed').not.toContain('buildWorkflow');

                expect(await readDraftResponseType(page, failedRun!.projectId)).toEqual({responseFormat: 'JSON'});
            });

            await test.step('Apply the fix once told to', async () => {
                await aiHubPage.sendAndWaitForTurnEnd(APPLY_THE_FIX, LIVE_TURN_TIMEOUT);

                await expect(aiHubPage.runErrors).toHaveCount(0);

                expect(await readDraftResponseType(page, failedRun!.projectId)).toEqual(expect.any(String));
            });
        } finally {
            await cleanUp(page, project, failedRun);
        }
    });

    test('the editor Copilot explains a failed test run, changes nothing until told, then applies the fix', async ({
        authenticatedPage: page,
    }) => {
        let project: ProjectRefI | undefined;

        try {
            project = await seedProject(page);

            const {projectId} = project;

            await enableCopilotInApplicationInfo(page);

            await new WorkflowPage(page).goToWorkflowEditor(
                String(projectId),
                String(await readDraftProjectWorkflowId(page, projectId))
            );

            await test.step('Run a test that fails', async () => {
                await page.getByRole('button', {exact: true, name: 'Test'}).click();

                await expect(page.getByText('Workflow failed', {exact: true})).toBeVisible({timeout: 60000});
            });

            const copilotPanel = new CopilotPanel(page);

            await copilotPanel.openFromWorkflowEditor();
            await copilotPanel.setBuildMode(true);

            await test.step('Diagnose without changing anything', async () => {
                await sendLiveTurn(
                    copilotPanel,
                    'My last test run of this workflow failed. Explain what failed, then suggest a fix before ' +
                        'changing anything.'
                );

                await expect(copilotPanel.assistantMessages.last()).toContainText(DIAGNOSIS);

                expect(await readDraftResponseType(page, projectId)).toEqual({responseFormat: 'JSON'});
            });

            await test.step('Apply the fix once told to', async () => {
                await sendLiveTurn(copilotPanel, APPLY_THE_FIX);

                await expect
                    .poll(() => readDraftResponseType(page, projectId), {timeout: 30000})
                    .toEqual(expect.any(String));
            });
        } finally {
            await cleanUp(page, project, undefined);
        }
    });

    test('the executions Copilot explains a failed deployed run without changing the workflow', async ({
        authenticatedPage: page,
    }) => {
        let project: ProjectRefI | undefined;
        let failedRun: FailedRunI | undefined;

        try {
            project = await seedProject(page);
            failedRun = await runDeployedWorkflow(page, project);

            await enableCopilotInApplicationInfo(page);

            await page.goto(`/automation/workflow-executions?id=${failedRun.workflowExecutionId}`);

            const executionDialog = page.getByRole('dialog');

            await expect(executionDialog.getByText(WORKFLOW_LABEL).first()).toBeVisible({timeout: 30000});

            await executionDialog
                .getByRole('button')
                .filter({has: page.locator('svg.lucide-sparkles')})
                .click();

            const copilotPanel = new CopilotPanel(page, executionDialog);

            await expect(copilotPanel.composerInput).toBeVisible();

            await sendLiveTurn(
                copilotPanel,
                'Why did this execution fail? Name the parameter that caused it and how to fix it.'
            );

            await expect(copilotPanel.assistantMessages.last()).toContainText(DIAGNOSIS);

            expect(await readDraftResponseType(page, project.projectId)).toEqual({responseFormat: 'JSON'});
        } finally {
            await cleanUp(page, project, failedRun);
        }
    });
});
