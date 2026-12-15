import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {renderHook, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, expect, it, vi} from 'vitest';

import useProjectOfItem from '../useProjectOfItem';

const {getProject} = vi.hoisted(() => ({getProject: vi.fn()}));

vi.mock('@/shared/middleware/automation/configuration', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    ProjectApi: class {
        getProject = getProject;
    },
}));

const renderProjectOfItem = (initialProps: {itemUpdatedAt: number; projectId?: string}) => {
    const queryClient = new QueryClient();

    const wrapper = ({children}: {children: ReactNode}) => (
        <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    );

    return renderHook(useProjectOfItem, {initialProps, wrapper});
};

beforeEach(() => {
    getProject.mockReset();
});

it('refetches the project each time its item is refreshed, so Publish sees the new changes', async () => {
    getProject.mockResolvedValueOnce({id: 7, unpublishedChanges: false});
    getProject.mockResolvedValueOnce({id: 7, unpublishedChanges: true});

    const {rerender, result} = renderProjectOfItem({itemUpdatedAt: 0});

    expect(getProject).not.toHaveBeenCalled();

    rerender({itemUpdatedAt: 1, projectId: '7'});

    await waitFor(() => expect(result.current?.unpublishedChanges).toBe(false));

    expect(getProject).toHaveBeenCalledTimes(1);

    rerender({itemUpdatedAt: 2, projectId: '7'});

    await waitFor(() => expect(result.current?.unpublishedChanges).toBe(true));
});
