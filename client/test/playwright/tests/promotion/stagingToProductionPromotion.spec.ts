import {type Page, expect} from '@playwright/test';

import {loginTest, mergeTests, projectTest} from '../../fixtures';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../../utils/apiUtils';
import {getProjectWorkspaceId} from '../../utils/deploymentUtils';
import getRandomString from '../../utils/getRandomString';
import {
    PRODUCTION_ENVIRONMENT_ID,
    PRODUCTION_LABEL,
    type PromotionEnvironmentsI,
    STAGING_ENVIRONMENT_ID,
    buildPlainWorkflow,
    buildSlackWorkflow,
    createDevelopmentDeployment,
    createSlackConnection,
    deleteConnectionQuietly,
    deleteProjectDeploymentQuietly,
    getCurrentEnvironmentId,
    getProjectDeployment,
    getPromotionPreview,
    getWorkspaceProjectDeployments,
    goToNextPromotionStep,
    openPromotionDialog,
    promoteAndWaitForToast,
    promoteViaApi,
    setCurrentEnvironment,
    skipUnlessProductionIsAvailable,
    skipUnlessPromotionIsAvailable,
} from '../../utils/promotionUtils';

const test = mergeTests(loginTest(), projectTest);

const STAGING_TO_PRODUCTION: PromotionEnvironmentsI = {
    sourceEnvironmentId: STAGING_ENVIRONMENT_ID,
    targetEnvironmentId: PRODUCTION_ENVIRONMENT_ID,
};

const connectionIds: number[] = [];

async function promoteToStaging(page: Page, developmentDeploymentId: number | string): Promise<string> {
    const stagingPromotion = await promoteViaApi(page, 'PROJECT_DEPLOYMENT', developmentDeploymentId);

    expect(stagingPromotion.errors).toBeUndefined();

    return stagingPromotion.data!.promoteToEnvironment.targetId;
}

async function openStagingDeployments(page: Page, projectId: string): Promise<void> {
    await setCurrentEnvironment(page, STAGING_ENVIRONMENT_ID);

    await page.goto(`/automation/deployments?projectId=${projectId}`);
}

test.describe('Staging to Production promotion', () => {
    test.beforeEach(async ({authenticatedPage}) => {
        await skipUnlessPromotionIsAvailable(authenticatedPage);
        await skipUnlessProductionIsAvailable(authenticatedPage);

        await setCurrentEnvironment(authenticatedPage, DEVELOPMENT_ENVIRONMENT_ID);
    });

    test.afterEach(async ({authenticatedPage, project}) => {
        const workspaceId = await getProjectWorkspaceId(authenticatedPage, project.id);

        for (const environmentId of [PRODUCTION_ENVIRONMENT_ID, STAGING_ENVIRONMENT_ID, DEVELOPMENT_ENVIRONMENT_ID]) {
            const deployments = await getWorkspaceProjectDeployments(
                authenticatedPage,
                workspaceId,
                project.id,
                environmentId
            );

            for (const deployment of deployments) {
                await deleteProjectDeploymentQuietly(authenticatedPage, deployment.id);
            }
        }

        for (const connectionId of connectionIds.splice(0)) {
            await deleteConnectionQuietly(authenticatedPage, connectionId);
        }

        await authenticatedPage.goto('/');

        await setCurrentEnvironment(authenticatedPage, DEVELOPMENT_ENVIRONMENT_ID);
    });

    test('creates a disabled Production copy of a Staging deployment and opens it from the toast', async ({
        authenticatedPage: page,
        project,
    }) => {
        const workflowLabel = `workflow_${getRandomString()}`;

        const developmentDeployment = await createDevelopmentDeployment({
            page,
            projectId: project.id,
            workflow: buildPlainWorkflow(workflowLabel),
        });

        const stagingDeploymentId = await promoteToStaging(page, developmentDeployment.deploymentId);

        const stagingDeployment = await getProjectDeployment(page, stagingDeploymentId);

        await openStagingDeployments(page, project.id);

        const dialog = await openPromotionDialog(page, stagingDeployment.name, PRODUCTION_LABEL);

        await expect(dialog.getByText('Will create')).toBeVisible();

        await goToNextPromotionStep(dialog);

        await expect(
            dialog.getByRole('group', {name: 'Will create'}).getByRole('listitem').filter({hasText: workflowLabel})
        ).toBeVisible();

        const toast = await promoteAndWaitForToast(page, dialog, PRODUCTION_LABEL);

        await expect(toast).toContainText(`was created disabled in ${PRODUCTION_LABEL}`);

        const preview = await getPromotionPreview(
            page,
            'PROJECT_DEPLOYMENT',
            stagingDeploymentId,
            STAGING_TO_PRODUCTION
        );

        expect(preview.existingTargetId).not.toBeNull();

        const productionDeployment = await getProjectDeployment(page, preview.existingTargetId!);

        expect(productionDeployment.enabled).toBe(false);
        expect(productionDeployment.projectVersion).toBe(stagingDeployment.projectVersion);

        await toast.getByRole('button', {name: `View in ${PRODUCTION_LABEL}`}).click();

        await expect(page).toHaveURL(new RegExp(`/automation/deployments\\?projectId=${project.id}$`));

        expect(await getCurrentEnvironmentId(page)).toBe(PRODUCTION_ENVIRONMENT_ID);

        await expect(page.getByText(productionDeployment.name, {exact: true})).toBeVisible();
    });

    test('updates the existing Production copy instead of creating a second one', async ({
        authenticatedPage: page,
        project,
    }) => {
        const developmentDeployment = await createDevelopmentDeployment({
            page,
            projectId: project.id,
            workflow: buildPlainWorkflow(`workflow_${getRandomString()}`),
        });

        const stagingDeploymentId = await promoteToStaging(page, developmentDeployment.deploymentId);

        const firstProductionPromotion = await promoteViaApi(
            page,
            'PROJECT_DEPLOYMENT',
            stagingDeploymentId,
            STAGING_TO_PRODUCTION
        );

        expect(firstProductionPromotion.errors).toBeUndefined();

        const productionDeploymentId = firstProductionPromotion.data!.promoteToEnvironment.targetId;

        const stagingDeployment = await getProjectDeployment(page, stagingDeploymentId);
        const productionDeployment = await getProjectDeployment(page, productionDeploymentId);

        await openStagingDeployments(page, project.id);

        const dialog = await openPromotionDialog(page, stagingDeployment.name, PRODUCTION_LABEL);

        await expect(dialog.getByText(`Will update ${productionDeployment.name}`)).toBeVisible();

        const toast = await promoteAndWaitForToast(page, dialog, PRODUCTION_LABEL);

        await expect(toast).toContainText(`The existing "${stagingDeployment.name}" counterpart`);
        await expect(toast).toContainText('was updated');

        const workspaceId = await getProjectWorkspaceId(page, project.id);

        const productionDeployments = await getWorkspaceProjectDeployments(
            page,
            workspaceId,
            project.id,
            PRODUCTION_ENVIRONMENT_ID
        );

        expect(productionDeployments.map((deployment) => String(deployment.id))).toEqual([
            String(productionDeploymentId),
        ]);
    });

    test('binds the same-name Production connection', async ({authenticatedPage: page, project}) => {
        const workspaceId = await getProjectWorkspaceId(page, project.id);

        const connectionName = `playwright-slack-${getRandomString()}`;

        for (const environmentId of [DEVELOPMENT_ENVIRONMENT_ID, STAGING_ENVIRONMENT_ID, PRODUCTION_ENVIRONMENT_ID]) {
            connectionIds.push(await createSlackConnection({environmentId, name: connectionName, page, workspaceId}));
        }

        const productionConnectionId = connectionIds[2];

        const developmentDeployment = await createDevelopmentDeployment({
            connectionId: connectionIds[0],
            page,
            projectId: project.id,
            workflow: buildSlackWorkflow(`workflow_${getRandomString()}`),
        });

        const stagingDeploymentId = await promoteToStaging(page, developmentDeployment.deploymentId);

        const stagingDeployment = await getProjectDeployment(page, stagingDeploymentId);

        await openStagingDeployments(page, project.id);

        const dialog = await openPromotionDialog(page, stagingDeployment.name, PRODUCTION_LABEL);

        await goToNextPromotionStep(dialog);
        await goToNextPromotionStep(dialog);

        await expect(dialog.getByRole('combobox', {name: `Target connection for ${connectionName}`})).toHaveText(
            connectionName
        );
        await expect(dialog.getByText('Unbound connections')).toBeHidden();

        const toast = await promoteAndWaitForToast(page, dialog, PRODUCTION_LABEL);

        await expect(toast).not.toContainText('still need a binding');

        const preview = await getPromotionPreview(
            page,
            'PROJECT_DEPLOYMENT',
            stagingDeploymentId,
            STAGING_TO_PRODUCTION
        );

        const productionDeployment = await getProjectDeployment(page, preview.existingTargetId!);

        const boundConnectionIds = productionDeployment.projectDeploymentWorkflows.flatMap((deploymentWorkflow) =>
            (deploymentWorkflow.connections ?? []).map((connection) => connection.connectionId)
        );

        expect(boundConnectionIds).toEqual([productionConnectionId]);
    });
});
