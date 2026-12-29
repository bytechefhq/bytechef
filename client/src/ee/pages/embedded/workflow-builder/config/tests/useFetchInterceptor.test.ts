import {resetEmbedCredentials, setEmbedCredentials} from '@/ee/pages/embedded/shared/embedCredentials';
import useWorkflowIssuesStore from '@/pages/platform/workflow-editor/stores/useWorkflowIssuesStore';
import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import useFetchInterceptor, {clearActiveToasts} from '../useFetchInterceptor';

const hoisted = vi.hoisted(() => {
    return {
        clearAuthentication: vi.fn(),
        clearCurrentEnvironmentId: vi.fn(),
        clearCurrentWorkspaceId: vi.fn(),
        registeredHandlers: null as {
            request: (url: string, config: Record<string, unknown>) => unknown;
            response: (response: Record<string, unknown>) => unknown;
        } | null,
        toastError: vi.fn(),
        unregister: vi.fn(),
    };
});

vi.mock('sonner', () => ({
    toast: {
        error: hoisted.toastError,
    },
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector: (state: Record<string, unknown>) => unknown) =>
        selector({clearCurrentWorkspaceId: hoisted.clearCurrentWorkspaceId})
    ),
}));

vi.mock('@/shared/stores/useAuthenticationStore', () => ({
    useAuthenticationStore: vi.fn((selector: (state: Record<string, unknown>) => unknown) =>
        selector({clearAuthentication: hoisted.clearAuthentication})
    ),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector: (state: Record<string, unknown>) => unknown) =>
        selector({clearCurrentEnvironmentId: hoisted.clearCurrentEnvironmentId})
    ),
}));

vi.mock('fetch-intercept', () => ({
    default: {
        register: vi.fn((handlers: typeof hoisted.registeredHandlers) => {
            hoisted.registeredHandlers = handlers;

            return hoisted.unregister;
        }),
    },
}));

const TEST_RUN_RESUME_PATHS = [
    '/api/platform/internal/ai-agent-tests/42/resume',
    '/api/platform/internal/workflow-tests/42/resume',
];

function createMockResponse(overrides: Record<string, unknown> = {}) {
    const jsonData = overrides.jsonData ?? {};
    const jsonRejects = overrides.jsonRejects ?? false;

    return {
        clone: vi.fn(function (this: Record<string, unknown>) {
            return {
                json: vi.fn(() => (jsonRejects ? Promise.reject(new Error('Not JSON')) : Promise.resolve(jsonData))),
            };
        }),
        status: 200,
        url: 'http://localhost/internal/api/test',
        ...overrides,
    };
}

describe('useFetchInterceptor (embedded)', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        clearActiveToasts();
        hoisted.registeredHandlers = null;
        import.meta.env.VITE_API_BASE_PATH = '';
    });

    afterEach(() => {
        delete import.meta.env.VITE_API_BASE_PATH;
        resetEmbedCredentials();
        sessionStorage.clear();
    });

    describe('registration', () => {
        it('registers fetch interceptor on mount', () => {
            renderHook(() => useFetchInterceptor());

            expect(hoisted.registeredHandlers).not.toBeNull();
        });

        it('unregisters interceptor on unmount', () => {
            const {unmount} = renderHook(() => useFetchInterceptor());

            unmount();

            expect(hoisted.unregister).toHaveBeenCalled();
        });
    });

    describe('request interceptor', () => {
        it('adds Authorization and X-ENVIRONMENT headers for internal URLs', () => {
            setEmbedCredentials({environment: 'production', jwtToken: 'test-jwt'});

            renderHook(() => useFetchInterceptor());

            const result = hoisted.registeredHandlers!.request('/internal/test', {headers: {}});

            const sentHeaders = (result as [string, RequestInit])[1].headers as Headers;

            expect(sentHeaders.get('Authorization')).toBe('Bearer test-jwt');
            expect(sentHeaders.get('X-ENVIRONMENT')).toBe('PRODUCTION');
        });

        it('adds Authorization and X-ENVIRONMENT headers for embedded public API URLs', () => {
            setEmbedCredentials({environment: 'production', jwtToken: 'test-jwt'});

            renderHook(() => useFetchInterceptor());

            const result = hoisted.registeredHandlers!.request('/api/embedded/v1/connections', {headers: {}});

            const sentHeaders = (result as [string, RequestInit])[1].headers as Headers;

            expect(sentHeaders.get('Authorization')).toBe('Bearer test-jwt');
            expect(sentHeaders.get('X-ENVIRONMENT')).toBe('PRODUCTION');
        });

        it('ignores credentials that another embedded frame of the same origin left in sessionStorage', () => {
            setEmbedCredentials({environment: 'production', jwtToken: 'own-frame-jwt'});

            sessionStorage.setItem('jwtToken', 'other-frame-jwt');
            sessionStorage.setItem('environment', 'staging');

            renderHook(() => useFetchInterceptor());

            const result = hoisted.registeredHandlers!.request('/api/embedded/v1/connections', {headers: {}});

            const sentHeaders = (result as [string, RequestInit])[1].headers as Headers;

            expect(sentHeaders.get('Authorization')).toBe('Bearer own-frame-jwt');
            expect(sentHeaders.get('X-ENVIRONMENT')).toBe('PRODUCTION');
        });

        it('sends an empty bearer token before the embedding page has sent EMBED_INIT', () => {
            renderHook(() => useFetchInterceptor());

            const result = hoisted.registeredHandlers!.request('/graphql', {headers: {}});

            const sentHeaders = (result as [string, RequestInit])[1].headers as Headers;

            expect(sentHeaders.get('Authorization')).toBe('Bearer');
            expect(sentHeaders.get('X-ENVIRONMENT')).toBe('');
        });

        it('replaces, not duplicates, an environment and authorization header the caller already set', () => {
            setEmbedCredentials({environment: 'production', jwtToken: 'embed-jwt'});

            renderHook(() => useFetchInterceptor());

            const [url, config] = hoisted.registeredHandlers!.request('/api/embedded/v1/automation/workflows', {
                headers: {
                    Authorization: 'Bearer old',
                    'Content-Type': 'application/json',
                    'X-Environment': 'STAGING',
                },
            }) as [string, RequestInit];

            const sentHeaders = new Request(`http://localhost${url}`, config).headers;

            expect(sentHeaders.get('x-environment')).toBe('PRODUCTION');
            expect(sentHeaders.get('authorization')).toBe('Bearer embed-jwt');
            expect(sentHeaders.get('content-type')).toBe('application/json');
        });

        it('does not add auth headers for non-internal URLs', () => {
            renderHook(() => useFetchInterceptor());

            const result = hoisted.registeredHandlers!.request('/api/public/test', {headers: {}});

            expect((result as [string, Record<string, unknown>])[1]).toEqual({headers: {}});
        });
    });

    describe('response interceptor - authentication', () => {
        it('clears auth state on 401', () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({status: 401});

            hoisted.registeredHandlers!.response(response);

            expect(hoisted.clearAuthentication).toHaveBeenCalled();
            expect(hoisted.clearCurrentEnvironmentId).toHaveBeenCalled();
            expect(hoisted.clearCurrentWorkspaceId).toHaveBeenCalled();
        });

        it('clears auth state on 403', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({status: 403});

            hoisted.registeredHandlers!.response(response);

            await waitFor(
                () => {
                    expect(hoisted.clearAuthentication).toHaveBeenCalled();
                },
                {interval: 5, timeout: 5000}
            );

            expect(hoisted.clearCurrentEnvironmentId).toHaveBeenCalled();
            expect(hoisted.clearCurrentWorkspaceId).toHaveBeenCalled();
        });

        it('keeps the user signed in when a resume answers 403', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({
                jsonData: {detail: 'This request needs an identified approver.', title: 'Approver required'},
                status: 403,
                url: 'http://localhost/job/resume/abc123',
            });

            hoisted.registeredHandlers!.response(response);

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.clearAuthentication).not.toHaveBeenCalled();
            expect(hoisted.clearCurrentWorkspaceId).not.toHaveBeenCalled();
        });

        it.each([401, 403, 410])('leaves a %s of the approval form to the form', async (status) => {
            renderHook(() => useFetchInterceptor());

            const approvalFormResponse = createMockResponse({
                jsonData: {detail: 'You cannot answer this.', title: 'Not allowed'},
                status,
                url: 'http://localhost/api/platform/internal/approval-form/abc123',
            });

            expect(hoisted.registeredHandlers!.response(approvalFormResponse)).toBe(approvalFormResponse);

            hoisted.registeredHandlers!.response(
                createMockResponse({jsonData: {detail: 'Other', title: 'Other'}, status: 500})
            );

            await waitFor(() => expect(hoisted.toastError).toHaveBeenCalled(), {interval: 5, timeout: 5000});

            expect(hoisted.toastError).toHaveBeenCalledTimes(1);
            expect(hoisted.toastError).toHaveBeenCalledWith('Other', expect.anything());
            expect(hoisted.clearAuthentication).not.toHaveBeenCalled();
            expect(hoisted.clearCurrentEnvironmentId).not.toHaveBeenCalled();
            expect(hoisted.clearCurrentWorkspaceId).not.toHaveBeenCalled();
        });

        it('clears auth state on a 403 whose body is not JSON', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({jsonRejects: true, status: 403});

            hoisted.registeredHandlers!.response(response);

            await waitFor(
                () => {
                    expect(hoisted.clearAuthentication).toHaveBeenCalled();
                },
                {interval: 5, timeout: 5000}
            );

            expect(hoisted.toastError).not.toHaveBeenCalled();
        });

        it('toasts an access-denied 403 instead of clearing auth state', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({
                jsonData: {detail: 'Access denied', errorCode: 'ACCESS_DENIED', status: 403, title: 'Forbidden'},
                status: 403,
            });

            const result = hoisted.registeredHandlers!.response(response);

            await waitFor(
                () => {
                    expect(hoisted.toastError).toHaveBeenCalledWith('Forbidden', {
                        description: 'Access denied',
                        id: 'fetch-error-403',
                        onAutoClose: expect.any(Function),
                        onDismiss: expect.any(Function),
                    });
                },
                {interval: 5, timeout: 5000}
            );

            expect(result).toBe(response);
            expect(hoisted.clearAuthentication).not.toHaveBeenCalled();
            expect(hoisted.clearCurrentEnvironmentId).not.toHaveBeenCalled();
            expect(hoisted.clearCurrentWorkspaceId).not.toHaveBeenCalled();
        });
    });

    describe('response interceptor - error toast', () => {
        it('shows error toast for non-2xx responses', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({
                jsonData: {detail: 'Something went wrong', title: 'Error'},
                status: 500,
            });

            hoisted.registeredHandlers!.response(response);

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).toHaveBeenCalledWith('Error', {
                description: 'Something went wrong',
                id: 'fetch-error-500',
                onAutoClose: expect.any(Function),
                onDismiss: expect.any(Function),
            });
        });

        it('skips toast for a rejected lookup of a missing component definition', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({
                jsonData: {
                    detail: "Component definition with name 'viber' and version '1' not found",
                    title: 'Bad Request',
                },
                status: 400,
                url: 'http://localhost/api/platform/internal/component-definitions/viber/versions/1',
            });

            hoisted.registeredHandlers!.response(response);

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).not.toHaveBeenCalled();
        });

        it('suppresses the toast for a designed 409 on the embedded public API', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({
                jsonData: {missingConnectionComponentName: 'slack'},
                status: 409,
                url: 'http://localhost/api/embedded/v1/automation/workflow-templates/wf-1/provision',
            });

            hoisted.registeredHandlers!.response(response);

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).not.toHaveBeenCalled();
        });

        it('still toasts a 409 outside the embedded public API', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({
                jsonData: {detail: 'Conflict', title: 'Error'},
                status: 409,
                url: 'http://localhost/internal/api/test',
            });

            hoisted.registeredHandlers!.response(response);

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).toHaveBeenCalledWith('Error', {
                description: 'Conflict',
                id: 'fetch-error-409',
                onAutoClose: expect.any(Function),
                onDismiss: expect.any(Function),
            });
        });

        it('skips toast for AdminUserDTO with errorKey 100', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({
                jsonData: {entityClass: 'AdminUserDTO', errorKey: 100},
                status: 400,
            });

            hoisted.registeredHandlers!.response(response);

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).not.toHaveBeenCalled();
        });

        it('suppresses duplicate error toasts while toast is active', async () => {
            renderHook(() => useFetchInterceptor());

            const createResponse = () =>
                createMockResponse({
                    jsonData: {detail: 'Something went wrong', title: 'Error'},
                    status: 500,
                });

            hoisted.registeredHandlers!.response(createResponse());

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).toHaveBeenCalledTimes(1);

            hoisted.registeredHandlers!.response(createResponse());

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).toHaveBeenCalledTimes(1);
        });

        it('allows new toast after previous toast is dismissed', async () => {
            renderHook(() => useFetchInterceptor());

            const createResponse = () =>
                createMockResponse({
                    jsonData: {detail: 'Something went wrong', title: 'Error'},
                    status: 500,
                });

            hoisted.registeredHandlers!.response(createResponse());

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).toHaveBeenCalledTimes(1);

            const onDismiss = hoisted.toastError.mock.calls[0][1].onDismiss;

            onDismiss();

            hoisted.registeredHandlers!.response(createResponse());

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).toHaveBeenCalledTimes(2);
        });

        it('shows fallback error toast when response body is not JSON', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({
                jsonRejects: true,
                status: 502,
            });

            hoisted.registeredHandlers!.response(response);

            await act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

            expect(hoisted.toastError).toHaveBeenCalledWith('Request failed with status 502', {
                id: 'fetch-error-502',
                onAutoClose: expect.any(Function),
                onDismiss: expect.any(Function),
            });
        });
    });

    describe('response interceptor - node test output errors', () => {
        const flush = () =>
            act(async () => {
                await new Promise((resolve) => setTimeout(resolve, 0));
            });

        it('skips the toast for a failed node test, which the Output tab renders inline', async () => {
            renderHook(() => useFetchInterceptor());

            hoisted.registeredHandlers!.response(
                createMockResponse({
                    jsonData: {detail: 'All scraping engines failed', title: 'Error'},
                    status: 500,
                    url: 'http://localhost/internal/workflows/wf-1/workflow-nodes/firecrawl_1/test-outputs?environmentId=0',
                })
            );

            await flush();

            expect(hoisted.toastError).not.toHaveBeenCalled();
        });

        it('still toasts a failed sample output upload', async () => {
            renderHook(() => useFetchInterceptor());

            hoisted.registeredHandlers!.response(
                createMockResponse({
                    jsonData: {detail: 'Invalid sample output', title: 'Bad Request'},
                    status: 400,
                    url: 'http://localhost/internal/workflows/wf-1/workflow-nodes/firecrawl_1/test-outputs/sample-output',
                })
            );

            await flush();

            expect(hoisted.toastError).toHaveBeenCalledWith(
                'Bad Request',
                expect.objectContaining({description: 'Invalid sample output'})
            );
        });

        it('skips the toast when every GraphQL error comes from the cluster element test', async () => {
            renderHook(() => useFetchInterceptor());

            hoisted.registeredHandlers!.response(
                createMockResponse({
                    jsonData: {errors: [{message: 'Tool failed', path: ['saveClusterElementTestOutput']}]},
                    status: 200,
                    url: 'http://localhost/graphql',
                })
            );

            await flush();

            expect(hoisted.toastError).not.toHaveBeenCalled();
        });

        it('still toasts when a GraphQL response also carries an error from another field', async () => {
            renderHook(() => useFetchInterceptor());

            hoisted.registeredHandlers!.response(
                createMockResponse({
                    jsonData: {
                        errors: [
                            {message: 'Tool failed', path: ['saveClusterElementTestOutput']},
                            {message: 'Workflow not found', path: ['workflow']},
                        ],
                    },
                    status: 200,
                    url: 'http://localhost/graphql',
                })
            );

            await flush();

            expect(hoisted.toastError).toHaveBeenCalledWith(
                'Error',
                expect.objectContaining({description: 'Tool failed\nWorkflow not found'})
            );
        });
    });

    describe('response interceptor - failed test run stop', () => {
        it.each(['ai-agent-tests', 'workflow-tests'])(
            'leaves the toast to the caller, which repeats the request (%s)',
            async (path) => {
                renderHook(() => useFetchInterceptor());

                for (const status of [403, 404, 503]) {
                    hoisted.registeredHandlers!.response(
                        createMockResponse({
                            clone: () => new Response(JSON.stringify({errorCode: 'ACCESS_DENIED'}), {status}),
                            status,
                            url: `http://localhost/api/platform/internal/${path}/42/stop`,
                        })
                    );
                }

                hoisted.registeredHandlers!.response(createMockResponse({jsonRejects: true, status: 502}));

                await waitFor(() =>
                    expect(hoisted.toastError).toHaveBeenCalledWith('Request failed with status 502', expect.anything())
                );

                expect(hoisted.toastError).toHaveBeenCalledTimes(1);
                expect(hoisted.clearAuthentication).not.toHaveBeenCalled();
            }
        );
    });

    describe('response interceptor - refused test run resume', () => {
        it.each(TEST_RUN_RESUME_PATHS)('skips the toast for %s and still toasts another internal url', async (path) => {
            renderHook(() => useFetchInterceptor());

            for (const status of [403, 410, 500]) {
                hoisted.registeredHandlers!.response(
                    createMockResponse({jsonRejects: true, status, url: `http://localhost${path}`})
                );
            }

            hoisted.registeredHandlers!.response(
                createMockResponse({
                    jsonRejects: true,
                    status: 503,
                    url: 'http://localhost/api/platform/internal/workflow-tests/42/attach',
                })
            );

            await waitFor(() =>
                expect(hoisted.toastError).toHaveBeenCalledWith('Request failed with status 503', expect.anything())
            );

            expect(hoisted.toastError).toHaveBeenCalledTimes(1);
            expect(hoisted.clearAuthentication).not.toHaveBeenCalled();
        });

        it.each(TEST_RUN_RESUME_PATHS)('keeps the auth state on a 403 for %s only', async (path) => {
            renderHook(() => useFetchInterceptor());

            hoisted.registeredHandlers!.response(
                createMockResponse({jsonRejects: true, status: 403, url: `http://localhost${path}`})
            );
            hoisted.registeredHandlers!.response(
                createMockResponse({
                    jsonRejects: true,
                    status: 403,
                    url: 'http://localhost/api/platform/internal/workflow-tests/42/attach',
                })
            );

            await waitFor(() => expect(hoisted.clearCurrentWorkspaceId).toHaveBeenCalled());

            expect(hoisted.clearAuthentication).toHaveBeenCalledTimes(1);
            expect(hoisted.clearCurrentEnvironmentId).toHaveBeenCalledTimes(1);
            expect(hoisted.clearCurrentWorkspaceId).toHaveBeenCalledTimes(1);
        });

        it.each(TEST_RUN_RESUME_PATHS)('still clears the auth state on a 401 for %s', (path) => {
            renderHook(() => useFetchInterceptor());

            hoisted.registeredHandlers!.response(createMockResponse({status: 401, url: `http://localhost${path}`}));

            expect(hoisted.clearAuthentication).toHaveBeenCalledTimes(1);
        });
    });

    describe('workflow node lookups', () => {
        const lookupUrl = 'http://localhost/internal/workflows/1052/workflow-nodes/dataTable_2/options/table';

        beforeEach(() => {
            useWorkflowIssuesStore.getState().reset();
        });

        it('records a failed lookup against the node instead of toasting', async () => {
            renderHook(() => useFetchInterceptor());

            const response = createMockResponse({
                jsonData: {detail: "Table does not have primary key column 'id': dt_0_conversations", title: 'Error'},
                status: 500,
                url: lookupUrl,
            });

            await act(async () => {
                hoisted.registeredHandlers!.response(response);

                await Promise.resolve();
            });

            expect(hoisted.toastError).not.toHaveBeenCalled();
            expect(useWorkflowIssuesStore.getState().liveIssues['dataTable_2|table|LOOKUP_FAILED'].message).toBe(
                "Table does not have primary key column 'id': dt_0_conversations"
            );
        });

        it('clears the recorded failure when the same lookup succeeds', async () => {
            useWorkflowIssuesStore.getState().recordLookupFailure('dataTable_2', 'table', 'stale');

            renderHook(() => useFetchInterceptor());

            await act(async () => {
                hoisted.registeredHandlers!.response(createMockResponse({status: 200, url: lookupUrl}));
            });

            expect(useWorkflowIssuesStore.getState().liveIssues).toEqual({});
        });
    });
});
