import LegacyAgentsRedirect from '@/shared/navigation/LegacyAgentsRedirect';
import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes, useLocation} from 'react-router-dom';
import {describe, expect, it} from 'vitest';

const Location = () => {
    const {pathname, search} = useLocation();

    return <span data-testid="location">{`${pathname}${search}`}</span>;
};

describe('LegacyAgentsRedirect', () => {
    it.each([
        ['/automation/settings/ai/memories', '/automation/settings/ai/agents/memories'],
        ['/automation/settings/ai/memories2?search=tone', '/automation/settings/ai/agents/memories?search=tone'],
        ['/automation/settings/ai/rules?status=enabled', '/automation/settings/ai/agents/rules?status=enabled'],
        ['/automation/settings/ai/rules/new', '/automation/settings/ai/agents/rules/new'],
        ['/settings/ai/rules?status=enabled', '/settings/ai/agents/rules?status=enabled'],
        ['/settings/ai/rules/new', '/settings/ai/agents/rules/new'],
    ])('sends %s to %s', (from, to) => {
        render(
            <MemoryRouter initialEntries={[from]}>
                <Routes>
                    <Route element={<LegacyAgentsRedirect />} path="/automation/settings/ai/memories" />

                    <Route element={<LegacyAgentsRedirect />} path="/automation/settings/ai/memories2" />

                    <Route element={<LegacyAgentsRedirect />} path="/automation/settings/ai/rules/*" />

                    <Route element={<LegacyAgentsRedirect />} path="/settings/ai/rules/*" />

                    <Route element={<Location />} path="/automation/settings/ai/agents/*" />

                    <Route element={<Location />} path="/settings/ai/agents/*" />
                </Routes>
            </MemoryRouter>
        );

        expect(screen.getByTestId('location')).toHaveTextContent(to);
    });
});
