import {type Page, type Route, expect, test} from '@playwright/test';

import {AUTOMATION_API_PATH, apiFetch, apiJson, graphqlData} from './apiUtils';
import {type AuditEventI, auditEventData, queryAuditEvents} from './auditUtils';
import {type WorkflowDefinitionType} from './deploymentUtils';
import getRandomString from './getRandomString';
import {SCRIPTED_MODEL_NAME} from './scriptedModel';

export const ORDER_TOOL_NAME = 'place_order';

export const AGENT_TASK_NAME = 'aiAgent_1';

export type AgentRuleActionType = 'BLOCK' | 'REQUIRE_APPROVAL' | 'TAG';

export interface AgentRuleI {
    componentName: string;
    condition: string;
    description: string | null;
    enabled: boolean;
    id: string;
    phase: 'AFTER' | 'BEFORE';
    ruleAction: AgentRuleActionType;
    strict: boolean;
    toolName: string | null;
    workspaceId: string | null;
}

export type AgentRuleInputType = Partial<Omit<AgentRuleI, 'id'>> & Pick<AgentRuleI, 'condition' | 'ruleAction'>;

export interface AgentRuleSettingsI {
    approvalExpiresInHours: number;
    inherited: boolean;
    observeMode: boolean;
}

const AGENT_RULE_FIELDS = 'id componentName toolName phase ruleAction condition description enabled strict workspaceId';

const AGENT_RULE_SETTINGS_FIELDS = 'observeMode approvalExpiresInHours inherited';

export const SAVE_AGENT_RULE_MUTATION = `
    mutation saveComponentRule(
        $componentName: String!, $toolName: String, $phase: ComponentRulePhase!, $ruleAction: ComponentRuleActionType!,
        $condition: String!, $description: String, $enabled: Boolean!, $strict: Boolean!, $workspaceId: ID
    ) {
        saveComponentRule(
            componentName: $componentName, toolName: $toolName, phase: $phase, ruleAction: $ruleAction,
            condition: $condition, description: $description, enabled: $enabled, strict: $strict,
            workspaceId: $workspaceId
        ) { ${AGENT_RULE_FIELDS} }
    }
`;

export const buildAgentRuleVariables = (agentRule: AgentRuleInputType) => ({
    componentName: 'httpClient',
    description: null,
    enabled: true,
    phase: 'BEFORE',
    strict: false,
    toolName: 'post',
    workspaceId: null,
    ...agentRule,
});

export async function saveAgentRule(page: Page, agentRule: AgentRuleInputType): Promise<AgentRuleI> {
    const data = await graphqlData<{saveComponentRule: AgentRuleI}>(
        page,
        SAVE_AGENT_RULE_MUTATION,
        buildAgentRuleVariables(agentRule)
    );

    return data.saveComponentRule;
}

export async function deleteAgentRule(page: Page, agentRuleId: string): Promise<void> {
    await graphqlData(page, 'mutation deleteComponentRule($id: ID!) { deleteComponentRule(id: $id) }', {
        id: agentRuleId,
    });
}

export async function findAgentRulesByMarker(page: Page, marker: string): Promise<AgentRuleI[]> {
    const data = await graphqlData<{componentRules: AgentRuleI[]}>(
        page,
        `query componentRules { componentRules { ${AGENT_RULE_FIELDS} } }`
    );

    return data.componentRules.filter((agentRule) => agentRule.condition.includes(marker));
}

export async function readAgentRuleSettings(page: Page, workspaceId: number | null): Promise<AgentRuleSettingsI> {
    const data = await graphqlData<{componentRuleSettings: AgentRuleSettingsI}>(
        page,
        `query componentRuleSettings($workspaceId: ID) {
            componentRuleSettings(workspaceId: $workspaceId) { ${AGENT_RULE_SETTINGS_FIELDS} }
        }`,
        {workspaceId}
    );

    return data.componentRuleSettings;
}

export async function updateAgentRuleSettings(
    page: Page,
    workspaceId: number | null,
    {approvalExpiresInHours, observeMode}: Omit<AgentRuleSettingsI, 'inherited'>
): Promise<void> {
    await graphqlData(
        page,
        `mutation updateComponentRuleSettings(
            $observeMode: Boolean!, $approvalExpiresInHours: Int!, $workspaceId: ID
        ) {
            updateComponentRuleSettings(
                observeMode: $observeMode, approvalExpiresInHours: $approvalExpiresInHours, workspaceId: $workspaceId
            ) { ${AGENT_RULE_SETTINGS_FIELDS} }
        }`,
        {approvalExpiresInHours, observeMode, workspaceId}
    );
}

export async function resetAgentRuleSettings(page: Page, workspaceId: number): Promise<void> {
    await graphqlData(
        page,
        `mutation resetComponentRuleSettings($workspaceId: ID!) {
            resetComponentRuleSettings(workspaceId: $workspaceId) { ${AGENT_RULE_SETTINGS_FIELDS} }
        }`,
        {workspaceId}
    );
}

export async function createWorkspace(page: Page): Promise<number> {
    const workspace = await apiJson<{id: number}>({
        body: {name: `agent-rules-${getRandomString()}`},
        method: 'POST',
        page,
        path: `${AUTOMATION_API_PATH}/workspaces`,
    });

    return workspace.id;
}

export async function deleteWorkspace(page: Page, workspaceId: number): Promise<void> {
    await apiFetch({method: 'DELETE', page, path: `${AUTOMATION_API_PATH}/workspaces/${workspaceId}`});
}

export async function enableRedesignedLists(page: Page): Promise<void> {
    await page.route('**/actuator/info', async (route: Route) => {
        const response = await route.fetch();

        const applicationInfo = await response.json();

        await route.fulfill({
            json: {...applicationInfo, featureFlags: {...applicationInfo.featureFlags, 'ff-7980': true}},
            response,
        });
    });
}

export const uriContains = (marker: string) => `contains(inputParameters['uri'], '${marker}')`;

export function buildOrderAgentWorkflow(orderUrl: string): WorkflowDefinitionType {
    const label = `Order agent ${getRandomString()}`;

    return {
        description: label,
        label,
        tasks: [
            {
                clusterElements: {
                    model: {name: 'model_1', parameters: {model: SCRIPTED_MODEL_NAME}, type: 'ollama/v1/model'},
                    tools: [
                        {
                            label: 'Place order',
                            name: 'httpClient_1',
                            parameters: {
                                body: {
                                    bodyContent: {item: "=fromAi('item', 'string', 'Name of the item')"},
                                    bodyContentType: 'JSON',
                                },
                                toolDescription: 'Places an order.',
                                toolName: ORDER_TOOL_NAME,
                                uri: orderUrl,
                            },
                            type: 'httpClient/v1/post',
                        },
                    ],
                },
                label: 'AI Agent',
                name: AGENT_TASK_NAME,
                parameters: {format: 'SIMPLE', response: {responseFormat: 'TEXT'}, userPrompt: 'Order a notebook.'},
                type: 'aiAgent/v1/chat',
            },
        ],
        triggers: [{name: 'trigger_1', parameters: {}, type: 'webhook/v1/autoRespondWithHTTP200'}],
    };
}

async function findJobAuditEvents(page: Page, jobId: string, eventType: string): Promise<AuditEventI[]> {
    const auditEvents = await queryAuditEvents(page, {eventType, search: jobId, size: 100});

    return auditEvents.content.filter((auditEvent) => auditEventData(auditEvent).jobId === jobId);
}

async function isAuditEnabled(page: Page): Promise<boolean> {
    const response = await page.request.get('/actuator/info');

    const applicationInfo = await response.json();

    return String(applicationInfo.audit?.enabled) === 'true';
}

export async function expectRuleAuditEvent(
    page: Page,
    jobId: string,
    expectedData: Record<string, string>,
    eventType: 'COMPONENT_RULE_APPROVAL_DECIDED' | 'COMPONENT_RULE_MATCHED' = 'COMPONENT_RULE_MATCHED'
): Promise<void> {
    if (!(await isAuditEnabled(page))) {
        test.info().annotations.push({
            description: 'The server runs with bytechef.audit.enabled=false, so the audit event was not checked',
            type: 'audit',
        });

        return;
    }

    await expect(async () => {
        const auditEvents = await findJobAuditEvents(page, jobId, eventType);

        expect(auditEvents.map(auditEventData)).toContainEqual(expect.objectContaining(expectedData));
    }).toPass({timeout: 30000});
}
