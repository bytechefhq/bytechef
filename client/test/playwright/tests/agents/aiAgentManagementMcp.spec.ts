import {expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAgentsTest} from '../../fixtures';
import {importWorkflowDefinition} from '../../utils/deploymentUtils';
import {connectManagementMcp, deleteAdminApiKey, readStructuredResult} from '../../utils/managementMcpUtils';
import {type McpClient} from '../../utils/mcpClient';

const test = mergeTests(loginTest(), scriptedAgentsTest);

interface DeployedWorkflowI {
    enabled: boolean;
    missing: string[];
    workflow: string;
}

interface CreatedDeploymentI {
    projectDeploymentId: number;
    workflows: DeployedWorkflowI[];
}

test.describe('Deploying AI agents over the management MCP server', () => {
    let apiKeyName: string;
    let mcpClient: McpClient;
    let scope: {environment: string; workspaceId: number};

    const callTool = async <T>(toolName: string, toolArguments: Record<string, unknown>) => {
        const toolResult = readStructuredResult<T & {error?: string}>(
            await mcpClient.callTool(toolName, toolArguments)
        );

        expect(toolResult.error ?? null, toolName).toBeNull();

        return toolResult;
    };

    const publish = (projectId: string) => callTool('publishProject', {projectId: Number(projectId)});

    const deploy = (projectId: string, projectVersion: number) =>
        callTool<CreatedDeploymentI>('createProjectDeployment', {
            environment: 'DEVELOPMENT',
            projectId: Number(projectId),
            projectVersion,
        });

    test.beforeEach(async ({authenticatedPage: page, request, scriptedAgents}) => {
        test.setTimeout(180000);

        apiKeyName = `playwright_ai_agent_mcp_${scriptedAgents.project.id}`;
        mcpClient = await connectManagementMcp(page, request, apiKeyName);
        scope = {environment: 'DEVELOPMENT', workspaceId: scriptedAgents.workspaceId};
    });

    test.afterEach(async ({page}) => {
        await deleteAdminApiKey(page, apiKeyName);
    });

    test('builds an agent from its parts and deploys it', async ({authenticatedPage: page, scriptedAgents}) => {
        const {connection, project} = scriptedAgents;

        const {id: aiAgentId} = await callTool<{id: string}>('createAiAgent', {
            projectId: Number(project.id),
            title: 'Assembled',
            ...scope,
        });

        await callTool('updateAiAgent', {id: Number(aiAgentId), instructions: 'Add numbers.'});

        await callTool('addAiAgentElement', {
            agentId: Number(aiAgentId),
            connectionId: connection.id,
            kind: 'MODEL',
            parameters: {model: 'scripted', provider: 'ollama'},
        });

        await publish(project.id);

        const {projectDeploymentId, workflows} = await deploy(project.id, 1);

        expect(workflows).toEqual([{enabled: true, missing: [], workflow: 'Assembled'}]);

        expect(await callTool('toggleProjectDeployment', {enabled: true, projectDeploymentId, ...scope})).toMatchObject(
            {
                disabledWorkflowCount: 0,
                enabled: true,
                enabledWorkflowCount: 1,
            }
        );

        await expect(page).not.toHaveURL(/login/);
    });

    test('switches on the agents a new version adds, except one without a connection', async ({scriptedAgents}) => {
        const {project} = scriptedAgents;

        await scriptedAgents.createAdder({title: 'First'});

        await publish(project.id);

        const {projectDeploymentId} = await deploy(project.id, 1);

        await callTool('toggleProjectDeployment', {enabled: true, projectDeploymentId, ...scope});

        await scriptedAgents.createAdder({title: 'Second'});
        await scriptedAgents.createAdder({connected: false, title: 'Unconnected'});

        await publish(project.id);

        const {addedWorkflows, previousProjectVersion} = await callTool<{
            addedWorkflows: DeployedWorkflowI[];
            previousProjectVersion: number;
        }>('rollbackProjectDeployment', {projectDeploymentId, projectVersion: 2, ...scope});

        expect(previousProjectVersion).toBe(1);
        expect(addedWorkflows).toHaveLength(2);

        expect(addedWorkflows.find(({workflow}) => workflow === 'Second')).toMatchObject({enabled: true, missing: []});

        const unconnected = addedWorkflows.find(({workflow}) => workflow === 'Unconnected')!;

        expect(unconnected.enabled).toBe(false);
        expect(unconnected.missing.join()).toMatch(/Ollama/i);
    });

    test('keeps a workflow off until the agent it calls in another project is deployed', async ({
        authenticatedPage: page,
        scriptedAgents,
    }) => {
        const {project} = scriptedAgents;
        const calledProject = await scriptedAgents.createProject();

        const calledAgent = await scriptedAgents.createAdder({projectId: calledProject.id, title: 'Called agent'});

        await publish(calledProject.id);

        await importWorkflowDefinition(page, project.id, {
            label: 'Caller',
            tasks: [
                {
                    name: 'callAiAgent_1',
                    parameters: {agentUuid: calledAgent.uuid, message: 'Add the numbers'},
                    type: 'callAiAgent/v1',
                },
            ],
            triggers: [{name: 'trigger_1', parameters: {}, type: 'webhook/v1/autoRespondWithHTTP200'}],
        });

        await publish(project.id);

        const {projectDeploymentId, workflows} = await deploy(project.id, 1);

        expect(workflows).toEqual([
            {
                enabled: false,
                missing: [
                    `the called workflow Called agent (project ${calledProject.name} has no enabled DEVELOPMENT ` +
                        'deployment of it)',
                ],
                workflow: 'Caller',
            },
        ]);

        const calledDeployment = await deploy(calledProject.id, 1);

        await callTool('toggleProjectDeployment', {
            enabled: true,
            projectDeploymentId: calledDeployment.projectDeploymentId,
            ...scope,
        });

        const deployment = await callTool<{workflows: Array<{workflowId: string}>}>('getProjectDeployment', {
            projectDeploymentId,
            ...scope,
        });

        const enabledWorkflow = await callTool('updateProjectDeploymentWorkflow', {
            enabled: true,
            projectDeploymentId,
            workflowId: deployment.workflows[0].workflowId,
            ...scope,
        });

        expect(enabledWorkflow).toMatchObject({workflow: {enabled: true}});
    });
});
