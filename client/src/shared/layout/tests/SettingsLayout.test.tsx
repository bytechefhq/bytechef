import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {render, screen} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import SettingsLayout from '../SettingsLayout';

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: () => true,
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => true,
}));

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
            ai: {hub: {enabled: false}},
            application: {edition: 'EE'},
            billing: {enabled: false},
        }),
}));

const hoisted = vi.hoisted(() => ({enabledFlags: [] as string[]}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => (flag: string) => hoisted.enabledFlags.includes(flag),
}));

const renderAt = (pathname: string) =>
    render(
        <MemoryRouter initialEntries={[pathname]}>
            <SettingsLayout />
        </MemoryRouter>
    );

describe('SettingsLayout', () => {
    beforeEach(() => {
        usePlatformTypeStore.setState({currentType: undefined});

        hoisted.enabledFlags = [];
    });

    it('shows the Embedded menu on an Organization page after coming from Embedded', () => {
        usePlatformTypeStore.setState({currentType: PlatformType.EMBEDDED});

        renderAt('/settings/users');

        expect(screen.getByText('Signing Keys')).toBeInTheDocument();
        expect(screen.queryByText('Current Workspace')).not.toBeInTheDocument();
    });

    it('shows the Automation menu on an Organization page when no mode is remembered', () => {
        renderAt('/settings/users');

        expect(screen.getByText('Current Workspace')).toBeInTheDocument();
    });

    it('shows the Automation menu under Automation settings whatever mode is remembered', () => {
        usePlatformTypeStore.setState({currentType: PlatformType.EMBEDDED});

        renderAt('/automation/settings/workspace-api-keys');

        expect(screen.getByText('Current Workspace')).toBeInTheDocument();
        expect(screen.queryByText('Signing Keys')).not.toBeInTheDocument();
    });

    it('links the redesigned settings lists while the redesigned lists are on', () => {
        hoisted.enabledFlags = ['ff-7980'];

        renderAt('/settings/users');

        expect(screen.getByRole('link', {name: 'Admin API Keys'})).toHaveAttribute('href', '/settings/admin-api-keys2');
        expect(screen.getByRole('link', {name: 'API Keys'})).toHaveAttribute(
            'href',
            '/automation/settings/workspace-api-keys2'
        );
    });

    it('links the old settings lists while the redesigned lists are off', () => {
        renderAt('/settings/users');

        expect(screen.getByRole('link', {name: 'Admin API Keys'})).toHaveAttribute('href', '/settings/admin-api-keys');
    });
});
