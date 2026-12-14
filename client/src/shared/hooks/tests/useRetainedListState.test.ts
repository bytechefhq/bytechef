import {useClearRetainedListStatesOnLeave, useRetainedListState} from '@/shared/hooks/useRetainedListState';
import useRetainedListStateStore from '@/shared/stores/useRetainedListStateStore';
import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

describe('useRetainedListState', () => {
    beforeEach(() => {
        useRetainedListStateStore.setState({retainedListStates: {}});
    });

    it('restores the open rows when the list mounts again', () => {
        const {result, unmount} = renderHook(() =>
            useRetainedListState<Set<number>>('automationProjects', (retainedState) => new Set(retainedState))
        );

        act(() => {
            result.current[1](new Set([3]));
        });

        unmount();

        const {result: remountedResult} = renderHook(() =>
            useRetainedListState<Set<number>>('automationProjects', (retainedState) => new Set(retainedState))
        );

        expect(remountedResult.current[0]).toEqual(new Set([3]));
    });
});

describe('useClearRetainedListStatesOnLeave', () => {
    beforeEach(() => {
        useRetainedListStateStore.setState({
            retainedListStates: {
                automationProjects: new Set([1]),
                embeddedAutomationActiveTabs: {a: 'workflows'},
                embeddedAutomationOpenProjectIds: new Set(['a']),
                embeddedAutomationProjects: new Map([['b', 'configurations']]),
                embeddedIntegrations: new Set([2]),
            },
        });
    });

    it('keeps the projects list while moving between it and the pages it opens', () => {
        const {rerender} = renderHook(({pathname}) => useClearRetainedListStatesOnLeave(pathname), {
            initialProps: {pathname: '/automation/projects'},
        });

        rerender({pathname: '/automation/projects/1/project-workflows/2'});
        rerender({pathname: '/automation/projects'});

        expect(useRetainedListStateStore.getState().retainedListStates.automationProjects).toEqual(new Set([1]));
    });

    it('keeps the redesigned projects list while moving between it and the workflow editor', () => {
        const {rerender} = renderHook(({pathname}) => useClearRetainedListStatesOnLeave(pathname), {
            initialProps: {pathname: '/automation/projects2'},
        });

        rerender({pathname: '/automation/projects/1/project-workflows/2'});
        rerender({pathname: '/automation/projects2'});

        expect(useRetainedListStateStore.getState().retainedListStates.automationProjects).toEqual(new Set([1]));
    });

    it('forgets the projects list after leaving it for another page', () => {
        const {rerender} = renderHook(({pathname}) => useClearRetainedListStatesOnLeave(pathname), {
            initialProps: {pathname: '/automation/projects'},
        });

        rerender({pathname: '/automation/connections'});
        rerender({pathname: '/automation/projects'});

        expect(useRetainedListStateStore.getState().retainedListStates.automationProjects).toBeUndefined();
    });

    it('forgets the projects list on project templates', () => {
        renderHook(() => useClearRetainedListStatesOnLeave('/automation/projects/1/templates'));

        expect(useRetainedListStateStore.getState().retainedListStates.automationProjects).toBeUndefined();
    });

    it('keeps the embedded integrations list while in its workflow editor', () => {
        renderHook(() => useClearRetainedListStatesOnLeave('/embedded/integrations/2/integration-workflows/5'));

        expect(useRetainedListStateStore.getState().retainedListStates.embeddedIntegrations).toEqual(new Set([2]));
        expect(useRetainedListStateStore.getState().retainedListStates.automationProjects).toBeUndefined();
    });

    it('keeps the embedded integrations list on the redesigned Integrations page', () => {
        renderHook(() => useClearRetainedListStatesOnLeave('/embedded/integrations2'));

        expect(useRetainedListStateStore.getState().retainedListStates.embeddedIntegrations).toEqual(new Set([2]));
    });

    it('keeps the embedded automations list while in its editors', () => {
        const {rerender} = renderHook(({pathname}) => useClearRetainedListStatesOnLeave(pathname), {
            initialProps: {pathname: '/embedded/automations/uuid-1/editor'},
        });

        rerender({pathname: '/embedded/automations/projects/7/code'});

        const {retainedListStates} = useRetainedListStateStore.getState();

        expect(retainedListStates.embeddedAutomationActiveTabs).toEqual({a: 'workflows'});
        expect(retainedListStates.embeddedAutomationOpenProjectIds).toEqual(new Set(['a']));
        expect(retainedListStates.embeddedIntegrations).toBeUndefined();
    });

    it('keeps the redesigned embedded automations list on its page and in its editors', () => {
        const {rerender} = renderHook(({pathname}) => useClearRetainedListStatesOnLeave(pathname), {
            initialProps: {pathname: '/embedded/automations2'},
        });

        rerender({pathname: '/embedded/automations/uuid-1/editor'});
        rerender({pathname: '/embedded/automations/projects/7/code'});

        expect(useRetainedListStateStore.getState().retainedListStates.embeddedAutomationProjects).toEqual(
            new Map([['b', 'configurations']])
        );
    });

    it('forgets the redesigned embedded automations list after leaving it for another page', () => {
        renderHook(() => useClearRetainedListStatesOnLeave('/embedded/connections2'));

        expect(useRetainedListStateStore.getState().retainedListStates.embeddedAutomationProjects).toBeUndefined();
    });
});
