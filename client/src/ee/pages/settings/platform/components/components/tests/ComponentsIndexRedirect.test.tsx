import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {describe, expect, it, vi} from 'vitest';

import ComponentsIndexRedirect from '../ComponentsIndexRedirect';

const hoisted = vi.hoisted(() => ({tenantAdmin: false}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => hoisted.tenantAdmin}));

const renderRedirect = (tenantAdmin: boolean) => {
    hoisted.tenantAdmin = tenantAdmin;

    render(
        <MemoryRouter initialEntries={['/settings/components']}>
            <Routes>
                <Route path="/settings/components">
                    <Route element={<ComponentsIndexRedirect />} index />

                    <Route element={<div>Visibility page</div>} path="component-visibility" />

                    <Route element={<div>Custom page</div>} path="custom" />
                </Route>
            </Routes>
        </MemoryRouter>
    );
};

describe('ComponentsIndexRedirect', () => {
    it('opens Component Visibility for an administrator', () => {
        renderRedirect(true);

        expect(screen.getByText('Visibility page')).toBeInTheDocument();
    });

    it('opens Custom Components for a user who cannot load the visibility list', () => {
        renderRedirect(false);

        expect(screen.getByText('Custom page')).toBeInTheDocument();
    });
});
