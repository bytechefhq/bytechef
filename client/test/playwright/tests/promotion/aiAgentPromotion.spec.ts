import {expect} from '@playwright/test';

import {loginTest, mergeTests, scriptedAgentsTest} from '../../fixtures';
import {
    addAiAgentElementThroughApi,
    createKnowledgeBaseThroughApi,
    deleteKnowledgeBaseThroughApi,
} from '../../utils/aiAgentUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../../utils/apiUtils';
import getRandomString from '../../utils/getRandomString';
import {
    STAGING_ENVIRONMENT_ID,
    createDataTable,
    dropDataTableQuietly,
    getProjectDeployment,
    getPromotionPreview,
    goToNextPromotionStep,
    openPromotionDialog,
    skipUnlessPromotionIsAvailable,
} from '../../utils/promotionUtils';

const test = mergeTests(loginTest(), scriptedAgentsTest);

test.describe('AI agent promotion', () => {
    let cleanups: Array<() => Promise<void>> = [];

    test.beforeEach(async ({authenticatedPage}) => {
        await skipUnlessPromotionIsAvailable(authenticatedPage);
    });

    test.afterEach(async () => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup();
        }

        cleanups = [];
    });

    test('warns about the data table and knowledge base the target environment lacks', async ({
        authenticatedPage: page,
        scriptedAgents,
    }) => {
        test.setTimeout(120000);

        const {project, workspaceId} = scriptedAgents;

        const dataTableName = `expenses_${getRandomString().replaceAll('-', '')}`;
        const knowledgeBaseName = `policies_${getRandomString()}`;

        const dataTableId = await createDataTable(page, workspaceId, dataTableName, [{name: 'amount', type: 'NUMBER'}]);

        cleanups.push(() => dropDataTableQuietly(page, DEVELOPMENT_ENVIRONMENT_ID, dataTableId));

        const knowledgeBaseId = await createKnowledgeBaseThroughApi(page, {
            environmentId: DEVELOPMENT_ENVIRONMENT_ID,
            name: knowledgeBaseName,
            workspaceId,
        });

        cleanups.push(() => deleteKnowledgeBaseThroughApi(page, knowledgeBaseId));

        const {id: aiAgentId} = await scriptedAgents.createAdder({title: 'Expense clerk'});

        await addAiAgentElementThroughApi(page, {
            aiAgentId,
            kind: 'TOOL',
            parameters: {
                actionName: 'findRecords',
                componentName: 'dataTable',
                componentVersion: 1,
                parameters: {table: dataTableName},
            },
        });

        await addAiAgentElementThroughApi(page, {aiAgentId, kind: 'KNOWLEDGE_BASE', referenceId: knowledgeBaseId});

        const {deploymentId} = await scriptedAgents.deploy();

        const {name: deploymentName} = await getProjectDeployment(page, deploymentId);

        const warningFor = (resource: string) =>
            new RegExp(`${resource}" does not exist in Staging; promote it before enabling this deployment`, 'i');

        const {warnings} = await getPromotionPreview(page, 'PROJECT_DEPLOYMENT', deploymentId);

        expect(warnings).toEqual(
            expect.arrayContaining([
                expect.stringMatching(warningFor(dataTableName)),
                expect.stringMatching(warningFor(knowledgeBaseName)),
            ])
        );

        await page.goto(`/automation/projects?projectId=${project.id}&tab=deployments`);

        const dialog = await openPromotionDialog(page, deploymentName);

        await goToNextPromotionStep(dialog);

        await expect(dialog.getByText(warningFor(dataTableName))).toBeVisible();
        await expect(dialog.getByText(warningFor(knowledgeBaseName))).toBeVisible();

        const stagingDataTableId = await createDataTable(
            page,
            workspaceId,
            dataTableName,
            [{name: 'amount', type: 'NUMBER'}],
            STAGING_ENVIRONMENT_ID
        );

        cleanups.push(() => dropDataTableQuietly(page, STAGING_ENVIRONMENT_ID, stagingDataTableId));

        const {warnings: remainingWarnings} = await getPromotionPreview(page, 'PROJECT_DEPLOYMENT', deploymentId);

        expect(remainingWarnings.join()).not.toContain(dataTableName);
        expect(remainingWarnings.join()).toContain(knowledgeBaseName);
    });
});
