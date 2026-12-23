import {getEmbedCredentials} from '@/ee/pages/embedded/shared/embedCredentials';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {isMissingDefinitionLookup} from '@/shared/util/missingDefinitionLookup';
import {isAccessDeniedProblemDetail, readProblemDetail} from '@/shared/util/problem-detail-utils';
import recordWorkflowNodeLookupResult from '@/shared/util/recordWorkflowNodeLookupResult';
import {isInlineTestOutputGraphQlError, isInlineTestOutputUrl} from '@/shared/util/testOutputInlineErrors';
import {isTestRunResumeUrl, isTestRunStopUrl} from '@/shared/util/testRunResumeUrl';
import fetchIntercept from 'fetch-intercept';
import {useEffect, useRef} from 'react';
import {toast} from 'sonner';

const activeToastIds = new Set<string>();

export function clearActiveToasts() {
    activeToastIds.clear();
}

const TOAST_SAFETY_TIMEOUT_MS = 30000;

function showErrorToast(toastId: string, title: string, options?: {description?: string}) {
    if (activeToastIds.has(toastId)) {
        return;
    }

    activeToastIds.add(toastId);

    setTimeout(() => activeToastIds.delete(toastId), TOAST_SAFETY_TIMEOUT_MS);

    toast.error(title, {
        ...options,
        id: toastId,
        onAutoClose: () => activeToastIds.delete(toastId),
        onDismiss: () => activeToastIds.delete(toastId),
    });
}

export default function useFetchInterceptor() {
    const clearAuthentication = useAuthenticationStore((state) => state.clearAuthentication);
    const clearCurrentEnvironmentId = useEnvironmentStore((state) => state.clearCurrentEnvironmentId);
    const clearCurrentWorkspaceId = useWorkspaceStore((state) => state.clearCurrentWorkspaceId);

    const apiBasePath = import.meta.env.VITE_API_BASE_PATH;

    const latestCallbacks = {
        apiBasePath,
        clearAuthentication,
        clearCurrentEnvironmentId,
        clearCurrentWorkspaceId,
    };
    const callbacksRef = useRef(latestCallbacks);

    callbacksRef.current = latestCallbacks;

    useEffect(() => {
        const unregister = fetchIntercept.register({
            /* eslint-disable-next-line @typescript-eslint/no-explicit-any */
            request(url: string, config: any): Promise<any[]> | any[] {
                const {apiBasePath} = callbacksRef.current;

                if (apiBasePath && !url.startsWith(apiBasePath)) {
                    url = apiBasePath + url;
                }

                if (url.includes('/internal/') || url.includes('/graphql') || url.includes('/api/embedded/v1/')) {
                    const {environment, jwtToken} = getEmbedCredentials();

                    const headers = new Headers(config?.headers);

                    headers.set('Authorization', `Bearer ${jwtToken || ''}`);
                    headers.set('X-ENVIRONMENT', environment?.toUpperCase() || '');

                    return [url, {...config, headers}];
                } else {
                    return [url, config];
                }
            },

            /* eslint-disable-next-line @typescript-eslint/no-explicit-any */
            response: function (response: any) {
                const {clearAuthentication, clearCurrentEnvironmentId, clearCurrentWorkspaceId} = callbacksRef.current;

                if (response.status >= 400 && String(response.url).includes('/approval-form/')) {
                    return response;
                }

                if (response.status === 401) {
                    clearAuthentication();
                    clearCurrentEnvironmentId();
                    clearCurrentWorkspaceId();

                    return response;
                }

                if ((response.status < 200 || response.status > 299) && isTestRunResumeUrl(String(response.url))) {
                    return response;
                }

                if (response.status === 403 && !String(response.url).includes('/job/resume/')) {
                    readProblemDetail(response)
                        .then((problemDetail) => {
                            if (isAccessDeniedProblemDetail(problemDetail)) {
                                if (!isTestRunStopUrl(String(response.url))) {
                                    showErrorToast(`fetch-error-${response.status}`, problemDetail.title || 'Error', {
                                        description: problemDetail.detail,
                                    });
                                }

                                return;
                            }

                            clearAuthentication();
                            clearCurrentEnvironmentId();
                            clearCurrentWorkspaceId();
                        })
                        .catch(() => undefined);

                    return response;
                }

                if (recordWorkflowNodeLookupResult(response)) {
                    return response;
                }

                if (isMissingDefinitionLookup(response.url, response.status)) {
                    return response;
                }

                // The Output tab renders a failed node Test / Reset in place.
                if ((response.status < 200 || response.status > 299) && isInlineTestOutputUrl(response.url)) {
                    return response;
                }

                if ((response.status < 200 || response.status > 299) && isTestRunStopUrl(response.url)) {
                    return response;
                }

                if (response.status === 409 && response.url.includes('/api/embedded/v1/')) {
                    return response;
                }

                const toastId = `fetch-error-${response.status}`;

                if (response.url.includes('/graphql')) {
                    const clonedResponse = response.clone();

                    clonedResponse
                        .json()
                        .then((data: {errors?: Array<{message?: string; path?: Array<string | number>}>}) => {
                            if (data.errors?.length && data.errors.every(isInlineTestOutputGraphQlError)) {
                                return;
                            }

                            if (data.errors?.length) {
                                const errorMessage = [
                                    ...new Set(data.errors.map((error) => error.message || 'Unknown error')),
                                ].join('\n');

                                showErrorToast(toastId, 'Error', {description: errorMessage});
                            } else if (response.status < 200 || response.status > 299) {
                                showErrorToast(toastId, `Request failed with status ${response.status}`);
                            }
                        })
                        .catch(() => {
                            if (response.status < 200 || response.status > 299) {
                                showErrorToast(toastId, `Request failed with status ${response.status}`);
                            }
                        });
                } else if (response.status < 200 || response.status > 299) {
                    const clonedResponse = response.clone();

                    clonedResponse
                        .json()
                        .then((data: {entityClass?: string; errorKey?: number; detail?: string; title?: string}) => {
                            if (data.entityClass === 'AdminUserDTO' && data.errorKey === 100) {
                                return;
                            }

                            showErrorToast(toastId, data.title || 'Error', {description: data.detail});
                        })
                        .catch(() => {
                            showErrorToast(toastId, `Request failed with status ${response.status}`);
                        });
                }

                return response;
            },
        });

        return () => {
            unregister();
        };
    }, []);
}
