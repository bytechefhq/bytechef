import {type Page, expect} from '@playwright/test';

import {workspaceRolesTest as test} from '../../fixtures/workspaceRoles';
import {
    type BuiltInRoleType,
    PAGE_BODY_TEXT,
    RBAC_BASE_URL,
    expandProjectItem,
    expectPresence,
    openAsRoleUser,
    openDevelopmentProjectDeployments,
    openPage,
    publishRbacWorkspaceProject,
} from '../../utils/rbacUtils';

interface RoleExpectationsI {
    createApiCollection: boolean;
    createDataTable: boolean;
    createDeployment: boolean;
    createMcpServer: boolean;
    createProject: boolean;
    createWorkflow: boolean;
    deleteProject: boolean;
    duplicateProject: boolean;
    editProject: boolean;
    gitConfiguration: boolean;
    inviteMember: boolean;
    pullProjectFromGit: boolean;
    shareProject: boolean;
}

const ROLE_EXPECTATIONS: Record<BuiltInRoleType, RoleExpectationsI> = {
    ADMIN: {
        createApiCollection: true,
        createDataTable: true,
        createDeployment: true,
        createMcpServer: true,
        createProject: true,
        createWorkflow: true,
        deleteProject: true,
        duplicateProject: true,
        editProject: true,
        gitConfiguration: true,
        inviteMember: true,
        pullProjectFromGit: true,
        shareProject: true,
    },
    EDITOR: {
        createApiCollection: true,
        createDataTable: true,
        createDeployment: true,
        createMcpServer: true,
        createProject: true,
        createWorkflow: true,
        deleteProject: false,
        duplicateProject: true,
        editProject: true,
        gitConfiguration: false,
        inviteMember: false,
        pullProjectFromGit: false,
        shareProject: false,
    },
    VIEWER: {
        createApiCollection: false,
        createDataTable: false,
        createDeployment: false,
        createMcpServer: false,
        createProject: false,
        createWorkflow: false,
        deleteProject: false,
        duplicateProject: false,
        editProject: false,
        gitConfiguration: false,
        inviteMember: false,
        pullProjectFromGit: false,
        shareProject: false,
    },
};

test.describe.configure({mode: 'default'});

for (const role of ['VIEWER', 'EDITOR', 'ADMIN'] as BuiltInRoleType[]) {
    const expectations = ROLE_EXPECTATIONS[role];

    test.describe(`${role} workspace member`, () => {
        let page: Page;

        test.beforeEach(async ({browser, rbacWorkspace, roleUsers}) => {
            ({page} = await openAsRoleUser(browser, RBAC_BASE_URL, roleUsers[role], rbacWorkspace));
        });

        test.afterEach(async () => {
            await page?.context().close();
        });

        test('projects page offers only the project actions the role holds', async ({rbacWorkspace}) => {
            await openPage(page, '/automation/projects', new RegExp(rbacWorkspace.projectName));

            await test.step('create project', async () => {
                await expect(page.locator('button[aria-label="Create Project"]')).toHaveCount(
                    expectations.createProject ? 1 : 0
                );
            });

            await test.step('create workflow', async () => {
                const projectContainer = await expandProjectItem(page, rbacWorkspace.projectId);

                await expect(projectContainer.getByRole('button', {exact: true, name: 'Create Workflow'})).toHaveCount(
                    expectations.createWorkflow ? 1 : 0
                );
            });

            await test.step('project menu', async () => {
                await page.getByTestId(`${rbacWorkspace.projectId}-moreProjectActionsButton`).click();

                await expect(page.getByRole('menuitem', {name: 'Export Project'})).toBeVisible();

                await expectPresence(page, 'Edit Project', expectations.editProject, 'menuitem');
                await expectPresence(page, 'Duplicate Project', expectations.duplicateProject, 'menuitem');
                await expectPresence(page, 'Share Project', expectations.shareProject, 'menuitem');

                if (!expectations.pullProjectFromGit) {
                    await expectPresence(page, 'Pull Project from Git', false, 'menuitem');
                }

                if (!expectations.gitConfiguration) {
                    await expectPresence(page, 'Git Configuration', false, 'menuitem');
                }

                await expectPresence(page, 'Delete Project', expectations.deleteProject, 'menuitem');

                await page.keyboard.press('Escape');
            });
        });

        test('project deployments tab offers deploy only to roles that may deploy', async ({
            adminApi,
            rbacWorkspace,
        }) => {
            await publishRbacWorkspaceProject(adminApi, rbacWorkspace);

            await openDevelopmentProjectDeployments(page, rbacWorkspace.projectId);

            await expectPresence(page, 'Deploy', expectations.createDeployment, 'button');
        });

        test('project header offers deploy only to roles that may deploy', async ({adminApi, rbacWorkspace}) => {
            await publishRbacWorkspaceProject(adminApi, rbacWorkspace);

            await page.goto(
                `/automation/projects/${rbacWorkspace.projectId}/project-workflows/${rbacWorkspace.projectWorkflowId}`
            );

            const projectDeploymentsButton = page.getByRole('button', {exact: true, name: 'Project Deployments'});

            await expect(projectDeploymentsButton).toBeVisible({timeout: 30000});

            const deployButton = page.getByRole('button', {exact: true, name: 'Deploy'});

            if (expectations.createDeployment) {
                await expect(deployButton).toBeEnabled();
            } else {
                await expect(deployButton).toBeDisabled();
            }

            await projectDeploymentsButton.click();

            const projectDeploymentsSheet = page.getByRole('dialog', {name: 'Project Deployments'});

            await expect(projectDeploymentsSheet.getByText(/^No deployments in /)).toBeVisible();

            await expect(projectDeploymentsSheet.getByRole('button', {exact: true, name: 'Deploy'})).toHaveCount(
                expectations.createDeployment ? 1 : 0
            );
        });

        test('MCP servers page offers create only to roles that may create servers', async () => {
            await openPage(page, '/automation/mcp-servers', PAGE_BODY_TEXT.mcpServers);

            await expectPresence(page, /^(New|Create) MCP Server$/, expectations.createMcpServer, 'button');
        });

        test('data tables page offers create only to roles that may create tables', async () => {
            await openPage(page, '/automation/datatables', PAGE_BODY_TEXT.dataTables);

            await expectPresence(page, /^(New|Create) Table$/, expectations.createDataTable, 'button');
        });

        test('API collections page offers create only to roles that may create collections', async () => {
            await openPage(page, '/automation/api-platform/api-collections', PAGE_BODY_TEXT.apiCollections);

            await expectPresence(page, /^(New|Create) API Collection$/, expectations.createApiCollection, 'button');
        });

        test('connections page offers create to every role', async () => {
            await openPage(page, '/automation/connections', PAGE_BODY_TEXT.connections);

            await expectPresence(page, /^(New|Create) Connection$/, true, 'button');
        });

        test('workspace users page offers invites only to workspace admins', async () => {
            await openPage(page, '/automation/settings/workspace-users', PAGE_BODY_TEXT.workspaceUsers);

            await expectPresence(page, 'Invite User', expectations.inviteMember, 'button');
        });
    });
}
