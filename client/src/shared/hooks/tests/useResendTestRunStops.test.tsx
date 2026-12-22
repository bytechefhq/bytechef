import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {clearTestRunStops} from '@/shared/util/createTestRunStop';
import {act, cleanup, renderHook, waitFor} from '@testing-library/react';
import {StrictMode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useResendTestRunStops} from '../useResendTestRunStops';
import {createTestRunServer} from './createTestRunServer';

const STOP_URL = `${BASE_PATH}/workflow-tests/1/stop`;

describe('useResendTestRunStops', () => {
    let server: ReturnType<typeof createTestRunServer>;

    beforeEach(() => {
        clearTestRunStops();
        localStorage.setItem('bytechef.test-run-stop.workflow:1', String(Date.now()));

        server = createTestRunServer();

        vi.stubGlobal('fetch', vi.fn(server.fetch));
    });

    afterEach(() => {
        cleanup();

        authenticationStore.setState({authenticated: false});

        vi.unstubAllGlobals();
    });

    it('sends a recorded stop once, and only when the user is signed in', async () => {
        authenticationStore.setState({authenticated: false});

        renderHook(() => useResendTestRunStops(), {wrapper: StrictMode});

        await act(async () => undefined);

        expect(server.stoppedUrls).toEqual([]);

        act(() => authenticationStore.setState({authenticated: true}));

        await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
    });

    it('sends a recorded stop when the page opens for a signed-in user', async () => {
        authenticationStore.setState({authenticated: true});

        renderHook(() => useResendTestRunStops(), {wrapper: StrictMode});

        await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
    });
});
