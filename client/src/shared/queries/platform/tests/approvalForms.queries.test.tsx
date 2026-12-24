import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useGetApprovalFormQuery} from '../approvalForms.queries';

const fetchMock = vi.fn();

const toResponse = (status: number, body: object = {}) =>
    new Response(JSON.stringify(body), {headers: {'Content-Type': 'application/json'}, status});

const renderQuery = () => {
    const queryClient = new QueryClient();

    const wrapper = ({children}: {children: ReactNode}) => (
        <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    );

    return renderHook(() => useGetApprovalFormQuery('abc123'), {wrapper});
};

const advance = async (milliseconds: number) => {
    await act(async () => {
        await vi.advanceTimersByTimeAsync(milliseconds);
    });
};

describe('useGetApprovalFormQuery', () => {
    beforeEach(() => {
        vi.useFakeTimers();
        vi.stubGlobal('fetch', fetchMock);

        fetchMock.mockReset();
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('loads the form once the run has paused for the approval', async () => {
        fetchMock.mockResolvedValueOnce(toResponse(409));
        fetchMock.mockResolvedValueOnce(toResponse(409));
        fetchMock.mockResolvedValueOnce(toResponse(200, {formTitle: 'Approve refund'}));

        const {result} = renderQuery();

        await advance(1);

        expect(result.current.isLoading).toBe(true);

        await advance(1000);

        expect(result.current.data?.formTitle).toBe('Approve refund');
        expect(fetchMock).toHaveBeenCalledTimes(3);
    });

    it('keeps asking while another channel delays the pause', async () => {
        fetchMock.mockImplementation(async () => toResponse(409));

        const {result} = renderQuery();

        await advance(60_000);

        expect(result.current.isLoading).toBe(true);

        fetchMock.mockImplementation(async () => toResponse(200, {formTitle: 'Approve refund'}));

        await advance(3000);

        expect(result.current.data?.formTitle).toBe('Approve refund');
    });

    it('reports a closed approval without asking again', async () => {
        fetchMock.mockImplementation(async () => toResponse(404));

        const {result} = renderQuery();

        await advance(1);

        expect(result.current.isError).toBe(true);

        await advance(10_000);

        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('stops asking once the approval closes before the run pauses', async () => {
        fetchMock.mockResolvedValueOnce(toResponse(409));
        fetchMock.mockImplementation(async () => toResponse(404));

        const {result} = renderQuery();

        await advance(10_000);

        expect(result.current.isError).toBe(true);
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });
});
