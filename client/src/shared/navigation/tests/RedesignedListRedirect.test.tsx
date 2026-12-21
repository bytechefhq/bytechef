import RedesignedListRedirect from '@/shared/navigation/RedesignedListRedirect';
import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({enabledFlags: [] as string[]}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => (flag: string) => hoisted.enabledFlags.includes(flag),
}));

const CurrentLocation = () => {
    const location = useLocation();

    return (
        <div data-testid="location">{`${location.pathname}${location.search} ${(location.state as {marker?: string} | null)?.marker ?? 'none'}`}</div>
    );
};

const renderAt = (initialEntry: string | {pathname: string; search: string; state: unknown}) =>
    render(
        <MemoryRouter initialEntries={[initialEntry]}>
            <Routes>
                <Route
                    element={
                        <RedesignedListRedirect>
                            <CurrentLocation />
                        </RedesignedListRedirect>
                    }
                    path="*"
                />
            </Routes>
        </MemoryRouter>
    );

describe('RedesignedListRedirect', () => {
    beforeEach(() => {
        hoisted.enabledFlags = [];
    });

    it('keeps an old list path while the redesigned lists are off', () => {
        renderAt('/automation/projects');

        expect(screen.getByTestId('location')).toHaveTextContent('/automation/projects none');
    });

    it('opens the redesigned projects list from the old path, keeping the query and the state', () => {
        hoisted.enabledFlags = ['ff-7980'];

        renderAt({pathname: '/automation/projects', search: '?projectId=4', state: {marker: 'created'}});

        expect(screen.getByTestId('location')).toHaveTextContent('/automation/projects2?projectId=4 created');
    });

    it('opens the redesigned deployments and embedded automations lists', () => {
        hoisted.enabledFlags = ['ff-7980'];

        const {unmount} = renderAt('/automation/deployments');

        expect(screen.getByTestId('location')).toHaveTextContent('/automation/project-deployments2 none');

        unmount();

        renderAt('/embedded/automations');

        expect(screen.getByTestId('location')).toHaveTextContent('/embedded/automations2 none');
    });

    it('leaves detail pages under an old list path alone', () => {
        hoisted.enabledFlags = ['ff-7980'];

        renderAt('/automation/projects/4/project-workflows/9');

        expect(screen.getByTestId('location')).toHaveTextContent('/automation/projects/4/project-workflows/9 none');
    });

    it('opens the redesigned settings lists from the old settings paths', () => {
        hoisted.enabledFlags = ['ff-7980'];

        const {unmount} = renderAt('/settings/ai/skills');

        expect(screen.getByTestId('location')).toHaveTextContent('/settings/ai/skills2 none');

        unmount();

        renderAt('/embedded/settings/signing-keys');

        expect(screen.getByTestId('location')).toHaveTextContent('/embedded/settings/signing-keys2 none');
    });

    it('leaves a settings detail page alone', () => {
        hoisted.enabledFlags = ['ff-7980'];

        renderAt('/settings/ai/skills/7');

        expect(screen.getByTestId('location')).toHaveTextContent('/settings/ai/skills/7 none');
    });

    it('keeps the search string when redirecting registered clients', () => {
        hoisted.enabledFlags = ['ff-7980'];

        renderAt('/settings/registered-clients?scope=mcp:management');

        expect(screen.getByTestId('location')).toHaveTextContent(
            '/settings/registered-clients2?scope=mcp:management none'
        );
    });
});
