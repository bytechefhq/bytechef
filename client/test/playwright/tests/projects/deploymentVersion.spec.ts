import {expect, mergeTests} from '@playwright/test';

import {loginTest, projectTest} from '../../fixtures';
import {AUTOMATION_API_PATH, apiJson} from '../../utils/apiUtils';
import {deleteDeployment, deployProject, importWorkflowDefinition, publishProject} from '../../utils/deploymentUtils';

const test = mergeTests(loginTest(), projectTest);

const WORKFLOW_DEFINITION = {
    description: '',
    inputs: [],
    label: 'Versioned',
    tasks: [],
    triggers: [{label: 'Manual', name: 'trigger_1', parameters: {}, type: 'manual/v1/manual'}],
};

interface ProjectDeploymentI {
    name: string;
    projectDeploymentWorkflows: Array<{enabled: boolean}>;
    projectVersion: number;
}

test.describe('Version of a deployment', () => {
    test.beforeEach(() => {
        test.setTimeout(180000);
    });

    test('the button that offers a newer version updates the deployment to it', async ({
        authenticatedPage: page,
        project,
    }) => {
        await importWorkflowDefinition(page, project.id, WORKFLOW_DEFINITION);

        const {deploymentId} = await deployProject({
            connectionIdResolver: async () => {
                throw new Error('The workflow needs no connection');
            },
            page,
            projectId: project.id,
        });

        try {
            const readDeployment = () =>
                apiJson<ProjectDeploymentI>({
                    method: 'GET',
                    page,
                    path: `${AUTOMATION_API_PATH}/project-deployments/${deploymentId}`,
                });

            const {name, projectVersion} = await readDeployment();

            const newProjectVersion = await publishProject(page, project.id);

            expect(newProjectVersion).toBe(projectVersion + 1);

            await page.goto(`/automation/project-deployments2?projectId=${project.id}`);

            await page.getByRole('button', {name: `Update ${name} to V${newProjectVersion}`}).click();

            const dialog = page.getByRole('dialog', {name: 'Change Project Version'});

            await expect(dialog.getByRole('combobox')).toContainText(`V${newProjectVersion}`);

            await dialog.getByRole('button', {name: 'Next'}).click();
            await dialog.getByRole('button', {name: 'Save'}).click();

            await expect(dialog).toBeHidden();

            expect(await readDeployment()).toMatchObject({
                projectDeploymentWorkflows: [{enabled: true}],
                projectVersion: newProjectVersion,
            });

            await expect(page.getByRole('button', {name: new RegExp(`^Update ${name} to V`)})).toHaveCount(0);
        } finally {
            await deleteDeployment(page, deploymentId);
        }
    });
});
