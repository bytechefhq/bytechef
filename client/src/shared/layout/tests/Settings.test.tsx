import {render, screen, userEvent} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import Settings, {SettingsNavItemI} from '../Settings';

const hoisted = vi.hoisted(() => ({
    aiHubEnabled: false,
    edition: 'EE' as 'CE' | 'EE',
    enabledFeatureFlags: [] as string[],
    tenantAdmin: true,
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => hoisted.tenantAdmin}));

vi.mock('@/shared/layout/Header', () => ({
    default: () => null,
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({leftSidebarBody}: {leftSidebarBody: ReactNode}) => <div>{leftSidebarBody}</div>,
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    EditionType: {CE: 'CE', EE: 'EE'},
    useApplicationInfoStore: (selector: (state: unknown) => unknown) =>
        selector({
            ai: {hub: {enabled: hoisted.aiHubEnabled}},
            application: {edition: hoisted.edition},
            billing: {enabled: false},
        }),
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => (featureFlag: string) => hoisted.enabledFeatureFlags.includes(featureFlag),
}));

const renderSettings = (sidebarNavItems: SettingsNavItemI[], pathname = '/') =>
    render(
        <MemoryRouter initialEntries={[pathname]}>
            <Settings sidebarNavItems={sidebarNavItems} />
        </MemoryRouter>
    );

const aiNavGroup: SettingsNavItemI = {
    items: [
        {href: 'ai-providers', title: 'Providers'},
        {href: 'ai/skills', title: 'Skills'},
    ],
    title: 'AI',
};

describe('Settings', () => {
    beforeEach(() => {
        hoisted.aiHubEnabled = false;
        hoisted.edition = 'EE';
        hoisted.enabledFeatureFlags = [];
        hoisted.tenantAdmin = true;
    });

    it('hides a section heading when every item below it is hidden by a feature flag', () => {
        renderSettings([
            {href: '/automation/settings/workspaces', title: 'Workspaces'},
            {title: 'Current Workspace'},
            {href: 'identity-providers', title: 'Identity Providers'},
            {title: 'Organization'},
            {href: 'users', title: 'Users'},
        ]);

        expect(screen.queryByText('Current Workspace')).not.toBeInTheDocument();
        expect(screen.getByText('Organization')).toBeInTheDocument();
        expect(screen.getByText('Users')).toBeInTheDocument();
    });

    it('shows the badge of a nav item next to its title', () => {
        renderSettings([
            {title: 'Organization'},
            {badge: 'Beta', href: 'notifications', title: 'Notifications'},
            {href: 'users', title: 'Users'},
        ]);

        expect(screen.getByRole('link', {name: 'Notifications Beta'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Users'})).toBeInTheDocument();
    });

    it('shows the workspace API Keys and Git Configuration pages without any feature flag', () => {
        renderSettings([
            {title: 'Current Workspace'},
            {href: 'git-configuration', title: 'Git Configuration'},
            {href: 'workspace-api-keys', title: 'API Keys'},
        ]);

        expect(screen.getByText('Current Workspace')).toBeInTheDocument();
        expect(screen.getByText('API Keys')).toBeInTheDocument();
        expect(screen.getByText('Git Configuration')).toBeInTheDocument();
    });

    it('keeps a section heading when an item below it is visible', () => {
        hoisted.enabledFeatureFlags = ['ff-1040'];

        renderSettings([
            {title: 'Current Workspace'},
            {href: 'identity-providers', title: 'Identity Providers'},
            {title: 'Organization'},
            {href: 'users', title: 'Users'},
        ]);

        expect(screen.getByText('Current Workspace')).toBeInTheDocument();
        expect(screen.getByText('Identity Providers')).toBeInTheDocument();
    });

    it('hides a trailing section heading that has no items at all', () => {
        renderSettings([{href: 'users', title: 'Users'}, {title: 'Organization'}]);

        expect(screen.queryByText('Organization')).not.toBeInTheDocument();
        expect(screen.getByText('Users')).toBeInTheDocument();
    });

    it('opens the nav group holding the current route', () => {
        renderSettings([{title: 'Organization'}, aiNavGroup], '/settings/ai/skills');

        expect(screen.getByRole('link', {name: 'Providers'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Skills'})).toBeInTheDocument();
    });

    it('keeps a nav group closed while the current route sits outside it', () => {
        renderSettings([{title: 'Organization'}, aiNavGroup], '/settings/users');

        expect(screen.getByRole('button', {name: 'AI'})).toBeInTheDocument();
        expect(screen.queryByRole('link', {name: 'Providers'})).not.toBeInTheDocument();
    });

    it('opens a closed nav group when its parent row is clicked', async () => {
        renderSettings([{title: 'Organization'}, aiNavGroup], '/settings/users');

        await userEvent.click(screen.getByRole('button', {name: 'AI'}));

        expect(screen.getByRole('link', {name: 'Providers'})).toBeInTheDocument();
    });

    it('marks a collapsed nav group as current so closing it does not lose the you-are-here mark', async () => {
        renderSettings([{title: 'Organization'}, aiNavGroup], '/settings/ai/skills');

        const groupRow = screen.getByRole('button', {name: 'AI'});

        expect(groupRow).not.toHaveClass('bg-accent');

        await userEvent.click(groupRow);

        expect(groupRow).toHaveClass('bg-accent');
    });

    it('drops a nav group whose every entry is hidden by a feature flag', () => {
        renderSettings([
            {title: 'Organization'},
            {href: 'users', title: 'Users'},
            {items: [{href: 'identity-providers', title: 'Identity Providers'}], title: 'AI'},
        ]);

        expect(screen.queryByText('AI')).not.toBeInTheDocument();
        expect(screen.queryByText('Identity Providers')).not.toBeInTheDocument();
        expect(screen.getByText('Users')).toBeInTheDocument();
    });

    it('hides a feature-flagged page behind an absolute Organization link while its flag is off', () => {
        renderSettings([
            {href: '/settings/users', title: 'Users'},
            {href: '/settings/identity-providers', title: 'Identity Providers'},
        ]);

        expect(screen.queryByText('Identity Providers')).not.toBeInTheDocument();
    });

    it('shows a feature-flagged page behind an absolute Organization link once its flag is on', () => {
        hoisted.enabledFeatureFlags = ['ff-1040'];

        renderSettings([
            {href: '/settings/users', title: 'Users'},
            {href: '/settings/identity-providers', title: 'Identity Providers'},
        ]);

        expect(screen.getByText('Identity Providers')).toBeInTheDocument();
    });

    it('keeps the feature flag of a page when its link points at the redesigned page', () => {
        renderSettings([
            {href: '/settings/users2', title: 'Users'},
            {href: '/settings/identity-providers2', title: 'Identity Providers'},
        ]);

        expect(screen.queryByText('Identity Providers')).not.toBeInTheDocument();
    });

    it('shows Components and Admin API Keys with no feature flag on', () => {
        renderSettings([
            {href: '/settings/components', title: 'Components'},
            {href: '/settings/admin-api-keys', title: 'Admin API Keys'},
        ]);

        expect(screen.getByText('Components')).toBeInTheDocument();
        expect(screen.getByText('Admin API Keys')).toBeInTheDocument();
    });

    it('does not mark the workspace API Keys page current on the Organization Admin API Keys page', () => {
        renderSettings(
            [
                {href: '/automation/settings/workspace-api-keys', title: 'API Keys'},
                {href: '/settings/admin-api-keys', title: 'Admin API Keys'},
            ],
            '/settings/admin-api-keys'
        );

        expect(screen.getByRole('link', {name: 'API Keys'})).not.toHaveAttribute('aria-current');
        expect(screen.getByRole('link', {name: 'Admin API Keys'})).toHaveAttribute('aria-current', 'page');
    });

    describe('AI Hub settings entry', () => {
        const workspaceAiNavGroup: SettingsNavItemI = {
            items: [
                {href: '/automation/settings/ai/memories', title: 'Memories'},
                {href: '/automation/settings/ai/hub', title: 'Hub'},
            ],
            title: 'AI',
        };

        it('shows the entry in the AI group on the EE edition with the AI Hub enabled', () => {
            hoisted.aiHubEnabled = true;

            renderSettings([{title: 'Current Workspace'}, workspaceAiNavGroup], '/automation/settings/ai/hub');

            expect(screen.getByRole('link', {name: 'Memories'})).toBeInTheDocument();
            expect(screen.getByRole('link', {name: 'Hub'})).toBeInTheDocument();
        });

        it('hides only the entry and keeps the AI group when the AI Hub is disabled', () => {
            renderSettings([{title: 'Current Workspace'}, workspaceAiNavGroup], '/automation/settings/ai/memories');

            expect(screen.getByRole('link', {name: 'Memories'})).toBeInTheDocument();
            expect(screen.queryByText('Hub')).not.toBeInTheDocument();
        });

        it('hides only the entry on the CE edition even when the AI Hub is enabled', () => {
            hoisted.aiHubEnabled = true;
            hoisted.edition = 'CE';

            renderSettings([{title: 'Current Workspace'}, workspaceAiNavGroup], '/automation/settings/ai/memories');

            expect(screen.getByRole('link', {name: 'Memories'})).toBeInTheDocument();
            expect(screen.queryByText('Hub')).not.toBeInTheDocument();
        });
    });

    it.each([
        ['EE' as const, true, true],
        ['EE' as const, false, false],
        ['CE' as const, true, false],
    ])('on edition %s with an administrator %s shows Agent Rules: %s', (edition, tenantAdmin, visible) => {
        hoisted.edition = edition;
        hoisted.tenantAdmin = tenantAdmin;

        renderSettings([
            {href: '/automation/settings/ai/rules', title: 'Agent Rules'},
            {href: '/settings/ai/rules', title: 'Agent Rules'},
        ]);

        expect(screen.queryAllByRole('link', {name: 'Agent Rules'})).toHaveLength(visible ? 2 : 0);
    });

    it.each([
        ['EE' as const, true, true],
        ['EE' as const, false, false],
        ['CE' as const, true, true],
        ['CE' as const, false, false],
    ])('on edition %s with an administrator %s shows the organization Agents: %s', (edition, tenantAdmin, visible) => {
        hoisted.edition = edition;
        hoisted.tenantAdmin = tenantAdmin;

        renderSettings([
            {href: '/automation/settings/ai/agents', title: 'Workspace Agents'},
            {href: '/settings/ai/agents', title: 'Organization Agents'},
        ]);

        expect(screen.getByRole('link', {name: 'Workspace Agents'})).toBeInTheDocument();
        expect(screen.queryAllByRole('link', {name: 'Organization Agents'})).toHaveLength(visible ? 1 : 0);
    });

    it.each([
        ['EE' as const, true, true],
        ['EE' as const, false, false],
        ['CE' as const, true, false],
    ])('on edition %s with an administrator %s shows the Embedded pages: %s', (edition, tenantAdmin, visible) => {
        hoisted.edition = edition;
        hoisted.tenantAdmin = tenantAdmin;

        renderSettings(
            [
                {href: '/embedded/settings/signing-keys', title: 'Signing Keys'},
                {href: '/embedded/settings/api-keys2', title: 'API Keys'},
                {href: '/embedded/settings/trigger-events', title: 'Trigger Events'},
                {items: [{href: '/embedded/settings/ai/memories', title: 'Memories'}], title: 'AI'},
                {href: '/embedded/settings/trusted-logins', title: 'Trusted Logins'},
                {title: 'Organization'},
                {href: '/settings/users', title: 'Users'},
            ],
            '/embedded/settings/ai/memories'
        );

        const embeddedTitles = ['Signing Keys', 'API Keys', 'Trigger Events', 'Memories', 'Trusted Logins'];

        const linkTitles = screen.getAllByRole('link').map((link) => link.textContent);

        expect(linkTitles).toEqual(visible ? [...embeddedTitles, 'Users'] : ['Users']);
        expect(screen.queryAllByRole('button', {name: 'AI'})).toHaveLength(visible ? 1 : 0);
    });

    it('keeps the workspace Memories page visible without the Enterprise Edition or an administrator', () => {
        hoisted.edition = 'CE';
        hoisted.tenantAdmin = false;

        renderSettings([{href: '/automation/settings/ai/memories', title: 'Memories'}]);

        expect(screen.getByRole('link', {name: 'Memories'})).toBeInTheDocument();
    });

    it('shows the badge of an entry inside a group', () => {
        renderSettings(
            [{items: [{badge: 'Beta', href: '/settings/ai/rules', title: 'Agent Rules'}], title: 'AI'}],
            '/settings/ai/rules'
        );

        expect(screen.getByRole('link', {name: 'Agent Rules Beta'})).toBeInTheDocument();
    });

    it('shows the badge of a group next to its title', () => {
        renderSettings(
            [{badge: 'Beta', items: [{href: '/settings/ai/skills', title: 'Skills'}], title: 'AI'}],
            '/settings/ai/skills'
        );

        expect(screen.getByRole('button', {name: 'AI Beta'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Skills'})).toBeInTheDocument();
    });

    it('marks only the Agent Rules entry of the open level as current', () => {
        renderSettings(
            [
                {items: [{href: '/automation/settings/ai/rules', title: 'Workspace Rules'}], title: 'Current AI'},
                {items: [{href: '/settings/ai/rules', title: 'Organization Rules'}], title: 'AI'},
            ],
            '/automation/settings/ai/rules'
        );

        expect(screen.getByRole('link', {name: 'Workspace Rules'})).toHaveAttribute('aria-current', 'page');
        expect(screen.queryByRole('link', {name: 'Organization Rules'})).not.toBeInTheDocument();
    });

    it('names the browser tab after the current settings page', () => {
        renderSettings([aiNavGroup], '/settings/ai/skills/1056');

        expect(document.title).toBe('Skills');
    });

    it('names the browser tab after an absolute settings link', () => {
        renderSettings(
            [
                {href: '/automation/settings/workspaces', title: 'Workspaces'},
                {href: 'workspace-api-keys', title: 'API Keys'},
            ],
            '/automation/settings/workspaces'
        );

        expect(document.title).toBe('Workspaces');
    });

    it('does not take a link whose name only ends another page name', () => {
        renderSettings(
            [
                {href: 'keys', title: 'Keys'},
                {href: 'signing-keys', title: 'Signing Keys'},
            ],
            '/embedded/settings/signing-keys'
        );

        expect(document.title).toBe('Signing Keys');
    });

    it('shows the Appearance page without a feature flag', () => {
        renderSettings([{href: '/automation/account/appearance', title: 'Appearance'}]);

        expect(screen.getByText('Appearance')).toBeInTheDocument();
    });

    it('shows the Management MCP Server page without a feature flag', () => {
        renderSettings([{href: '/settings/mcp-server', title: 'MCP Server'}]);

        expect(screen.getByRole('link', {name: 'MCP Server'})).toHaveAttribute('href', '/settings/mcp-server');
    });

    it('marks only the most specific link as current when another link is its prefix', () => {
        renderSettings(
            [
                {href: '/automation/account', title: 'Profile'},
                {href: '/automation/account/sessions', title: 'Active sessions'},
            ],
            '/automation/account/sessions'
        );

        expect(screen.getByText('Active sessions').closest('a')).toHaveAttribute('aria-current', 'page');
        expect(screen.getByText('Profile').closest('a')).not.toHaveAttribute('aria-current');
    });
});
