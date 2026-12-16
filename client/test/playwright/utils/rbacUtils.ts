import {
    APIRequestContext,
    APIResponse,
    Browser,
    BrowserContext,
    Locator,
    Page,
    expect,
    request,
} from '@playwright/test';
import {readFileSync} from 'fs';

import {readInvitationKey} from './accountUtils';
import {SAMPLE_WORKFLOW_PATH, TEST_USER} from './constants';
import getRandomString from './getRandomString';
import {login} from './login';

export type BuiltInRoleType = 'ADMIN' | 'EDITOR' | 'VIEWER';

export interface RoleUserI {
    email: string;
    login: string;
    password: string;
    role: string;
    userId?: string;
}

export interface CustomRoleI {
    id: string;
    name: string;
    scopes: string[];
}

export interface RbacWorkspaceI {
    id: number;
    name: string;
    projectId: number;
    projectName: string;
    projectWorkflowId: number;
    workflowId: string;
}

export const RBAC_BASE_URL = process.env.PLAYWRIGHT_BASE_URL || 'http://127.0.0.1:5173';

const ADMIN_EMAIL = process.env.PLAYWRIGHT_ADMIN_EMAIL || TEST_USER.email;

const ADMIN_PASSWORD = process.env.PLAYWRIGHT_ADMIN_PASSWORD || TEST_USER.password;

const ROLE_USER_PASSWORD = 'Playwright-Role-1';

export async function getXsrfToken(apiContext: APIRequestContext): Promise<string> {
    await apiContext.get('/api/account');

    const storageState = await apiContext.storageState();

    return storageState.cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value || '';
}

export async function createUserApiContext(
    baseURL: string,
    email: string,
    password: string
): Promise<APIRequestContext> {
    const apiContext = await request.newContext({baseURL});

    const healthResponse = await apiContext.get('/actuator/health').catch(() => undefined);

    expect(
        healthResponse?.ok(),
        `the ByteChef server behind ${baseURL} is not answering /actuator/health (status ${healthResponse?.status()}); start it before running the RBAC tests`
    ).toBeTruthy();

    const xsrfToken = await getXsrfToken(apiContext);

    const response = await apiContext.post('/api/authentication', {
        form: {password, 'remember-me': 'false', username: email},
        headers: {'X-XSRF-TOKEN': xsrfToken},
    });

    expect(response.ok(), `login of ${email} failed: ${response.status()}`).toBeTruthy();

    return apiContext;
}

export async function createAdminApiContext(baseURL: string): Promise<APIRequestContext> {
    return createUserApiContext(baseURL, ADMIN_EMAIL, ADMIN_PASSWORD);
}

export async function createRoleUserApiContext(baseURL: string, roleUser: RoleUserI): Promise<APIRequestContext> {
    return createUserApiContext(baseURL, roleUser.email, roleUser.password);
}

export interface GraphQlErrorI {
    extensions?: Record<string, unknown>;
    message: string;
}

export interface GraphQlResponseI<T> {
    data: T | null;
    errors?: GraphQlErrorI[];
}

export async function postGraphQl<T = Record<string, unknown>>(
    apiContext: APIRequestContext,
    query: string,
    variables: Record<string, unknown> = {}
): Promise<GraphQlResponseI<T>> {
    const xsrfToken = await getXsrfToken(apiContext);

    const response = await apiContext.post('/graphql', {
        data: {query, variables},
        headers: {'X-XSRF-TOKEN': xsrfToken},
    });

    expect(response.status(), `POST /graphql answered ${response.status()}: ${await response.text()}`).toBe(200);

    return response.json();
}

export async function sendInternalApi(
    apiContext: APIRequestContext,
    method: 'DELETE' | 'GET' | 'PATCH' | 'POST' | 'PUT',
    path: string,
    data?: unknown
): Promise<APIResponse> {
    const xsrfToken = await getXsrfToken(apiContext);

    return apiContext.fetch(path, {data, headers: {'X-XSRF-TOKEN': xsrfToken}, method});
}

export async function graphql<T>(
    apiContext: APIRequestContext,
    query: string,
    variables: Record<string, unknown>
): Promise<T> {
    const xsrfToken = await getXsrfToken(apiContext);

    const response = await apiContext.post('/graphql', {
        data: {query, variables},
        headers: {'X-XSRF-TOKEN': xsrfToken},
    });

    const body = await response.json();

    expect(body.errors, JSON.stringify(body.errors)).toBeUndefined();

    return body.data as T;
}

export async function internalApi<T>(
    apiContext: APIRequestContext,
    method: 'DELETE' | 'GET' | 'PATCH' | 'POST' | 'PUT',
    path: string,
    data?: unknown
): Promise<T> {
    const xsrfToken = await getXsrfToken(apiContext);

    const response = await apiContext.fetch(`/api/automation/internal${path}`, {
        data,
        headers: {'X-XSRF-TOKEN': xsrfToken},
        method,
    });

    expect(response.ok(), `${method} ${path} failed: ${response.status()} ${await response.text()}`).toBeTruthy();

    const text = await response.text();

    return (text ? JSON.parse(text) : undefined) as T;
}

export async function createRbacWorkspace(apiContext: APIRequestContext): Promise<RbacWorkspaceI> {
    const name = `rbac_${getRandomString()}`;

    const workspace = await internalApi<{id: number}>(apiContext, 'POST', '/workspaces', {name});

    const projectName = `project_${getRandomString()}`;

    const projectId = await internalApi<number>(apiContext, 'POST', '/projects', {
        name: projectName,
        workspaceId: workspace.id,
    });

    const {projectWorkflowId} = await internalApi<{projectWorkflowId: number}>(
        apiContext,
        'POST',
        `/projects/${projectId}/workflows`,
        {definition: readFileSync(SAMPLE_WORKFLOW_PATH, 'utf-8')}
    );

    const projectWorkflows = await internalApi<{id: string; projectWorkflowId: number}[]>(
        apiContext,
        'GET',
        `/projects/${projectId}/workflows`
    );

    const workflowId = projectWorkflows.find((workflow) => workflow.projectWorkflowId === projectWorkflowId)!.id;

    return {id: workspace.id, name, projectId, projectName, projectWorkflowId, workflowId};
}

export async function publishRbacWorkspaceProject(
    apiContext: APIRequestContext,
    workspace: RbacWorkspaceI
): Promise<void> {
    await internalApi(apiContext, 'POST', `/projects/${workspace.projectId}/publish`, {description: 'rbac'});

    const [draftWorkflow] = await internalApi<{id: string; projectWorkflowId: number}[]>(
        apiContext,
        'GET',
        `/projects/${workspace.projectId}/workflows`
    );

    workspace.projectWorkflowId = draftWorkflow.projectWorkflowId;
    workspace.workflowId = draftWorkflow.id;
}

export async function deleteRbacWorkspace(apiContext: APIRequestContext, workspace: RbacWorkspaceI): Promise<void> {
    await internalApi(apiContext, 'DELETE', `/projects/${workspace.projectId}`).catch(() => undefined);

    await internalApi(apiContext, 'DELETE', `/workspaces/${workspace.id}`).catch(() => undefined);
}

export async function readClaimKey(email: string): Promise<string> {
    const {key} = await readInvitationKey(email);

    return key;
}

async function claimAccount(baseURL: string, email: string): Promise<void> {
    const claimKey = await readClaimKey(email);

    const anonymousContext = await request.newContext({baseURL});

    try {
        const xsrfToken = await getXsrfToken(anonymousContext);

        const response = await anonymousContext.post('/api/account/accept-invitation', {
            data: {key: claimKey, newPassword: ROLE_USER_PASSWORD},
            headers: {'X-XSRF-TOKEN': xsrfToken},
        });

        expect(response.ok(), `claiming ${email} failed: ${response.status()}`).toBeTruthy();
    } finally {
        await anonymousContext.dispose();
    }
}

export async function createRoleUser(
    apiContext: APIRequestContext,
    baseURL: string,
    workspace: RbacWorkspaceI,
    role: BuiltInRoleType
): Promise<RoleUserI> {
    const email = `rbac_${role.toLowerCase()}_${getRandomString().slice(0, 8)}@localhost.com`;

    const userLogin = email;

    await graphql(
        apiContext,
        `
            mutation InviteUser($email: String!, $role: String!, $workspaces: [WorkspaceAssignmentInput!]) {
                inviteUser(email: $email, role: $role, workspaces: $workspaces)
            }
        `,
        {email, role: 'ROLE_USER', workspaces: [{roleName: role, workspaceId: String(workspace.id)}]}
    );

    await claimAccount(baseURL, email);

    return {
        email,
        login: userLogin,
        password: ROLE_USER_PASSWORD,
        role,
        userId: await fetchUserId(apiContext, userLogin),
    };
}

export async function fetchUserId(apiContext: APIRequestContext, login: string): Promise<string> {
    const data = await graphql<{user: {id: string} | null}>(
        apiContext,
        'query User($login: String!) { user(login: $login) { id } }',
        {login}
    );

    expect(data.user, `no user with login ${login}`).toBeTruthy();

    return data.user!.id;
}

export async function createAccount(
    apiContext: APIRequestContext,
    baseURL: string,
    authority: 'ROLE_ADMIN' | 'ROLE_USER' = 'ROLE_USER'
): Promise<RoleUserI> {
    const email = `rbac_account_${getRandomString().slice(0, 8)}@localhost.com`;

    const userLogin = email;

    await graphql(
        apiContext,
        'mutation InviteUser($email: String!, $role: String!) { inviteUser(email: $email, role: $role) }',
        {email, role: authority}
    );

    await claimAccount(baseURL, email);

    return {
        email,
        login: userLogin,
        password: ROLE_USER_PASSWORD,
        role: authority,
        userId: await fetchUserId(apiContext, userLogin),
    };
}

export async function deleteRoleUser(apiContext: APIRequestContext, roleUser: RoleUserI): Promise<void> {
    await graphql(apiContext, 'mutation DeleteUser($login: String!) { deleteUser(login: $login) }', {
        login: roleUser.login,
    }).catch(() => undefined);
}

export async function createCustomRole(apiContext: APIRequestContext, scopes: string[]): Promise<CustomRoleI> {
    const name = `rbac_role_${getRandomString()}`;

    const data = await graphql<{createCustomRole: CustomRoleI}>(
        apiContext,
        `
            mutation CreateCustomRole($input: CreateCustomRoleInput!) {
                createCustomRole(input: $input) {
                    id
                    name
                    scopes
                }
            }
        `,
        {input: {name, scopes}}
    );

    return data.createCustomRole;
}

export async function updateCustomRoleScopes(
    apiContext: APIRequestContext,
    customRole: CustomRoleI,
    scopes: string[]
): Promise<void> {
    await graphql(
        apiContext,
        `
            mutation UpdateCustomRole($id: ID!, $input: UpdateCustomRoleInput!) {
                updateCustomRole(id: $id, input: $input) {
                    id
                }
            }
        `,
        {id: customRole.id, input: {name: customRole.name, scopes}}
    );
}

export async function deleteCustomRole(apiContext: APIRequestContext, customRole: CustomRoleI): Promise<void> {
    await graphql(apiContext, 'mutation DeleteCustomRole($id: ID!) { deleteCustomRole(id: $id) }', {
        id: customRole.id,
    }).catch(() => undefined);
}

export async function createCustomRoleUser(
    apiContext: APIRequestContext,
    baseURL: string,
    workspace: RbacWorkspaceI,
    customRole: CustomRoleI
): Promise<RoleUserI> {
    const email = `rbac_custom_${getRandomString().slice(0, 8)}@localhost.com`;

    const userLogin = email;

    const data = await graphql<{inviteWorkspaceUser: {userId: string}}>(
        apiContext,
        `
            mutation InviteWorkspaceUser($workspaceId: ID!, $email: String!, $customRoleId: ID) {
                inviteWorkspaceUser(workspaceId: $workspaceId, email: $email, customRoleId: $customRoleId) {
                    userId
                }
            }
        `,
        {customRoleId: customRole.id, email, workspaceId: String(workspace.id)}
    );

    await claimAccount(baseURL, email);

    return {
        email,
        login: userLogin,
        password: ROLE_USER_PASSWORD,
        role: customRole.name,
        userId: data.inviteWorkspaceUser.userId,
    };
}

export type EnvironmentType = 'DEVELOPMENT' | 'PRODUCTION' | 'STAGING';

export const ENVIRONMENT_IDS: Record<EnvironmentType, number> = {
    DEVELOPMENT: 0,
    PRODUCTION: 2,
    STAGING: 1,
};

export async function setEnvironmentRole(
    apiContext: APIRequestContext,
    workspace: RbacWorkspaceI,
    roleUser: RoleUserI,
    environment: EnvironmentType,
    role: BuiltInRoleType
): Promise<void> {
    const userData = await graphql<{user: {id: string}}>(
        apiContext,
        'query User($login: String!) { user(login: $login) { id } }',
        {login: roleUser.login}
    );

    await graphql(
        apiContext,
        `
            mutation SetWorkspaceUserEnvironmentRole(
                $workspaceId: ID!
                $userId: ID!
                $environment: EnvironmentEnum!
                $role: WorkspaceRole
            ) {
                setWorkspaceUserEnvironmentRole(
                    workspaceId: $workspaceId
                    userId: $userId
                    environment: $environment
                    role: $role
                ) {
                    userId
                }
            }
        `,
        {environment, role, userId: userData.user.id, workspaceId: String(workspace.id)}
    );
}

async function preselectWorkspaceAndEnvironment(
    context: BrowserContext,
    workspaceId: number,
    environment: EnvironmentType
): Promise<void> {
    await context.addInitScript(
        ({environmentId, selectedWorkspaceId}) => {
            if (window.sessionStorage.getItem('bytechef.e2e.environmentSeeded')) {
                return;
            }

            window.sessionStorage.setItem('bytechef.e2e.environmentSeeded', 'true');

            window.localStorage.setItem(
                'bytechef.workspace',
                JSON.stringify({state: {currentWorkspaceId: selectedWorkspaceId}, version: 0})
            );

            window.localStorage.setItem(
                'bytechef.environment',
                JSON.stringify({state: {currentEnvironmentId: environmentId}, version: 0})
            );
        },
        {environmentId: ENVIRONMENT_IDS[environment], selectedWorkspaceId: workspaceId}
    );
}

export async function openAsRoleUser(
    browser: Browser,
    baseURL: string,
    roleUser: RoleUserI,
    workspace: RbacWorkspaceI,
    environment: EnvironmentType = 'DEVELOPMENT'
): Promise<{context: BrowserContext; page: Page}> {
    const context = await browser.newContext({baseURL});

    await preselectWorkspaceAndEnvironment(context, workspace.id, environment);

    const page = await context.newPage();

    await login(page, roleUser.email, roleUser.password);

    return {context, page};
}

export async function openAsTenantAdmin(
    browser: Browser,
    baseURL: string,
    workspace?: RbacWorkspaceI
): Promise<{context: BrowserContext; page: Page}> {
    const context = await browser.newContext({baseURL});

    if (workspace) {
        await preselectWorkspaceAndEnvironment(context, workspace.id, 'DEVELOPMENT');
    }

    const page = await context.newPage();

    await login(page, ADMIN_EMAIL, ADMIN_PASSWORD);

    return {context, page};
}

export async function expectPresence(
    page: Page,
    locatorName: RegExp | string,
    present: boolean,
    role: 'button' | 'menuitem'
): Promise<void> {
    const locator = page.getByRole(role, {exact: typeof locatorName === 'string', name: locatorName}).first();

    if (present) {
        await expect(locator).toBeVisible();
    } else {
        await expect(locator).toHaveCount(0);
    }
}

export async function requestWorkflowUpdateAs(page: Page, workflowId: string): Promise<number> {
    const cookies = await page.context().cookies();

    const xsrfToken = cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value || '';

    const workflowResponse = await page.request.get(`/api/automation/internal/workflows/${workflowId}`);

    const workflow = await workflowResponse.json();

    const updateResponse = await page.request.put(`/api/automation/internal/workflows/${workflowId}`, {
        data: {__version: workflow.__version, definition: workflow.definition},
        headers: {'X-XSRF-TOKEN': xsrfToken},
    });

    return updateResponse.status();
}

export async function requestNodeParameterUpdateAs(page: Page, workflowId: string): Promise<number> {
    const cookies = await page.context().cookies();

    const xsrfToken = cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value || '';

    const response = await page.request.patch(
        `/api/platform/internal/workflows/${workflowId}/workflow-nodes/var_1/parameters?environmentId=0`,
        {
            data: {path: 'value.String', type: 'STRING', value: 'foo'},
            headers: {'X-XSRF-TOKEN': xsrfToken},
        }
    );

    return response.status();
}

export async function requestWorkflowTestAs(page: Page, workflowId: string): Promise<number> {
    const cookies = await page.context().cookies();

    const xsrfToken = cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value || '';

    const response = await page.request.post(`/api/platform/internal/workflows/${workflowId}/tests?environmentId=0`, {
        data: {},
        headers: {'X-XSRF-TOKEN': xsrfToken},
    });

    return response.status();
}

export const PAGE_BODY_TEXT = {
    apiCollections: /^(Create your first API collection|Filter by:)$/,
    connections: /^(Connect your first app|Filter by:)$/,
    dataTables: /^(Create your first data table|Filter by:)$/,
    deployments: /^(Nothing to deploy yet|Publish a project to deploy it|Create your first deployment|Filter by:)$/,
    mcpServers: /^(Create your first MCP server|Filter by:)$/,
    workspaceUsers: /^(Email|You do not have permission to manage members of this workspace\.)$/,
};

export async function openPage(page: Page, path: string, pageBodyText: RegExp): Promise<void> {
    await page.goto(path);

    const pageMain = page.locator('main:not(:has(main))');

    await expect(pageMain.getByText(pageBodyText).filter({visible: true}).first()).toBeVisible({timeout: 30000});
}

export async function openDevelopmentProjectDeployments(page: Page, projectId: number | string): Promise<void> {
    await openPage(page, `/automation/projects?projectId=${projectId}&tab=deployments`, /^No deployments in /);
}

export async function expandProjectItem(page: Page, projectId: number | string): Promise<Locator> {
    const projectContainer = page.locator(`[data-project-id="${projectId}"]`);

    await projectContainer.getByRole('button', {name: 'Toggle project'}).click();

    await expect(projectContainer.getByRole('tab', {name: 'Workflows'})).toBeVisible();

    return projectContainer;
}
