import {expect, mergeTests} from '@playwright/test';

import {dataSyncTest, loginTest, projectTest} from '../../fixtures';
import {executeSql, queryRows} from '../../utils/databaseUtils';
import {connectManagementMcp, deleteAdminApiKey} from '../../utils/managementMcpUtils';
import {toolResultText} from '../../utils/mcpClient';

const test = mergeTests(loginTest(), projectTest, dataSyncTest);

interface DeploymentConnectionI {
    workflowConnectionKey: string;
    workflowNodeName: string;
}

test.describe('Data Sync over the management MCP server', () => {
    let apiKeyName: string;

    test.beforeEach(async ({authenticatedPage, dataSyncs, project}) => {
        test.setTimeout(120000);

        await expect(authenticatedPage).not.toHaveURL(/login/);

        apiKeyName = `playwright_data_sync_mcp_${project.id}`;

        await executeSql(
            `CREATE TABLE ${dataSyncs.schema}.contacts (full_name TEXT, email TEXT);
             CREATE TABLE ${dataSyncs.schema}.people (name TEXT, mail TEXT);
             INSERT INTO ${dataSyncs.schema}.contacts VALUES ('Ana', 'ana@example.com'), ('Iva', 'iva@example.com')`
        );
    });

    test.afterEach(async ({page}) => {
        await deleteAdminApiKey(page, apiKeyName);
    });

    test('creates, deploys, runs and deletes a Data Sync', async ({
        authenticatedPage: page,
        dataSyncs,
        project,
        request,
    }) => {
        const mcpClient = await connectManagementMcp(page, request, apiKeyName);

        const callTool = async (toolName: string, toolArguments: Record<string, unknown>) =>
            JSON.parse(toolResultText(await mcpClient.callTool(toolName, toolArguments)));

        const runTool = async (toolName: string, toolArguments: Record<string, unknown>) => {
            const toolResult = await callTool(toolName, toolArguments);

            expect(toolResult.error ?? null, toolName).toBeNull();

            return toolResult;
        };

        const projectId = Number(project.id);
        const scope = {environment: 'DEVELOPMENT', workspaceId: dataSyncs.workspaceId};

        const {id: dataSyncId} = await runTool('createDataSync', {projectId, title: `sync_${project.name}`, ...scope});

        const side = {
            componentName: 'postgresql',
            componentVersion: 1,
            connectionId: dataSyncs.connection.id,
            dataSyncId,
        };

        await runTool('setDataSyncElement', {
            ...side,
            kind: 'SOURCE',
            operationName: 'reader',
            parameters: {schema: dataSyncs.schema, table: 'contacts'},
        });

        await runTool('setDataSyncElement', {
            ...side,
            kind: 'DESTINATION',
            operationName: 'writer',
            parameters: {
                columns: [
                    {name: 'name', type: 'STRING'},
                    {name: 'mail', type: 'STRING'},
                ],
                schema: dataSyncs.schema,
                table: 'people',
            },
        });

        const mapping = await runTool('setDataSyncMapping', {
            dataSyncId,
            mappings: [
                {destinationField: 'name', sourceField: 'full_name'},
                {destinationField: 'mail', sourceField: 'email'},
            ],
        });

        expect(mapping.unknownSourceFields).toBeUndefined();
        expect(mapping.unknownDestinationFields).toBeUndefined();

        await runTool('publishProject', {projectId});

        const {projectDeploymentId} = await runTool('createProjectDeployment', {
            environment: 'DEVELOPMENT',
            projectId,
            projectVersion: 1,
        });

        const {name, workflows} = await runTool('getProjectDeployment', {projectDeploymentId, ...scope});

        expect(name).toBe(project.name);

        await runTool('updateProjectDeploymentWorkflow', {
            connections: workflows[0].connections.map((connection: DeploymentConnectionI) => ({
                connectionId: dataSyncs.connection.id,
                workflowConnectionKey: connection.workflowConnectionKey,
                workflowNodeName: connection.workflowNodeName,
            })),
            enabled: true,
            projectDeploymentId,
            workflowId: workflows[0].workflowId,
            ...scope,
        });

        await runTool('toggleProjectDeployment', {enabled: true, projectDeploymentId, ...scope});

        const {jobId} = await runTool('runDataSyncDeployment', {dataSyncId, projectDeploymentId});

        await expect
            .poll(
                async () => {
                    const execution = await runTool('getWorkflowExecution', {workflowExecutionId: jobId, ...scope});

                    return execution.status;
                },
                {timeout: 30000}
            )
            .toBe('COMPLETED');

        expect(await queryRows(`SELECT name, mail FROM ${dataSyncs.schema}.people ORDER BY name`)).toEqual([
            {mail: 'ana@example.com', name: 'Ana'},
            {mail: 'iva@example.com', name: 'Iva'},
        ]);

        const refusedDelete = await callTool('deleteDataSync', {dataSyncId});

        expect(refusedDelete.error).toContain('cannot be deleted while it is enabled in a deployment');

        await runTool('deleteProjectDeployment', {projectDeploymentId, ...scope});
        await runTool('deleteDataSync', {dataSyncId});
    });
});
