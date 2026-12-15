import useRetainedListStateStore from '@/shared/stores/useRetainedListStateStore';
import {act, renderHook} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it} from 'vitest';

import {useOpenProjects} from '../useOpenProjects';

const renderOpenProjects = (initialEntry: string | {pathname: string; search: string; state: unknown}) =>
    renderHook(() => useOpenProjects(), {
        wrapper: ({children}: {children: ReactNode}) => (
            <MemoryRouter initialEntries={[initialEntry]}>{children}</MemoryRouter>
        ),
    });

describe('useOpenProjects', () => {
    beforeEach(() => {
        useRetainedListStateStore.setState({retainedListStates: {}});
    });

    it('opens no project without a link to one', () => {
        const {result} = renderOpenProjects('/automation/projects');

        expect(result.current.openProjects).toEqual(new Map());
    });

    it('opens the linked project on its deployment and keeps the retained ones', () => {
        useRetainedListStateStore.setState({
            retainedListStates: {automationProjects: new Map([[3, {tab: 'workflows'}]])},
        });

        const {result} = renderOpenProjects({
            pathname: '/automation/projects',
            search: '?projectId=7&tab=deployments',
            state: {projectDeploymentId: 2},
        });

        expect(result.current.openProjects).toEqual(
            new Map([
                [3, {tab: 'workflows'}],
                [7, {expandedProjectDeploymentId: 2, tab: 'deployments'}],
            ])
        );
    });

    it('opens, switches and closes a project', () => {
        const {result} = renderOpenProjects('/automation/projects');

        act(() => result.current.handleTabChange(7, 'workflows'));

        expect(result.current.openProjects.get(7)?.tab).toBe('workflows');

        act(() => result.current.handleTabChange(7, 'deployments', 2));

        expect(result.current.openProjects.get(7)).toEqual({expandedProjectDeploymentId: 2, tab: 'deployments'});

        act(() => result.current.handleTabChange(7));

        expect(result.current.openProjects.has(7)).toBe(false);
    });
});
