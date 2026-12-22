import {type APIRequestContext, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {
    type AppProjectI,
    acceptAppDraft,
    addProjectWorkflow,
    buildCallableWorkflow,
    confirmAppNeeds,
    createApp,
    createDataTable,
    deleteAssetFile,
    deployAppProject,
    dropDataTables,
    enableAppInstance,
    findDataTableIds,
    getDeployedApps,
    getProjectDeploymentDetail,
    getProjectDeployments,
    linkPromotionTarget,
    previewPromotion,
    promote,
    publishAppProject,
    saveAppNeeds,
    sendPromotion,
    setAppSource,
    updateDraftWorkflow,
    uploadAssetFile,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {connectManagementMcp, deleteAdminApiKey, readStructuredResult} from '../../utils/managementMcpUtils';
import {toolResultText} from '../../utils/mcpClient';

const test = mergeTests(loginTest(), byteChefAppTest);

const TABLE_NEED = {
    columns: [{name: 'title', type: 'STRING'}],
    key: 'notes',
    operations: ['READ', 'CREATE'],
    serverSetValues: [],
    writableColumns: ['title'],
};

interface DeployedAppSetupI {
    appId: string;
    appName: string;
    developmentDeploymentId: number;
    project: AppProjectI;
    tableName: string;
    workflowLabel: string;
}

function buildTableWorkflow(label: string, answer: string, tableName: string) {
    return buildCallableWorkflow(label, answer, [
        {
            name: 'dataTable_1',
            parameters: {records: {values: [{title: 'asked'}]}, table: tableName},
            type: 'dataTable/v1/createRecords',
        },
    ]);
}

async function deployAppWithTable(
    adminApi: APIRequestContext,
    workspaceId: string,
    createProjectForApps: (name: string) => Promise<AppProjectI>,
    cleanUpAfterwards: (name: string, action: () => Promise<unknown>) => void
): Promise<DeployedAppSetupI> {
    const suffix = getRandomString().slice(0, 8);

    const appName = `Promoted ${suffix}`;
    const tableName = `promoted_${suffix}`;
    const workflowLabel = `Answer ${suffix}`;

    cleanUpAfterwards(`drop the data tables ${tableName}`, () => dropDataTables(adminApi, workspaceId, tableName));

    await createDataTable(adminApi, workspaceId, tableName, [{name: 'title', type: 'STRING'}]);

    const [tableId] = await findDataTableIds(adminApi, workspaceId, 'DEVELOPMENT', tableName);

    const assetFileId = await uploadAssetFile(
        adminApi,
        workspaceId,
        `${tableName}.tsx`,
        readByteChefAppSource('askWorkflow')
    );

    cleanUpAfterwards(`delete the file of ${appName}`, () => deleteAssetFile(adminApi, assetFileId));

    const project = await createProjectForApps(`Promoted project ${suffix}`);

    const workflow = await addProjectWorkflow(
        adminApi,
        project.id,
        buildTableWorkflow(workflowLabel, 'first answer', tableName)
    );

    const appId = await createApp(adminApi, project.id, appName);

    await setAppSource(adminApi, appId, assetFileId);

    await saveAppNeeds(adminApi, appId, {
        tables: [{...TABLE_NEED, tableName}],
        workflows: [{key: 'ask', projectUuid: project.uuid, workflowUuid: workflow.workflowUuid}],
    });

    await acceptAppDraft(adminApi, appId);

    await publishAppProject(adminApi, project.id);

    const developmentDeploymentId = await deployAppProject({
        apiContext: adminApi,
        environment: 'DEVELOPMENT',
        projectId: project.id,
        projectVersion: 1,
    });

    const [developmentInstance] = await getDeployedApps(adminApi, developmentDeploymentId);

    await confirmAppNeeds(adminApi, developmentInstance.id, 1, {tables: [{id: tableId, key: 'notes'}]});

    return {appId, appName, developmentDeploymentId, project, tableName, workflowLabel};
}

test.describe('Promoting a project with apps', () => {
    test.beforeEach(() => {
        test.setTimeout(180000);
    });

    test('creates the table, leaves the app off and refuses a preview that went stale', async ({
        adminApi,
        cleanUpAfterwards,
        createProjectForApps,
        workspaceId,
    }) => {
        const {appId, appName, developmentDeploymentId, project, tableName, workflowLabel} = await deployAppWithTable(
            adminApi,
            workspaceId,
            createProjectForApps,
            cleanUpAfterwards
        );

        const firstPromotion = await promote(adminApi, 'PROJECT_DEPLOYMENT', developmentDeploymentId, 'STAGING');

        const stagingDeploymentId = Number(firstPromotion.targetId);

        expect(firstPromotion.preview.changes).toEqual(
            expect.arrayContaining([
                expect.objectContaining({assetType: 'App', kind: 'CREATE', name: appName}),
                expect.objectContaining({assetType: 'DATA_TABLE', kind: 'CREATE', name: tableName}),
            ])
        );

        expect(firstPromotion.preview.warnings.join('\n')).toContain(
            `App "${appName}" needs what is not confirmed in Staging`
        );

        const [stagingInstance] = await getDeployedApps(adminApi, stagingDeploymentId);

        expect(stagingInstance).toMatchObject({app: {name: appName}, enabled: false, inVersion: true});

        const [stagingTableId] = await findDataTableIds(adminApi, workspaceId, 'STAGING', tableName);

        expect(stagingTableId, 'the promotion created the table').toBeTruthy();

        await updateDraftWorkflow(adminApi, project.id, buildTableWorkflow(workflowLabel, 'second answer', tableName));

        await acceptAppDraft(adminApi, appId);

        expect(await publishAppProject(adminApi, project.id)).toBe(2);

        await deployAppProject({
            apiContext: adminApi,
            environment: 'DEVELOPMENT',
            projectDeploymentId: developmentDeploymentId,
            projectId: project.id,
            projectVersion: 2,
        });

        const stalePreview = await previewPromotion(adminApi, 'PROJECT_DEPLOYMENT', developmentDeploymentId, 'STAGING');

        await confirmAppNeeds(adminApi, stagingInstance.id, 1, {tables: [{id: stagingTableId, key: 'notes'}]});

        await enableAppInstance(adminApi, stagingInstance.id, true);

        const refusedPromotion = await sendPromotion(
            adminApi,
            'PROJECT_DEPLOYMENT',
            developmentDeploymentId,
            'STAGING',
            stalePreview.destructiveChangesHash
        );

        expect(refusedPromotion.errors?.[0].message).toMatch(/changed since/i);

        expect((await getProjectDeploymentDetail(adminApi, stagingDeploymentId)).projectVersion).toBe(1);

        const secondPromotion = await promote(adminApi, 'PROJECT_DEPLOYMENT', developmentDeploymentId, 'STAGING');

        expect(Number(secondPromotion.targetId)).toBe(stagingDeploymentId);

        expect((await getProjectDeploymentDetail(adminApi, stagingDeploymentId)).projectVersion).toBe(2);

        expect(await getDeployedApps(adminApi, stagingDeploymentId)).toEqual([
            expect.objectContaining({enabled: true, id: stagingInstance.id, inVersion: true}),
        ]);
    });

    test('updates a deployment of the target environment that was linked first', async ({
        adminApi,
        cleanUpAfterwards,
        createProjectForApps,
        workspaceId,
    }) => {
        const {appId, appName, developmentDeploymentId, project, tableName, workflowLabel} = await deployAppWithTable(
            adminApi,
            workspaceId,
            createProjectForApps,
            cleanUpAfterwards
        );

        const stagingDeploymentId = await deployAppProject({
            apiContext: adminApi,
            environment: 'STAGING',
            projectId: project.id,
            projectVersion: 1,
        });

        const [stagingInstance] = await getDeployedApps(adminApi, stagingDeploymentId);

        await updateDraftWorkflow(adminApi, project.id, buildTableWorkflow(workflowLabel, 'second answer', tableName));

        await acceptAppDraft(adminApi, appId);

        expect(await publishAppProject(adminApi, project.id)).toBe(2);

        await deployAppProject({
            apiContext: adminApi,
            environment: 'DEVELOPMENT',
            projectDeploymentId: developmentDeploymentId,
            projectId: project.id,
            projectVersion: 2,
        });

        const unlinkedPreview = await previewPromotion(
            adminApi,
            'PROJECT_DEPLOYMENT',
            developmentDeploymentId,
            'STAGING'
        );

        expect(unlinkedPreview.existingTargetId).toBeNull();

        expect(unlinkedPreview.linkCandidates.map((linkCandidate) => Number(linkCandidate.targetId))).toEqual([
            stagingDeploymentId,
        ]);

        await linkPromotionTarget(adminApi, 'PROJECT_DEPLOYMENT', developmentDeploymentId, stagingDeploymentId);

        const promotion = await promote(adminApi, 'PROJECT_DEPLOYMENT', developmentDeploymentId, 'STAGING');

        expect(Number(promotion.targetId)).toBe(stagingDeploymentId);

        expect(await getProjectDeployments(adminApi, workspaceId, project.id, 'STAGING')).toEqual([
            expect.objectContaining({id: stagingDeploymentId, projectVersion: 2}),
        ]);

        expect(await getDeployedApps(adminApi, stagingDeploymentId)).toEqual([
            expect.objectContaining({
                app: expect.objectContaining({name: appName}),
                enabled: false,
                id: stagingInstance.id,
            }),
        ]);
    });

    test('works through the promoteWorkflow MCP tool, which refuses a version whose needs are not confirmed', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createProjectForApps,
        request,
        workspaceId,
    }) => {
        const {appId, appName, project, tableName} = await deployAppWithTable(
            adminApi,
            workspaceId,
            createProjectForApps,
            cleanUpAfterwards
        );

        const apiKeyName = `apps_${getRandomString()}`;

        cleanUpAfterwards('delete the API key', () => deleteAdminApiKey(page, apiKeyName));

        const mcpClient = await connectManagementMcp(page, request, apiKeyName);

        const promoteVersion = (projectVersion: number) =>
            mcpClient.callTool('promoteWorkflow', {
                projectId: project.id,
                projectVersion,
                targetEnvironment: 'STAGING',
            });

        const createdDeployment = readStructuredResult<{projectDeploymentId: number; upgraded: boolean}>(
            await promoteVersion(1)
        );

        expect(createdDeployment.upgraded).toBe(false);

        const stagingDeploymentId = Number(createdDeployment.projectDeploymentId);

        const [stagingInstance] = await getDeployedApps(adminApi, stagingDeploymentId);

        expect(stagingInstance).toMatchObject({app: {name: appName}, enabled: false, inVersion: true});

        const [stagingTableId] = await findDataTableIds(adminApi, workspaceId, 'STAGING', tableName);

        await confirmAppNeeds(adminApi, stagingInstance.id, 1, {tables: [{id: stagingTableId, key: 'notes'}]});

        await enableAppInstance(adminApi, stagingInstance.id, true);

        await saveAppNeeds(adminApi, appId, {
            tables: [
                {...TABLE_NEED, tableName},
                {...TABLE_NEED, key: 'archive', tableName},
            ],
        });

        await acceptAppDraft(adminApi, appId);

        expect(await publishAppProject(adminApi, project.id)).toBe(2);

        const refusal = toolResultText(await promoteVersion(2));

        expect(refusal).toContain(appName);

        expect(refusal).toContain('archive');

        expect((await getProjectDeploymentDetail(adminApi, stagingDeploymentId)).projectVersion).toBe(1);

        await enableAppInstance(adminApi, stagingInstance.id, false);

        const upgradedDeployment = readStructuredResult<{projectDeploymentId: number; upgraded: boolean}>(
            await promoteVersion(2)
        );

        expect(upgradedDeployment.upgraded).toBe(true);

        expect(Number(upgradedDeployment.projectDeploymentId)).toBe(stagingDeploymentId);

        expect((await getProjectDeploymentDetail(adminApi, stagingDeploymentId)).projectVersion).toBe(2);
    });
});
