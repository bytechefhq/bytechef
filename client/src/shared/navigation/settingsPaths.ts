export const ORGANIZATION_SETTINGS_PATH = '/settings';

export const ORGANIZATION_SETTINGS_PAGES: readonly string[] = [
    'users',
    'billing',
    'ai-providers',
    'ai/skills',
    'ai/web-search',
    'mcp-server',
    'components',
    'custom-components',
    'api-connectors',
    'notifications',
    'identity-providers',
    'registered-clients',
    'admin-api-keys',
    'audit-events',
];

export const ORGANIZATION_AGENTS_SETTINGS_PATH = `${ORGANIZATION_SETTINGS_PATH}/ai/agents`;

export const AGENT_RULES_SETTINGS_PATH = `${ORGANIZATION_AGENTS_SETTINGS_PATH}/rules`;

export const ORGANIZATION_BUILDING_RULES_SETTINGS_PATH = `${ORGANIZATION_AGENTS_SETTINGS_PATH}/building-rules`;

export const PERSONAL_BUILDING_RULES_SETTINGS_PATH = '/automation/account/building-rules';

export const AI_PROVIDERS_SETTINGS_PATH = `${ORGANIZATION_SETTINGS_PATH}/ai-providers`;

export const AI_SKILLS_SETTINGS_PATH = `${ORGANIZATION_SETTINGS_PATH}/ai/skills`;

export const AI_SKILL_COMPOSER_SETTINGS_PATH = `${AI_SKILLS_SETTINGS_PATH}/new`;

export const API_CONNECTORS_SETTINGS_PATH = `${ORGANIZATION_SETTINGS_PATH}/components/api-connectors`;

export const BILLING_SETTINGS_PATH = `${ORGANIZATION_SETTINGS_PATH}/billing`;

export const CUSTOM_COMPONENTS_SETTINGS_PATH = `${ORGANIZATION_SETTINGS_PATH}/components/custom`;

export const CUSTOM_COMPONENT_COMPOSER_SETTINGS_PATH = `${CUSTOM_COMPONENTS_SETTINGS_PATH}/new`;

export const EMBEDDED_MEMORIES_SETTINGS_PATH = '/embedded/settings/ai/memories';

export const WEB_SEARCH_SETTINGS_PATH = `${ORGANIZATION_SETTINGS_PATH}/ai/web-search`;

export const AGENTS_SETTINGS_PATH = '/automation/settings/ai/agents';

export const WORKSPACE_AGENT_RULES_SETTINGS_PATH = `${AGENTS_SETTINGS_PATH}/rules`;

export const BUILDING_RULES_SETTINGS_PATH = `${AGENTS_SETTINGS_PATH}/building-rules`;

export const MEMORIES_SETTINGS_PATH = `${AGENTS_SETTINGS_PATH}/memories`;

export const AI_HUB_SETTINGS_PATH = '/automation/settings/ai/hub';

export const AI_HUB_MEMORIES_SETTINGS_PATH = `${AI_HUB_SETTINGS_PATH}/memories`;

export const AI_HUB_TOOLS_SETTINGS_PATH = `${AI_HUB_SETTINGS_PATH}/tools`;

export const AI_HUB_TOOL_APPROVALS_SETTINGS_PATH = `${AI_HUB_SETTINGS_PATH}/tool-approvals`;

export const REDESIGNED_SETTINGS_HREFS: Record<string, string> = {
    '/automation/settings/workspace-api-keys': '/automation/settings/workspace-api-keys2',
    '/automation/settings/workspaces': '/automation/settings/workspaces2',
    '/embedded/settings/ai/memories': '/embedded/settings/ai/memories2',
    '/embedded/settings/api-keys': '/embedded/settings/api-keys2',
    '/embedded/settings/signing-keys': '/embedded/settings/signing-keys2',
    [`${ORGANIZATION_SETTINGS_PATH}/admin-api-keys`]: `${ORGANIZATION_SETTINGS_PATH}/admin-api-keys2`,
    [`${ORGANIZATION_SETTINGS_PATH}/ai/skills`]: `${ORGANIZATION_SETTINGS_PATH}/ai/skills2`,
    [`${ORGANIZATION_SETTINGS_PATH}/ai/skills/new`]: `${ORGANIZATION_SETTINGS_PATH}/ai/skills2/new`,
    [`${ORGANIZATION_SETTINGS_PATH}/audit-events`]: `${ORGANIZATION_SETTINGS_PATH}/audit-events2`,
    [`${ORGANIZATION_SETTINGS_PATH}/identity-providers`]: `${ORGANIZATION_SETTINGS_PATH}/identity-providers2`,
    [`${ORGANIZATION_SETTINGS_PATH}/notifications`]: `${ORGANIZATION_SETTINGS_PATH}/notifications2`,
    [`${ORGANIZATION_SETTINGS_PATH}/registered-clients`]: `${ORGANIZATION_SETTINGS_PATH}/registered-clients2`,
    [`${ORGANIZATION_SETTINGS_PATH}/users`]: `${ORGANIZATION_SETTINGS_PATH}/users2`,
};

export const toRedesignedSettingsPath = (path: string): string => REDESIGNED_SETTINGS_HREFS[path] ?? path;

const ORIGINAL_SETTINGS_HREFS: Record<string, string> = Object.fromEntries(
    Object.entries(REDESIGNED_SETTINGS_HREFS).map(([originalHref, redesignedHref]) => [redesignedHref, originalHref])
);

export const toOriginalSettingsPath = (path: string): string => ORIGINAL_SETTINGS_HREFS[path] ?? path;

const SECTION_SETTINGS_PATH_PATTERN = /^\/(automation|embedded)\/settings\/(.+)$/;

export function getOrganizationSettingsRedirectPath(pathname: string, search: string, hash = ''): string | undefined {
    const match = SECTION_SETTINGS_PATH_PATTERN.exec(pathname);

    if (!match) {
        return undefined;
    }

    const settingsPagePath = match[2];

    const organizationPage = ORGANIZATION_SETTINGS_PAGES.find(
        (page) => settingsPagePath === page || settingsPagePath.startsWith(`${page}/`)
    );

    if (!organizationPage) {
        return undefined;
    }

    return `${ORGANIZATION_SETTINGS_PATH}/${settingsPagePath}${search}${hash}`;
}
