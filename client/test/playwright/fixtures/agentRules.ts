/* eslint-disable react-hooks/rules-of-hooks -- Playwright fixtures use 'use' callback, not React hooks */
import {test as base} from '@playwright/test';

import {
    type AgentRuleI,
    type AgentRuleInputType,
    type AgentRuleSettingsI,
    ORDER_TOOL_NAME,
    buildOrderAgentWorkflow,
    createWorkspace,
    deleteAgentRule,
    deleteWorkspace,
    findAgentRulesByMarker,
    resetAgentRuleSettings,
    saveAgentRule,
    updateAgentRuleSettings,
} from '../utils/agentRuleUtils';
import {AUTOMATION_API_PATH, apiJson} from '../utils/apiUtils';
import {
    type DeployedProjectI,
    createConnection,
    createProjectViaApi,
    deleteConnection,
    deleteDeployment,
    deleteProjectViaApi,
    deployProject,
    importWorkflowDefinition,
} from '../utils/deploymentUtils';
import getRandomString from '../utils/getRandomString';
import {getProjectJobs, postWebhook, waitForNewProjectJob} from '../utils/jobUtils';
import {startScriptedModel} from '../utils/scriptedModel';

export interface OrderAgentI {
    countOrders: () => number;
    runAnonymously: () => Promise<string>;
    runAsCurrentUser: () => Promise<string>;
    workspaceId: number;
}

export interface AgentRulesHelperI {
    createWorkspace: (settings?: Partial<Omit<AgentRuleSettingsI, 'inherited'>> | null) => Promise<number>;
    deployOrderAgent: (workspaceId: number) => Promise<OrderAgentI>;
    marker: string;
    saveRule: (agentRule: AgentRuleInputType) => Promise<AgentRuleI>;
}

export type AgentRulesFixturesType = {
    agentRules: AgentRulesHelperI;
};

export const agentRulesTest = base.extend<AgentRulesFixturesType>({
    agentRules: async ({page, request}, use) => {
        const cleanUps: Array<() => Promise<unknown>> = [];
        const marker = `orders-${getRandomString()}`;

        cleanUps.push(async () => {
            for (const agentRule of await findAgentRulesByMarker(page, marker)) {
                await deleteAgentRule(page, agentRule.id);
            }
        });

        const createTestWorkspace = async (settings: Partial<Omit<AgentRuleSettingsI, 'inherited'>> | null = {}) => {
            const workspaceId = await createWorkspace(page);

            cleanUps.push(() => deleteWorkspace(page, workspaceId));

            if (settings) {
                await updateAgentRuleSettings(page, workspaceId, {
                    approvalExpiresInHours: 24,
                    observeMode: false,
                    ...settings,
                });

                cleanUps.push(() => resetAgentRuleSettings(page, workspaceId));
            }

            return workspaceId;
        };

        const startProjectJob = async (
            deployedProject: DeployedProjectI,
            workspaceId: number,
            start: () => Promise<unknown>
        ) => {
            const projectJobs = await getProjectJobs(page, workspaceId, deployedProject.projectId);

            await start();

            return waitForNewProjectJob({
                knownJobIds: projectJobs.map((job) => job.id),
                page,
                projectId: deployedProject.projectId,
                workspaceId,
            });
        };

        const deployOrderAgent = async (workspaceId: number): Promise<OrderAgentI> => {
            const orderPath = `/${marker}/${workspaceId}`;

            const scriptedModel = await startScriptedModel({arguments: {item: 'notebook'}, name: ORDER_TOOL_NAME});

            cleanUps.push(scriptedModel.close);

            const projectId = await createProjectViaApi(page, workspaceId);

            cleanUps.push(() => deleteProjectViaApi(page, projectId));

            const connectionId = await createConnection(page, workspaceId, 'ollama', {url: scriptedModel.baseUrl});

            cleanUps.push(() => deleteConnection(page, connectionId));

            await importWorkflowDefinition(
                page,
                projectId,
                buildOrderAgentWorkflow(`${scriptedModel.baseUrl}${orderPath}`)
            );

            const deployedProject = await deployProject({
                connectionIdResolver: async () => connectionId,
                page,
                projectId,
            });

            cleanUps.push(() => deleteDeployment(page, deployedProject.deploymentId));

            const [deployedWorkflow] = deployedProject.workflows;

            return {
                countOrders: () => scriptedModel.countToolRequests(orderPath),
                runAnonymously: () =>
                    startProjectJob(deployedProject, workspaceId, () =>
                        postWebhook(request, deployedWorkflow.webhookUrl)
                    ),
                runAsCurrentUser: () =>
                    startProjectJob(deployedProject, workspaceId, () =>
                        apiJson({
                            method: 'POST',
                            page,
                            path: `${AUTOMATION_API_PATH}/project-deployments/${deployedProject.deploymentId}/workflows/${deployedWorkflow.workflowId}/jobs`,
                        })
                    ),
                workspaceId,
            };
        };

        await use({
            createWorkspace: createTestWorkspace,
            deployOrderAgent,
            marker,
            saveRule: (agentRule) => saveAgentRule(page, agentRule),
        });

        for (const cleanUp of cleanUps.reverse()) {
            await cleanUp().catch(() => undefined);
        }
    },
});
