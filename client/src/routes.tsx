import ImportApp from '@/ImportApp';
import AiHubEnabled from '@/ee/pages/automation/ai-hub/AiHubEnabled';
import AiHubPageSkeleton from '@/ee/pages/automation/ai-hub/AiHubPageSkeleton';
import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import AppEventListSkeleton from '@/ee/pages/embedded/app-events2/components/AppEventListSkeleton';
import DevelopmentAutomationConfigurationsRedirect from '@/ee/pages/embedded/automation-configurations/DevelopmentAutomationConfigurationsRedirect';
import ConnectedUserListSkeleton from '@/ee/pages/embedded/connected-users2/components/ConnectedUserListSkeleton';
import loadEmbeddedIndexRedirect from '@/ee/pages/embedded/getting-started/loadEmbeddedIndexRedirect';
import {
    EMBEDDED_DEFAULT_ROUTE_PATH,
    EMBEDDED_GETTING_STARTED_ROUTE_PATH,
} from '@/ee/pages/embedded/getting-started/resolveEmbeddedIndexRedirect';
import DevelopmentIntegrationInstanceConfigurationsRedirect from '@/ee/pages/embedded/integration-instance-configurations/DevelopmentIntegrationInstanceConfigurationsRedirect';
import ConfigurationListSkeleton from '@/ee/pages/embedded/integration-instance-configurations2/components/ConfigurationListSkeleton';
import IntegrationListSkeleton from '@/ee/pages/embedded/integrations2/components/IntegrationListSkeleton';
import TriggerSubscriptionListSkeleton from '@/ee/pages/embedded/trigger-subscriptions2/components/TriggerSubscriptionListSkeleton';
import AcceptInvitation from '@/pages/account/public/AcceptInvitation';
import AccountErrorPage from '@/pages/account/public/AccountErrorPage';
import Login from '@/pages/account/public/Login';
import OAuth2Consent from '@/pages/account/public/OAuth2Consent';
import OAuth2Redirect from '@/pages/account/public/OAuth2Redirect';
import PasswordResetEmailSent from '@/pages/account/public/PasswordResetEmailSent';
import PasswordResetFinish from '@/pages/account/public/PasswordResetFinish';
import PasswordResetInit from '@/pages/account/public/PasswordResetInit';
import Register from '@/pages/account/public/Register';
import RegisterSuccess from '@/pages/account/public/RegisterSuccess';
import VerifyEmail from '@/pages/account/public/VerifyEmail';
import AssetFileListSkeleton from '@/pages/automation/asset-files2/components/AssetFileListSkeleton';
import ConnectionListSkeleton from '@/pages/automation/connections2/components/ConnectionListSkeleton';
import DataTableListSkeleton from '@/pages/automation/datatables2/components/DataTableListSkeleton';
import ExternalInvocationListSkeleton from '@/pages/automation/external-invocations2/components/ExternalInvocationListSkeleton';
import loadAutomationIndexRedirect, {
    ensureApplicationInfoLoaded,
} from '@/pages/automation/getting-started/loadAutomationIndexRedirect';
import {AUTOMATION_GETTING_STARTED_ROUTE_PATH} from '@/pages/automation/getting-started/resolveAutomationIndexRedirect';
import KnowledgeBaseListSkeleton from '@/pages/automation/knowledge-bases2/components/KnowledgeBaseListSkeleton';
import DevelopmentProjectDeploymentsRedirect from '@/pages/automation/project-deployments/DevelopmentProjectDeploymentsRedirect';
import DeploymentListSkeleton from '@/pages/automation/project-deployments2/components/DeploymentListSkeleton';
import ProjectAgentSkeleton from '@/pages/automation/project/components/ProjectAgentSkeleton';
import loadProject from '@/pages/automation/project/loadProject';
import ProjectListSkeleton from '@/pages/automation/projects2/components/ProjectListSkeleton';
import ResumeForm from '@/pages/automation/resume-form/ResumeForm';
import ServerListSkeleton from '@/pages/automation/servers2/components/ServerListSkeleton';
import PrebuiltTemplatesRoute from '@/pages/automation/templates/components/PrebuiltTemplatesRoute';
import TriggerForm from '@/pages/automation/trigger-form/TriggerForm';
import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {AccessControl} from '@/shared/auth/AccessControl';
import PrivateRoute from '@/shared/auth/PrivateRoute';
import ListPageSkeleton from '@/shared/components/list2/ListPageSkeleton';
import ExecutionListSkeleton from '@/shared/components/workflow-executions2/ExecutionListSkeleton';
import {AUTHORITIES} from '@/shared/constants';
import EEVersion from '@/shared/edition/EEVersion';
import ErrorPage from '@/shared/error/ErrorPage';
import LazyLoadWrapper from '@/shared/error/LazyLoadWrapper';
import PageNotFound from '@/shared/error/PageNotFound';
import AutomationEnvironmentAccessGuard from '@/shared/layout/AutomationEnvironmentAccessGuard';
import EmbeddedEnvironmentAccessGuard from '@/shared/layout/EmbeddedEnvironmentAccessGuard';
import EmbeddedIndexRedirect from '@/shared/layout/EmbeddedIndexRedirect';
import Settings from '@/shared/layout/Settings';
import SettingsIndexRedirect from '@/shared/layout/SettingsIndexRedirect';
import SettingsLayout from '@/shared/layout/SettingsLayout';
import {getSettingsNavItems} from '@/shared/layout/settingsNavItems';
import {ProjectApi} from '@/shared/middleware/automation/configuration';
import {EnvironmentApi} from '@/shared/middleware/platform/configuration';
import LegacyAgentsRedirect from '@/shared/navigation/LegacyAgentsRedirect';
import OrganizationSettingsRedirect from '@/shared/navigation/OrganizationSettingsRedirect';
import PlatformTypeRoute from '@/shared/navigation/PlatformTypeRoute';
import {getDisabledPlatformTypeRedirectPath} from '@/shared/navigation/platformMode';
import {
    AI_HUB_MEMORIES_SETTINGS_PATH,
    AI_SKILLS_SETTINGS_PATH,
    AI_SKILL_COMPOSER_SETTINGS_PATH,
    API_CONNECTORS_SETTINGS_PATH,
    CUSTOM_COMPONENTS_SETTINGS_PATH,
    MEMORIES_SETTINGS_PATH,
    ORGANIZATION_SETTINGS_PAGES,
    ORGANIZATION_SETTINGS_PATH,
} from '@/shared/navigation/settingsPaths';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {EnvironmentKeys} from '@/shared/queries/platform/environments.queries';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import redirectOutsideDevelopmentEnvironment from '@/shared/util/redirectOutsideDevelopmentEnvironment';
import {QueryClient} from '@tanstack/react-query';
import {Suspense, lazy} from 'react';
import {Navigate, createBrowserRouter, redirect, useLocation} from 'react-router-dom';

const App = lazy(() => import('@/App'));
const AccountProfile = lazy(() => import('@/pages/account/settings/AccountProfile'));
const AiHub = lazy(() => import('@/ee/pages/automation/ai-hub/AiHub'));
const AiHubSettings = lazy(() => import('@/ee/pages/automation/ai-hub/settings/AiHubSettings'));
const AiSkills = lazy(() => import('@/pages/automation/ai/skills/AiSkills'));
const AiSkills2 = lazy(() => import('@/pages/automation/ai/skills2/AiSkills2'));
const Appearance = lazy(() => import('@/pages/account/settings/Appearance'));
const AutomationConnections = lazy(() =>
    import('@/pages/automation/connections/Connections').then((module) => ({default: module.Connections}))
);
const AutomationConnections2 = lazy(() =>
    import('@/pages/automation/connections2/Connections2').then((module) => ({default: module.Connections2}))
);
const AutomationExternalInvocations = lazy(() =>
    import('@/pages/automation/external-invocations/AutomationExternalInvocations').then((module) => ({
        default: module.AutomationExternalInvocations,
    }))
);
const AssetFiles = lazy(() => import('@/pages/automation/asset-files/AssetFiles'));
const AssetFiles2 = lazy(() => import('@/pages/automation/asset-files2/AssetFiles2'));
const AutomationExecutions = lazy(() =>
    import('@/pages/automation/workflow-executions/WorkflowExecutions').then((module) => ({
        default: module.WorkflowExecutions,
    }))
);
const AutomationExecutions2 = lazy(() => import('@/pages/automation/workflow-executions2/WorkflowExecutions2'));
const AutomationExternalInvocations2 = lazy(
    () => import('@/pages/automation/external-invocations2/AutomationExternalInvocations2')
);
const DataTables = lazy(() => import('@/pages/automation/datatables/DataTables'));
const DataTables2 = lazy(() => import('@/pages/automation/datatables2/DataTables2'));
const AppDetail = lazy(() => import('@/pages/automation/apps/App'));
const DataTable = lazy(() => import('@/pages/automation/datatable/DataTable'));
const Home = lazy(() => import('@/pages/home/Home'));
const KnowledgeBase = lazy(() => import('@/pages/automation/knowledge-base/KnowledgeBase'));
const KnowledgeBases = lazy(() => import('@/pages/automation/knowledge-bases/KnowledgeBases'));
const KnowledgeBases2 = lazy(() => import('@/pages/automation/knowledge-bases2/KnowledgeBases2'));
const KnowledgeBase2 = lazy(() => import('@/pages/automation/knowledge-bases2/KnowledgeBase2'));
const McpServer = lazy(() => import('@/pages/settings/platform/mcp-server/McpServer'));
const A2aServers = lazy(() => import('@/pages/automation/a2a-servers/A2aServers'));
const A2aServers2 = lazy(() => import('@/pages/automation/a2a-servers2/A2aServers2'));
const McpServers = lazy(() => import('@/pages/automation/mcp-servers/McpServers'));
const McpServers2 = lazy(() => import('@/pages/automation/mcp-servers2/McpServers2'));
const Notifications = lazy(() => import('@/pages/settings/platform/notifications/Notifications'));
const Notifications2 = lazy(() => import('@/pages/settings/platform/notifications2/Notifications2'));
const Portal = lazy(() => import('@/pages/automation/portal/Portal'));
const Project = lazy(loadProject);
const ProjectAgent = lazy(() => import('@/pages/automation/project/ProjectAgent'));
const ProjectDataSync = lazy(() => import('@/pages/automation/project/ProjectDataSync'));
const ProjectDeployments = lazy(() => import('@/pages/automation/project-deployments/ProjectDeployments'));
const ProjectDeployments2 = lazy(() => import('@/pages/automation/project-deployments2/ProjectDeployments2'));
const ProjectTemplate = lazy(() => import('@/pages/automation/template/project-template/ProjectTemplate'));
const ProjectTemplateDetail = lazy(() => import('@/pages/automation/template/project-template/ProjectTemplateDetail'));
const ProjectTemplates = lazy(() => import('@/pages/automation/templates/project-templates/ProjectTemplates'));
const Projects = lazy(() => import('@/pages/automation/projects/Projects'));
const Projects2 = lazy(() => import('@/pages/automation/projects2/Projects2'));
const Sessions = lazy(() => import('@/pages/account/settings/Sessions'));
const ApprovalTasks = lazy(() => import('@/pages/automation/approval-tasks/ApprovalTasks'));
const Chat = lazy(() => import('@/pages/automation/chats/Chat'));
const Chats = lazy(() => import('@/pages/automation/chats/Chats'));
const WorkflowTemplate = lazy(() => import('@/pages/automation/template/workflow-template/WorkflowTemplate'));
const WorkflowTemplates = lazy(() => import('@/pages/automation/templates/workflow-templates/WorkflowTemplates'));

const AiProviders = lazy(() => import('@/pages/settings/platform/ai-providers/AiProviders'));
const WebSearchProviders = lazy(() => import('@/pages/settings/platform/web-search-providers/WebSearchProviders'));
const ApiClients = lazy(() => import('@/ee/pages/automation/api-platform/api-clients/ApiClients'));
const ApiClients2 = lazy(() => import('@/ee/pages/automation/api-platform/api-clients2/ApiClients2'));
const ApiCollections = lazy(() => import('@/ee/pages/automation/api-platform/api-collections/ApiCollections'));
const ApiCollections2 = lazy(() => import('@/ee/pages/automation/api-platform/api-collections2/ApiCollections2'));
const ApiConnectorManualPage = lazy(
    () => import('@/ee/pages/settings/platform/api-connectors/pages/ApiConnectorManualPage')
);
const ApiConnectorImportPage = lazy(
    () => import('@/ee/pages/settings/platform/api-connectors/pages/ApiConnectorImportPage')
);
const ApiConnectorAiPage = lazy(() => import('@/ee/pages/settings/platform/api-connectors/pages/ApiConnectorAiPage'));
const EmbeddedApiKeys = lazy(() => import('@/ee/pages/settings/embedded/api-keys/ApiKeys'));
const EmbeddedApiKeys2 = lazy(() => import('@/ee/pages/settings/embedded/api-keys2/ApiKeys2'));
const EmbeddedMembers = lazy(() => import('@/ee/pages/settings/embedded/members/EmbeddedMembers'));
const EmbeddedMemories = lazy(() => import('@/ee/pages/settings/embedded/memories/EmbeddedMemories'));
const EmbeddedMemories2 = lazy(() => import('@/ee/pages/settings/embedded/memories2/EmbeddedMemories2'));
const AppEvents = lazy(() => import('@/ee/pages/embedded/app-events/AppEvents'));
const AppEvents2 = lazy(() => import('@/ee/pages/embedded/app-events2/AppEvents2'));
const AutomationGettingStarted = lazy(() => import('@/pages/automation/getting-started/AutomationGettingStarted'));
const EmbeddedGettingStarted = lazy(() => import('@/ee/pages/embedded/getting-started/EmbeddedGettingStarted'));
const AdminApiKeys = lazy(() => import('@/ee/pages/settings/platform/admin-api-keys/AdminApiKeys'));
const AdminApiKeys2 = lazy(() => import('@/ee/pages/settings/platform/admin-api-keys2/AdminApiKeys2'));
const AuditEvents = lazy(() => import('@/ee/pages/settings/platform/audit-events/AuditEvents'));
const AuditEvents2 = lazy(() => import('@/ee/pages/settings/platform/audit-events2/AuditEvents2'));
const Billing = lazy(() => import('@/ee/pages/settings/platform/billing/Billing'));
const IdentityProvidersPage = lazy(
    () => import('@/ee/pages/settings/platform/identity-providers/IdentityProvidersPage')
);
const IdentityProvidersPage2 = lazy(
    () => import('@/ee/pages/settings/platform/identity-providers2/IdentityProvidersPage2')
);
const RegisteredClients = lazy(() => import('@/ee/pages/settings/platform/registered-clients/RegisteredClients'));
const RegisteredClients2 = lazy(() => import('@/ee/pages/settings/platform/registered-clients2/RegisteredClients2'));
const AutomationConfigurations = lazy(
    () => import('@/ee/pages/embedded/automation-configurations/AutomationConfigurations')
);
const Automations = lazy(() => import('@/ee/pages/embedded/automations/Automations'));
const Automations2 = lazy(() => import('@/ee/pages/embedded/automations2/Automations2'));
const AutomationProjectCodeWorkflow = lazy(
    () => import('@/ee/pages/embedded/automation-project-code-workflow/AutomationProjectCodeWorkflow')
);
const Automation = lazy(() => import('@/ee/pages/embedded/automation/Automation'));
const ConnectedUsers = lazy(() => import('@/ee/pages/embedded/connected-users/ConnectedUsers'));
const AgentRuleComposer = lazy(() => import('@/ee/pages/settings/automation/ai/rules/AgentRuleComposer'));
const Agents = lazy(() => import('@/pages/settings/automation/agents/Agents'));
const AgentRules = lazy(() => import('@/ee/pages/settings/automation/ai/rules/AgentRules'));
const Components = lazy(() => import('@/ee/pages/settings/platform/components/Components'));
const ComponentsIndexRedirect = lazy(
    () => import('@/ee/pages/settings/platform/components/components/ComponentsIndexRedirect')
);
const ConnectedUsers2 = lazy(() => import('@/ee/pages/embedded/connected-users2/ConnectedUsers2'));
const CustomComponentComposer = lazy(
    () => import('@/ee/pages/settings/platform/custom-components/CustomComponentComposer')
);
const CustomComponentDetail = lazy(
    () => import('@/ee/pages/settings/platform/custom-components/CustomComponentDetail')
);
const EmbeddedConnections = lazy(() =>
    import('@/ee/pages/embedded/connections/Connections').then((module) => ({default: module.Connections}))
);
const EmbeddedConnections2 = lazy(() =>
    import('@/ee/pages/embedded/connections2/Connections2').then((module) => ({default: module.Connections2}))
);
const EmbeddedMcpServers = lazy(() => import('@/ee/pages/embedded/mcp-servers/McpServers'));
const EmbeddedMcpServers2 = lazy(() => import('@/ee/pages/embedded/mcp-servers2/McpServers2'));
const EmbeddedExternalInvocations = lazy(() =>
    import('@/ee/pages/embedded/external-invocations/EmbeddedExternalInvocations').then((module) => ({
        default: module.EmbeddedExternalInvocations,
    }))
);
const TriggerSubscriptions2 = lazy(() => import('@/ee/pages/embedded/trigger-subscriptions2/TriggerSubscriptions2'));
const EmbeddedTriggerSubscriptions = lazy(() =>
    import('@/ee/pages/embedded/trigger-subscriptions/TriggerSubscriptions').then((module) => ({
        default: module.TriggerSubscriptions,
    }))
);
const EmbeddedIntegrationWorkflowExecutions = lazy(() =>
    import('@/ee/pages/embedded/workflow-executions/WorkflowExecutions').then((module) => ({
        default: module.WorkflowExecutions,
    }))
);
const EmbeddedWorkflowExecutions2 = lazy(() => import('@/ee/pages/embedded/workflow-executions2/WorkflowExecutions2'));
const EmbeddedExternalInvocations2 = lazy(
    () => import('@/ee/pages/embedded/external-invocations2/EmbeddedExternalInvocations2')
);
const GitConfiguration = lazy(() => import('@/ee/pages/settings/platform/git-configuration/GitConfiguration'));
const IntegrationInstanceConfigurations = lazy(
    () => import('@/ee/pages/embedded/integration-instance-configurations/IntegrationInstanceConfigurations')
);
const IntegrationInstanceConfigurations2 = lazy(
    () => import('@/ee/pages/embedded/integration-instance-configurations2/IntegrationInstanceConfigurations2')
);
const Integration = lazy(() => import('@/ee/pages/embedded/integration/Integration'));
const Integrations = lazy(() => import('@/ee/pages/embedded/integrations/Integrations'));
const Integrations2 = lazy(() => import('@/ee/pages/embedded/integrations2/Integrations2'));
const SigningKeys = lazy(() => import('@/ee/pages/settings/embedded/signing-keys/SigningKeys'));
const SigningKeys2 = lazy(() => import('@/ee/pages/settings/embedded/signing-keys2/SigningKeys2'));
const TriggerEvents = lazy(() => import('@/ee/pages/settings/embedded/trigger-events/TriggerEvents'));
const TrustedLogins = lazy(() => import('@/ee/pages/settings/embedded/trusted-logins/TrustedLogins'));
const WorkspaceApiKeys = lazy(() => import('@/pages/settings/automation/workspace-api-keys/WorkspaceApiKeys'));
const WorkspaceApiKeys2 = lazy(() => import('@/pages/settings/automation/workspace-api-keys2/WorkspaceApiKeys2'));
const WorkspaceUsers = lazy(() => import('@/ee/pages/settings/automation/users/WorkspaceUsers'));
const GlobalCustomRoles = lazy(() => import('@/ee/pages/settings/platform/custom-roles/GlobalCustomRoles'));
const Workspaces = lazy(() => import('@/ee/pages/settings/automation/workspaces/Workspaces'));
const Workspaces2 = lazy(() => import('@/ee/pages/settings/automation/workspaces2/Workspaces2'));
const OrganizationConnections = lazy(
    () => import('@/pages/settings/platform/organization-connections/OrganizationConnections')
);
const UsersPage = lazy(() => import('@/pages/settings/platform/users/UsersPage'));
const UsersPage2 = lazy(() => import('@/pages/settings/platform/users2/UsersPage2'));

const getAccountRoutes = (path: string) => ({
    children: [
        {
            element: (
                <PrivateRoute>
                    <LazyLoadWrapper>
                        <AccountProfile />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            index: true,
        },
        {
            element: (
                <PrivateRoute>
                    <LazyLoadWrapper>
                        <Appearance />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'appearance',
        },
        {
            element: (
                <PrivateRoute>
                    <LazyLoadWrapper>
                        <Sessions />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'sessions',
        },
    ],
    element: (
        <Settings
            sidebarNavItems={[
                {
                    href: `${path}/account`,
                    title: 'Profile',
                },
                {
                    href: `${path}/account/appearance`,
                    title: 'Appearance',
                },
                {
                    href: `${path}/account/sessions`,
                    title: 'Active sessions',
                },
            ]}
            title="Your Account"
        />
    ),
    path: 'account',
});

// Current workspace settings routes
const currentWorkspaceSettingsRoutes = {
    children: [
        {
            // ADMIN *or* USER: a workspace admin need not be a tenant admin, and gating this on ROLE_ADMIN would
            // reinstate the very problem the page exists to solve. The page itself checks the
            // WORKSPACE_MEMBER_MANAGE scope for the current workspace.
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <WorkspaceUsers />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            // Not 'users': the tenant Users page already claims that path, and both route sets are spread into the
            // same children array under /automation/settings — so sharing it made this page shadow the tenant one,
            // and the sidebar's `href === 'users'` feature-flag filter hid this one behind a flag meant for that one.
            path: 'workspace-users',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <GitConfiguration />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'git-configuration',
        },
        {
            element: (
                <PrivateRoute>
                    <LazyLoadWrapper>
                        <WorkspaceApiKeys />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'workspace-api-keys',
        },
        {
            element: (
                <PrivateRoute>
                    <LazyLoadWrapper>
                        <WorkspaceApiKeys2 />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'workspace-api-keys2',
        },
        {
            children: [
                {
                    index: true,
                    loader: () => redirect(AI_HUB_MEMORIES_SETTINGS_PATH),
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <EEVersion>
                                <AiHubEnabled>
                                    <LazyLoadWrapper>
                                        <AiHubSettings tab="memories" />
                                    </LazyLoadWrapper>
                                </AiHubEnabled>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'memories',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <EEVersion>
                                <AiHubEnabled>
                                    <LazyLoadWrapper>
                                        <AiHubSettings tab="tool-approvals" />
                                    </LazyLoadWrapper>
                                </AiHubEnabled>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'tool-approvals',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <EEVersion>
                                <AiHubEnabled>
                                    <LazyLoadWrapper>
                                        <AiHubSettings tab="tools" />
                                    </LazyLoadWrapper>
                                </AiHubEnabled>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'tools',
                },
            ],
            path: 'ai/hub',
        },
        {
            children: [
                {
                    index: true,
                    loader: () => redirect(MEMORIES_SETTINGS_PATH),
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <LazyLoadWrapper>
                                <Agents tab="memories" />
                            </LazyLoadWrapper>
                        </PrivateRoute>
                    ),
                    path: 'memories',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <Agents tab="rules" />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'rules',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <AgentRuleComposer level="workspace" />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'rules/new',
                },
            ],
            path: 'ai/agents',
        },
        {
            element: <LegacyAgentsRedirect />,
            path: 'ai/memories',
        },
        {
            element: <LegacyAgentsRedirect />,
            path: 'ai/memories2',
        },
        {
            element: <LegacyAgentsRedirect />,
            path: 'ai/rules/*',
        },
    ],
};

const LegacyCustomComponentsRedirect = () => {
    const {hash, pathname, search} = useLocation();

    return <Navigate replace to={`${pathname.replace('/custom-components', '/components/custom')}${search}${hash}`} />;
};

const LegacyApiConnectorsRedirect = () => {
    const {hash, pathname, search} = useLocation();

    return (
        <Navigate replace to={`${pathname.replace('/api-connectors', '/components/api-connectors')}${search}${hash}`} />
    );
};

// Platform settings routes
const platformSettingsRoutes = {
    children: [
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <Billing />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'billing',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <UsersPage />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'users',
        },
        {
            // Tenant-global roles are assignable in every workspace, so managing them is a tenant-wide act.
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <GlobalCustomRoles />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'global-custom-roles',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <OrganizationConnections />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'connections',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <UsersPage2 />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'users2',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <AiProviders />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'ai-providers',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <WebSearchProviders />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'ai/web-search',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <AgentRules />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'ai/rules',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <AgentRuleComposer level="organization" />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'ai/rules/new',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <AiSkills />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'ai/skills',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <AiSkills2 />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'ai/skills2',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <AiSkills />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'ai/skills/new',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <AiSkills2 />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'ai/skills2/new',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                    <LazyLoadWrapper>
                        <AiSkills />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'ai/skills/:skillId',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                    <LazyLoadWrapper>
                        <McpServer />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'mcp-server',
        },
        {
            children: [
                {
                    element: (
                        <LazyLoadWrapper>
                            <ComponentsIndexRedirect />
                        </LazyLoadWrapper>
                    ),
                    index: true,
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <Components tab="custom" />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'custom',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <CustomComponentComposer />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'custom/new',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <CustomComponentDetail />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'custom/:id',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <Components tab="api-connectors" />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'api-connectors',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <Components tab="policies" />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'policies',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <Components tab="component-visibility" />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'component-visibility',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <ApiConnectorManualPage />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'api-connectors/new/manual',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <ApiConnectorImportPage />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'api-connectors/new/import',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                            <EEVersion>
                                <LazyLoadWrapper>
                                    <ApiConnectorAiPage />
                                </LazyLoadWrapper>
                            </EEVersion>
                        </PrivateRoute>
                    ),
                    path: 'api-connectors/new/ai',
                },
            ],
            path: 'components',
        },
        {
            element: <Navigate replace to={CUSTOM_COMPONENTS_SETTINGS_PATH} />,
            path: 'custom-components2',
        },
        {
            element: <LegacyCustomComponentsRedirect />,
            path: 'custom-components/*',
        },
        {
            element: <LegacyApiConnectorsRedirect />,
            path: 'api-connectors/*',
        },
        {
            element: <Navigate replace to={API_CONNECTORS_SETTINGS_PATH} />,
            path: 'api-connectors2',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <Notifications />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'notifications',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <LazyLoadWrapper>
                        <Notifications2 />
                    </LazyLoadWrapper>
                </PrivateRoute>
            ),
            path: 'notifications2',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <IdentityProvidersPage />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'identity-providers',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <IdentityProvidersPage2 />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'identity-providers2',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <RegisteredClients />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'registered-clients',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <RegisteredClients2 />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'registered-clients2',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <AdminApiKeys />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'admin-api-keys',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <AdminApiKeys2 />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'admin-api-keys2',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <AuditEvents />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'audit-events',
        },
        {
            element: (
                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                    <EEVersion>
                        <LazyLoadWrapper>
                            <AuditEvents2 />
                        </LazyLoadWrapper>
                    </EEVersion>
                </PrivateRoute>
            ),
            path: 'audit-events2',
        },
    ],
};

const organizationSettingsRedirectRoutes = ORGANIZATION_SETTINGS_PAGES.map((organizationSettingsPage) => ({
    element: <OrganizationSettingsRedirect />,
    path: `${organizationSettingsPage}/*`,
}));

export const loadEnvironments = async (queryClient: QueryClient) => {
    if (authenticationStore.getState().authenticated) {
        const environments = await queryClient.query({
            queryFn: () => new EnvironmentApi().getEnvironments(),
            queryKey: EnvironmentKeys,
        });

        environmentStore.getState().setEnvironments(environments);
    }
};

export const loadProjectWorkflowEditor = async (queryClient: QueryClient, projectId: number) =>
    redirectOutsideDevelopmentEnvironment('/automation/deployments') ??
    queryClient.query({
        queryFn: () => new ProjectApi().getProject({id: projectId}),
        queryKey: ProjectKeys.project(projectId),
        staleTime: 'static',
    });

const isAiHubFirstPage = async () => {
    if (!useAiHubSettingsStore.getState().firstPage) {
        return false;
    }

    try {
        await ensureApplicationInfoLoaded();
    } catch {
        return false;
    }

    const {ai, application} = applicationInfoStore.getState();

    return application?.edition === EditionType.EE && ai.hub.enabled;
};

export const redirectAutomationIndex = async (queryClient: QueryClient) => {
    const automationIndexRedirectPath = await loadAutomationIndexRedirect(queryClient);

    if (automationIndexRedirectPath !== AUTOMATION_GETTING_STARTED_ROUTE_PATH && (await isAiHubFirstPage())) {
        return redirect('ai-hub');
    }

    return redirect(automationIndexRedirectPath);
};

export const redirectWhenAssetFilesDisabled = async () => {
    await ensureApplicationInfoLoaded();

    const {assetFile} = applicationInfoStore.getState();

    if (!assetFile.enabled) {
        return redirect('/automation');
    }

    return null;
};

/**
 * The page's own loader runs in parallel and fails on the 404 of the disabled API. A redirect wins over that error, so
 * the error page is not shown.
 */
export const redirectWhenPlatformTypeDisabled = async (type: PlatformType, request: Request) => {
    await ensureApplicationInfoLoaded();

    const redirectPath = getDisabledPlatformTypeRedirectPath(type, new URL(request.url).pathname);

    return redirectPath === undefined ? null : redirect(redirectPath);
};

export const getRouter = (queryClient: QueryClient) =>
    createBrowserRouter([
        {
            element: <Login />,
            path: '/login',
        },
        {
            element: <Register />,
            path: '/register',
        },
        {
            element: <OAuth2Consent />,
            path: '/oauth2/consent',
        },
        {
            element: <OAuth2Redirect />,
            path: '/oauth2/redirect',
        },
        {
            element: <PasswordResetInit />,
            path: '/password-reset/init',
        },
        {
            element: (
                <AccessControl requiresFlow requiresKey>
                    <RegisterSuccess />
                </AccessControl>
            ),
            path: '/activate',
        },
        {
            element: (
                <AccessControl requiresKey>
                    <AcceptInvitation />
                </AccessControl>
            ),
            path: '/accept-invitation',
        },
        {
            element: (
                <AccessControl requiresKey>
                    <PasswordResetFinish />
                </AccessControl>
            ),
            path: '/password-reset/finish',
        },
        {
            element: (
                <AccessControl requiresFlow>
                    <PasswordResetEmailSent />
                </AccessControl>
            ),
            path: '/password-reset/email',
        },
        {
            element: (
                <AccessControl requiresFlow>
                    <VerifyEmail />
                </AccessControl>
            ),
            path: '/verify-email',
        },
        {
            element: <ResumeForm />,
            path: 'resume/:id',
        },
        {
            element: <TriggerForm />,
            path: 'form/:workflowExecutionId',
        },
        {
            element: <TriggerForm />,
            path: 'form/:environmentId/:workflowExecutionId',
        },
        {
            children: [
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <LazyLoadWrapper>
                                <ProjectTemplate sharedProject />
                            </LazyLoadWrapper>
                        </PrivateRoute>
                    ),
                    path: 'shared/projects/:id',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <LazyLoadWrapper>
                                <WorkflowTemplate sharedWorkflow />
                            </LazyLoadWrapper>
                        </PrivateRoute>
                    ),
                    path: 'shared/workflows/:id',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <PrebuiltTemplatesRoute>
                                <LazyLoadWrapper>
                                    <ProjectTemplate />
                                </LazyLoadWrapper>
                            </PrebuiltTemplatesRoute>
                        </PrivateRoute>
                    ),
                    path: 'template/projects/:id',
                },
                {
                    element: (
                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                            <PrebuiltTemplatesRoute>
                                <LazyLoadWrapper>
                                    <WorkflowTemplate />
                                </LazyLoadWrapper>
                            </PrebuiltTemplatesRoute>
                        </PrivateRoute>
                    ),
                    path: 'template/workflows/:id',
                },
            ],
            element: <ImportApp />,
            path: 'import',
        },
        {
            children: [
                {
                    element: (
                        <AccessControl requiresFlow>
                            <AccountErrorPage />
                        </AccessControl>
                    ),
                    path: '/account-error',
                },
                {
                    children: [
                        {
                            element: (
                                <LazyLoadWrapper>
                                    <Home />
                                </LazyLoadWrapper>
                            ),
                            index: true,
                        },
                        {
                            children: [
                                {
                                    children: [
                                        {
                                            index: true,
                                            loader: () => redirectAutomationIndex(queryClient),
                                        },
                                        getAccountRoutes('/automation'),
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <AutomationGettingStarted />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            loader: async () =>
                                                redirectOutsideDevelopmentEnvironment('/automation/deployments'),
                                            path: AUTOMATION_GETTING_STARTED_ROUTE_PATH,
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <Projects />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            loader: async () =>
                                                redirectOutsideDevelopmentEnvironment('/automation/deployments'),
                                            path: 'projects',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={<ProjectListSkeleton />}
                                                                sidebarSections={['Categories', 'Tags']}
                                                                title="Projects"
                                                            />
                                                        }
                                                    >
                                                        <Projects2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            loader: () =>
                                                redirectOutsideDevelopmentEnvironment(
                                                    '/automation/project-deployments2'
                                                ),
                                            path: 'projects2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <Project />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            loader: async ({params}) =>
                                                loadProjectWorkflowEditor(
                                                    queryClient,
                                                    Number.parseInt(params.projectId!)
                                                ),
                                            path: 'projects/:projectId/project-workflows/:projectWorkflowId',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper fallback={<ProjectAgentSkeleton />}>
                                                        <ProjectAgent />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'projects/:projectId/agents/:agentId',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <ProjectDataSync />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'projects/:projectId/data-syncs/:dataSyncId',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <AppDetail />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'projects/:projectId/apps/:appId',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <Portal />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'portal',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <PrebuiltTemplatesRoute>
                                                        <LazyLoadWrapper>
                                                            <ProjectTemplates />
                                                        </LazyLoadWrapper>
                                                    </PrebuiltTemplatesRoute>
                                                </PrivateRoute>
                                            ),
                                            path: 'projects/templates',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <PrebuiltTemplatesRoute>
                                                        <LazyLoadWrapper>
                                                            <ProjectTemplateDetail />
                                                        </LazyLoadWrapper>
                                                    </PrebuiltTemplatesRoute>
                                                </PrivateRoute>
                                            ),
                                            path: 'projects/templates/:id',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <PrebuiltTemplatesRoute>
                                                        <LazyLoadWrapper>
                                                            <WorkflowTemplates />
                                                        </LazyLoadWrapper>
                                                    </PrebuiltTemplatesRoute>
                                                </PrivateRoute>
                                            ),
                                            path: 'projects/:projectId/templates',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <PrebuiltTemplatesRoute>
                                                        <LazyLoadWrapper>
                                                            <WorkflowTemplate fromInternalFlow sharedWorkflow={false} />
                                                        </LazyLoadWrapper>
                                                    </PrebuiltTemplatesRoute>
                                                </PrivateRoute>
                                            ),
                                            path: 'projects/:projectId/templates/:id',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <DevelopmentProjectDeploymentsRedirect>
                                                        <LazyLoadWrapper>
                                                            <ProjectDeployments />
                                                        </LazyLoadWrapper>
                                                    </DevelopmentProjectDeploymentsRedirect>
                                                </PrivateRoute>
                                            ),
                                            path: 'deployments',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <DevelopmentProjectDeploymentsRedirect projectsPath="/automation/projects2">
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={<DeploymentListSkeleton />}
                                                                    sidebarSections={['Projects', 'Tags']}
                                                                    title="Deployments"
                                                                />
                                                            }
                                                        >
                                                            <ProjectDeployments2 />
                                                        </LazyLoadWrapper>
                                                    </DevelopmentProjectDeploymentsRedirect>
                                                </PrivateRoute>
                                            ),
                                            path: 'project-deployments2',
                                        },
                                        {
                                            children: [
                                                {
                                                    index: true,
                                                    loader: async () => {
                                                        return redirect('api-collections');
                                                    },
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute
                                                            hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}
                                                        >
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <ApiCollections />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'api-collections',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                            <EEVersion>
                                                                <LazyLoadWrapper
                                                                    fallback={
                                                                        <ListPageSkeleton
                                                                            list={
                                                                                <ServerListSkeleton
                                                                                    label="Loading API collections"
                                                                                    toolsLabel="Endpoints"
                                                                                />
                                                                            }
                                                                            sidebarSections={['Projects', 'Tags']}
                                                                            title="API Collections"
                                                                        />
                                                                    }
                                                                >
                                                                    <ApiCollections2 />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'api-collections2',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute
                                                            hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}
                                                        >
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <ApiClients />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'api-clients',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute
                                                            hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}
                                                        >
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <ApiClients2 />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'api-clients2',
                                                },
                                            ],
                                            path: 'api-platform',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <McpServers />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'mcp-servers',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={
                                                                    <ServerListSkeleton
                                                                        label="Loading MCP servers"
                                                                        toolsLabel="Tools"
                                                                    />
                                                                }
                                                                sidebarSections={['Components', 'Projects', 'Tags']}
                                                                title="MCP Servers"
                                                            />
                                                        }
                                                    >
                                                        <McpServers2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'mcp-servers2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <A2aServers />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'a2a-servers',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={
                                                                    <ServerListSkeleton
                                                                        label="Loading A2A servers"
                                                                        toolsLabel="Skills"
                                                                    />
                                                                }
                                                                sidebarSections={['Projects', 'Tags']}
                                                                title="A2A Servers"
                                                            />
                                                        }
                                                    >
                                                        <A2aServers2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'a2a-servers2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <AutomationExecutions />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'workflow-executions',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={
                                                                    <ExecutionListSkeleton
                                                                        contextLabel="Project"
                                                                        detailLabel="Source"
                                                                    />
                                                                }
                                                                sidebarFieldCount={6}
                                                                sidebarSections={[]}
                                                                title="Executions"
                                                            />
                                                        }
                                                    >
                                                        <AutomationExecutions2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'workflow-executions2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <AutomationExternalInvocations />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'external-invocations',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={<ExternalInvocationListSkeleton />}
                                                                    sidebarFieldCount={6}
                                                                    sidebarSections={[]}
                                                                    title="External Invocations"
                                                                />
                                                            }
                                                        >
                                                            <AutomationExternalInvocations2 />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'external-invocations2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <AutomationConnections />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'connections',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={<ConnectionListSkeleton />}
                                                                sidebarSections={['Components', 'Tags']}
                                                                title="Connections"
                                                            />
                                                        }
                                                    >
                                                        <AutomationConnections2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'connections2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <DataTables />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'datatables',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={<DataTableListSkeleton />}
                                                                sidebarSections={['Tags']}
                                                                title="Data Tables"
                                                            />
                                                        }
                                                    >
                                                        <DataTables2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'datatables2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <DataTable />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'datatables/:id',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <KnowledgeBases />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'knowledge-bases',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={<KnowledgeBaseListSkeleton />}
                                                                sidebarSections={['Tags']}
                                                                title="Knowledge Bases"
                                                            />
                                                        }
                                                    >
                                                        <KnowledgeBases2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'knowledge-bases2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <KnowledgeBase2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'knowledge-bases2/:id',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <KnowledgeBase />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'knowledge-bases/:id',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <AssetFiles />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            loader: redirectWhenAssetFilesDisabled,
                                            path: 'asset-files',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <AssetFiles />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            loader: redirectWhenAssetFilesDisabled,
                                            path: 'asset-files/:fileId',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={<AssetFileListSkeleton />}
                                                                sidebarSections={['Tags']}
                                                                title="Files"
                                                            />
                                                        }
                                                    >
                                                        <AssetFiles2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            loader: redirectWhenAssetFilesDisabled,
                                            path: 'asset-files2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={<AssetFileListSkeleton />}
                                                                sidebarSections={['Tags']}
                                                                title="Files"
                                                            />
                                                        }
                                                    >
                                                        <AssetFiles2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            loader: redirectWhenAssetFilesDisabled,
                                            path: 'asset-files2/:fileId',
                                        },
                                        {
                                            children: [
                                                {
                                                    element: (
                                                        <PrivateRoute
                                                            hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}
                                                        >
                                                            <LazyLoadWrapper>
                                                                <Chat />
                                                            </LazyLoadWrapper>
                                                        </PrivateRoute>
                                                    ),
                                                    path: ':workflowExecutionId',
                                                },
                                            ],
                                            element: (
                                                <LazyLoadWrapper>
                                                    <Chats />
                                                </LazyLoadWrapper>
                                            ),
                                            path: 'chats',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <AiHubEnabled>
                                                            <LazyLoadWrapper fallback={<AiHubPageSkeleton />}>
                                                                <AiHub />
                                                            </LazyLoadWrapper>
                                                        </AiHubEnabled>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'ai-hub',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <AiHubEnabled>
                                                            <LazyLoadWrapper fallback={<AiHubPageSkeleton />}>
                                                                <AiHub />
                                                            </LazyLoadWrapper>
                                                        </AiHubEnabled>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'ai-hub/chats/:chatId',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <ApprovalTasks />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'approval-tasks',
                                        },
                                        {
                                            loader: async () => redirect(AI_SKILLS_SETTINGS_PATH),
                                            path: 'ai',
                                        },
                                        {
                                            loader: async () => redirect(AI_SKILLS_SETTINGS_PATH),
                                            path: 'ai/skills',
                                        },
                                        {
                                            loader: async () => redirect(AI_SKILLS_SETTINGS_PATH),
                                            path: 'ai/skills/create',
                                        },
                                        {
                                            loader: async () => redirect(AI_SKILLS_SETTINGS_PATH),
                                            path: 'ai/skills/create/write',
                                        },
                                        {
                                            loader: async () => redirect(AI_SKILLS_SETTINGS_PATH),
                                            path: 'ai/skills/create/upload',
                                        },
                                        {
                                            loader: async () => redirect(AI_SKILL_COMPOSER_SETTINGS_PATH),
                                            path: 'ai/skills/create/ai',
                                        },
                                        {
                                            loader: async ({params}) =>
                                                redirect(`${AI_SKILLS_SETTINGS_PATH}/${params.skillId}`),
                                            path: 'ai/skills/:skillId',
                                        },
                                        {
                                            loader: () => redirect(MEMORIES_SETTINGS_PATH),
                                            path: 'ai/memories',
                                        },
                                        {
                                            children: [
                                                {
                                                    element: (
                                                        <SettingsIndexRedirect
                                                            fallbackHref="/automation/account"
                                                            sidebarNavItems={getSettingsNavItems(
                                                                PlatformType.AUTOMATION
                                                            )}
                                                            tenantAdminHref="workspaces"
                                                        />
                                                    ),
                                                    index: true,
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <Workspaces />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'workspaces',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <Workspaces2 />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'workspaces2',
                                                },
                                                ...currentWorkspaceSettingsRoutes.children,
                                                ...organizationSettingsRedirectRoutes,
                                            ],
                                            element: <SettingsLayout />,
                                            path: 'settings',
                                        },
                                    ],
                                    element: <AutomationEnvironmentAccessGuard />,
                                },
                            ],
                            element: <PlatformTypeRoute type={PlatformType.AUTOMATION} />,
                            errorElement: <ErrorPage />,
                            loader: ({request}) => redirectWhenPlatformTypeDisabled(PlatformType.AUTOMATION, request),
                            path: 'automation',
                        },
                        {
                            children: [
                                {
                                    children: [
                                        {
                                            element: (
                                                <EmbeddedIndexRedirect
                                                    fallbackHref="account"
                                                    tenantAdminHref="integrations"
                                                />
                                            ),
                                            index: true,
                                            loader: async () => {
                                                const redirectPath = await loadEmbeddedIndexRedirect(queryClient);

                                                return redirectPath === EMBEDDED_DEFAULT_ROUTE_PATH
                                                    ? null
                                                    : redirect(redirectPath);
                                            },
                                        },
                                        getAccountRoutes('/embedded'),
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <EmbeddedGettingStarted />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: EMBEDDED_GETTING_STARTED_ROUTE_PATH,
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <Integrations />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            loader: async () =>
                                                redirectOutsideDevelopmentEnvironment('/embedded/configurations'),
                                            path: 'integrations',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={<IntegrationListSkeleton />}
                                                                    sidebarSections={['Categories', 'Tags']}
                                                                    title="Integrations"
                                                                />
                                                            }
                                                        >
                                                            <Integrations2 />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            loader: () =>
                                                redirectOutsideDevelopmentEnvironment('/embedded/configurations2'),
                                            path: 'integrations2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper>
                                                        <EEVersion>
                                                            <Integration />
                                                        </EEVersion>
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            loader: async ({params}) => {
                                                const redirectResponse =
                                                    redirectOutsideDevelopmentEnvironment('/embedded/configurations');

                                                if (redirectResponse) {
                                                    return redirectResponse;
                                                }

                                                const [{IntegrationApi}, {IntegrationKeys}] = await Promise.all([
                                                    import('@/ee/shared/middleware/embedded/configuration'),
                                                    import('@/ee/shared/queries/embedded/integrations.queries'),
                                                ]);

                                                return queryClient.query({
                                                    queryFn: () =>
                                                        new IntegrationApi().getIntegration({
                                                            id: Number.parseInt(params.integrationId!),
                                                        }),
                                                    queryKey: IntegrationKeys.integration(
                                                        Number.parseInt(params.integrationId!)
                                                    ),
                                                    staleTime: 'static',
                                                });
                                            },
                                            path: 'integrations/:integrationId/integration-workflows/:integrationWorkflowId',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <DevelopmentIntegrationInstanceConfigurationsRedirect>
                                                            <LazyLoadWrapper>
                                                                <IntegrationInstanceConfigurations />
                                                            </LazyLoadWrapper>
                                                        </DevelopmentIntegrationInstanceConfigurationsRedirect>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'configurations',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <DevelopmentIntegrationInstanceConfigurationsRedirect>
                                                            <LazyLoadWrapper
                                                                fallback={
                                                                    <ListPageSkeleton
                                                                        list={<ConfigurationListSkeleton />}
                                                                        sidebarSections={['Integrations', 'Tags']}
                                                                        title="Configurations"
                                                                    />
                                                                }
                                                            >
                                                                <IntegrationInstanceConfigurations2 />
                                                            </LazyLoadWrapper>
                                                        </DevelopmentIntegrationInstanceConfigurationsRedirect>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'configurations2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <Automations />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            loader: async () =>
                                                redirectOutsideDevelopmentEnvironment(
                                                    '/embedded/automation-configurations'
                                                ),
                                            path: 'automations',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={
                                                                        <IntegrationListSkeleton label="Loading projects" />
                                                                    }
                                                                    sidebarSections={['Categories', 'Tags']}
                                                                    title="Automations"
                                                                />
                                                            }
                                                        >
                                                            <Automations2 />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            loader: () =>
                                                redirectOutsideDevelopmentEnvironment(
                                                    '/embedded/automation-configurations'
                                                ),
                                            path: 'automations2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <Automation />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            loader: async () =>
                                                redirectOutsideDevelopmentEnvironment(
                                                    '/embedded/automation-configurations'
                                                ),
                                            path: 'automations/:workflowUuid/editor',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <DevelopmentAutomationConfigurationsRedirect>
                                                            <LazyLoadWrapper>
                                                                <AutomationConfigurations />
                                                            </LazyLoadWrapper>
                                                        </DevelopmentAutomationConfigurationsRedirect>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'automation-configurations',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <AutomationProjectCodeWorkflow />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'automations/projects/:automationProjectId/code',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <ConnectedUsers />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'connected-users',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={<ConnectedUserListSkeleton />}
                                                                    sidebarSections={['Connections', 'Integrations']}
                                                                    title="Connected Users"
                                                                />
                                                            }
                                                        >
                                                            <ConnectedUsers2 />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'connected-users2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <EmbeddedTriggerSubscriptions />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'trigger-subscriptions',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={<TriggerSubscriptionListSkeleton />}
                                                                    sidebarSections={[
                                                                        'Connected User',
                                                                        'Status',
                                                                        'Components',
                                                                    ]}
                                                                    title="Trigger Subscriptions"
                                                                />
                                                            }
                                                        >
                                                            <TriggerSubscriptions2 />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'trigger-subscriptions2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <AppEvents />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'app-events',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={<AppEventListSkeleton />}
                                                                    sidebarSections={[]}
                                                                    title="App Events"
                                                                />
                                                            }
                                                        >
                                                            <AppEvents2 />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'app-events2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <EmbeddedIntegrationWorkflowExecutions />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'workflow-executions',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <LazyLoadWrapper
                                                        fallback={
                                                            <ListPageSkeleton
                                                                list={
                                                                    <ExecutionListSkeleton
                                                                        contextLabel="Source"
                                                                        detailLabel="Connected user"
                                                                    />
                                                                }
                                                                sidebarFieldCount={6}
                                                                sidebarSections={[]}
                                                                title="Executions"
                                                            />
                                                        }
                                                    >
                                                        <EmbeddedWorkflowExecutions2 />
                                                    </LazyLoadWrapper>
                                                </PrivateRoute>
                                            ),
                                            path: 'workflow-executions2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <EmbeddedExternalInvocations />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'external-invocations',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={
                                                                        <ExternalInvocationListSkeleton
                                                                            showConnectedUser
                                                                        />
                                                                    }
                                                                    sidebarFieldCount={6}
                                                                    sidebarSections={[]}
                                                                    title="External Invocations"
                                                                />
                                                            }
                                                        >
                                                            <EmbeddedExternalInvocations2 />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'external-invocations2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <EmbeddedConnections />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'connections',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={<ConnectionListSkeleton />}
                                                                    sidebarSections={[
                                                                        'Connected Users',
                                                                        'Components',
                                                                        'Tags',
                                                                    ]}
                                                                    title="Connections"
                                                                />
                                                            }
                                                        >
                                                            <EmbeddedConnections2 />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'connections2',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper>
                                                            <EmbeddedMcpServers />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'mcp-servers',
                                        },
                                        {
                                            element: (
                                                <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}>
                                                    <EEVersion>
                                                        <LazyLoadWrapper
                                                            fallback={
                                                                <ListPageSkeleton
                                                                    list={
                                                                        <ServerListSkeleton
                                                                            label="Loading MCP servers"
                                                                            toolsLabel="Tools"
                                                                        />
                                                                    }
                                                                    sidebarSections={[
                                                                        'Components',
                                                                        'Integrations',
                                                                        'Tags',
                                                                    ]}
                                                                    title="MCP Servers"
                                                                />
                                                            }
                                                        >
                                                            <EmbeddedMcpServers2 />
                                                        </LazyLoadWrapper>
                                                    </EEVersion>
                                                </PrivateRoute>
                                            ),
                                            path: 'mcp-servers2',
                                        },
                                        {
                                            children: [
                                                {
                                                    element: (
                                                        <SettingsIndexRedirect
                                                            fallbackHref="/embedded/account"
                                                            sidebarNavItems={getSettingsNavItems(PlatformType.EMBEDDED)}
                                                            tenantAdminHref="signing-keys"
                                                        />
                                                    ),
                                                    index: true,
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute
                                                            hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}
                                                        >
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <EmbeddedMembers />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'members',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute
                                                            hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}
                                                        >
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <SigningKeys />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'signing-keys',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute
                                                            hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}
                                                        >
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <SigningKeys2 />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'signing-keys2',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <TrustedLogins />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'trusted-logins',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute
                                                            hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}
                                                        >
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <EmbeddedApiKeys />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'api-keys',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute
                                                            hasAnyAuthorities={[AUTHORITIES.ADMIN, AUTHORITIES.USER]}
                                                        >
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <EmbeddedApiKeys2 />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'api-keys2',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <TriggerEvents />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'trigger-events',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <EmbeddedMemories />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'ai/memories',
                                                },
                                                {
                                                    element: (
                                                        <PrivateRoute hasAnyAuthorities={[AUTHORITIES.ADMIN]}>
                                                            <EEVersion>
                                                                <LazyLoadWrapper>
                                                                    <EmbeddedMemories2 />
                                                                </LazyLoadWrapper>
                                                            </EEVersion>
                                                        </PrivateRoute>
                                                    ),
                                                    path: 'ai/memories2',
                                                },
                                                ...organizationSettingsRedirectRoutes,
                                            ],
                                            element: <SettingsLayout />,
                                            path: 'settings',
                                        },
                                    ],
                                    element: <EmbeddedEnvironmentAccessGuard />,
                                },
                            ],
                            element: <PlatformTypeRoute type={PlatformType.EMBEDDED} />,
                            errorElement: <ErrorPage />,
                            loader: ({request}) => redirectWhenPlatformTypeDisabled(PlatformType.EMBEDDED, request),
                            path: 'embedded',
                        },
                        {
                            children: [
                                {
                                    index: true,
                                    loader: () => redirect(`${ORGANIZATION_SETTINGS_PATH}/users`),
                                },
                                ...platformSettingsRoutes.children,
                            ],
                            element: <SettingsLayout />,
                            errorElement: <ErrorPage />,
                            path: 'settings',
                        },
                    ],
                    path: '/',
                },
            ],
            element: (
                <Suspense fallback={null}>
                    <App />
                </Suspense>
            ),
            errorElement: <ErrorPage />,
            loader: async () => {
                await loadEnvironments(queryClient);
            },
            path: '/',
        },
        {
            element: <PageNotFound />,
            path: '*',
        },
    ]);
