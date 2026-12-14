import {render, resetAll, screen} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, describe, expect, it, vi} from 'vitest';

import Components, {type ComponentsTabType} from '../Components';

const hoisted = vi.hoisted(() => ({tenantAdmin: false}));

vi.mock('@/ee/pages/settings/platform/components/components/AgentRulesTab', () => ({
    default: () => <div data-testid="agent-rules" />,
}));

vi.mock('@/ee/pages/settings/platform/component-policies/components/ComponentVisibilityTab', () => ({
    default: () => <div data-testid="component-visibility" />,
}));

vi.mock('@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointDetailPanel', () => ({
    default: () => null,
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => hoisted.tenantAdmin}));

const renderComponents = (tab: ComponentsTabType, tenantAdmin: boolean) => {
    hoisted.tenantAdmin = tenantAdmin;

    return render(
        <MemoryRouter>
            <Components tab={tab} />
        </MemoryRouter>
    );
};

afterEach(() => {
    resetAll();
});

describe('Components agent rules tab', () => {
    it('shows the rules to an administrator without the New Component menu', () => {
        renderComponents('agent-rules', true);

        expect(screen.getByRole('tab', {name: 'Agent Rules'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByTestId('agent-rules')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /New Component/})).not.toBeInTheDocument();
    });

    it('hides the tab from a user who is not an administrator', () => {
        renderComponents('component-visibility', false);

        expect(screen.getByRole('tab', {name: 'Component Visibility'})).toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: 'Agent Rules'})).not.toBeInTheDocument();
    });
});
