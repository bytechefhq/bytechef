import {
    HttpMethod,
    useCancelGenerationJobMutation,
    useGenerationJobStatusQuery,
    useImportOpenApiSpecificationMutation,
    useStartGenerateFromDocumentationPreviewMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect, useRef} from 'react';
import {useNavigate} from 'react-router-dom';
import {toast} from 'sonner';
import {parse as yamlParse, stringify as yamlStringify} from 'yaml';

import {useApiConnectorWizardStore} from '../../stores/useApiConnectorWizardStore';
import {DiscoveredEndpointI} from '../../types/api-connector-wizard.types';
import {API_CONNECTORS_PATH} from './useImportApiConnector';

// Maximum number of polling attempts before timing out (5 minutes at 1 second intervals)
const MAX_POLLING_ATTEMPTS = 300;

const OPENAPI_OPERATION_METHODS = ['delete', 'get', 'head', 'options', 'patch', 'post', 'put', 'trace'];

interface UseApiConnectorAiPageI {
    canProceed: boolean;
    currentStep: number;
    handleCancel: () => Promise<void>;
    handleNext: () => void;
    handleSave: () => void;
    isPending: boolean;
    isProcessing: boolean;
    previousStep: () => void;
}

const useApiConnectorAiPage = (): UseApiConnectorAiPageI => {
    const {
        currentStep,
        discoveredEndpoints,
        documentationUrl,
        icon,
        isProcessing,
        jobId,
        name,
        nextStep,
        previousStep,
        reset,
        selectAllEndpoints,
        selectedEndpointIds,
        setDiscoveredEndpoints,
        setError,
        setFailedJobId,
        setIsProcessing,
        setJobId,
        setSpecification,
        specification,
        userPrompt,
    } = useApiConnectorWizardStore();

    const navigate = useNavigate();
    const queryClient = useQueryClient();

    useEffect(() => {
        reset();
    }, [reset]);

    const onSuccess = () => {
        void queryClient.invalidateQueries({
            queryKey: ['apiConnectors'],
        });

        reset();
        void navigate(API_CONNECTORS_PATH);
    };

    const importOpenApiSpecificationMutation = useImportOpenApiSpecificationMutation({onSuccess});

    const startGenerationMutation = useStartGenerateFromDocumentationPreviewMutation({
        onError: (error: Error) => {
            setError(error.message);
            setIsProcessing(false);
        },
        onSuccess: (result) => {
            if (result.startGenerateFromDocumentationPreview.jobId) {
                setJobId(result.startGenerateFromDocumentationPreview.jobId);
            }
        },
    });

    const cancelGenerationMutation = useCancelGenerationJobMutation();

    const pollingStartTimeRef = useRef<number | null>(null);

    const {data: jobStatusData, isError: isJobStatusError} = useGenerationJobStatusQuery(
        {jobId: jobId || ''},
        {
            enabled: !!jobId,
            refetchInterval: (query) => {
                const status = query.state.data?.generationJobStatus?.status;

                if (status === 'COMPLETED' || status === 'FAILED' || status === 'CANCELLED') {
                    pollingStartTimeRef.current = null;

                    return false;
                }

                if (pollingStartTimeRef.current === null) {
                    pollingStartTimeRef.current = Date.now();
                }

                const elapsedMs = Date.now() - pollingStartTimeRef.current;

                if (elapsedMs >= MAX_POLLING_ATTEMPTS * 1000) {
                    pollingStartTimeRef.current = null;

                    return false;
                }

                return 1000;
            },
        }
    );

    const jobStatus = jobStatusData?.generationJobStatus;

    useEffect(() => {
        if (isJobStatusError && isProcessing) {
            setError('Failed to check generation status. Please try again.');
            setIsProcessing(false);
            setJobId(null);
            pollingStartTimeRef.current = null;
        }
    }, [isJobStatusError, isProcessing, setError, setIsProcessing, setJobId]);

    const jobCompletedRef = useRef(false);

    // Handle polling timeout by checking elapsed time
    useEffect(() => {
        if (!jobId || !isProcessing) {
            jobCompletedRef.current = false;

            return;
        }

        const timeoutId = setTimeout(() => {
            if (jobCompletedRef.current) {
                return;
            }

            if (isProcessing && jobId) {
                setError('Generation timed out after 5 minutes. Please try again.');
                setIsProcessing(false);
                setJobId(null);
                pollingStartTimeRef.current = null;
            }
        }, MAX_POLLING_ATTEMPTS * 1000);

        return () => clearTimeout(timeoutId);
    }, [isProcessing, jobId, setError, setIsProcessing, setJobId]);

    const parseEndpointsFromSpecification = useCallback((spec: string): DiscoveredEndpointI[] => {
        try {
            const parsed = yamlParse(spec);
            const endpoints: DiscoveredEndpointI[] = [];

            if (parsed.paths) {
                Object.entries(parsed.paths).forEach(([path, methods]) => {
                    Object.entries(methods as Record<string, Record<string, unknown>>).forEach(
                        ([method, operation]) => {
                            const httpMethod = method.toUpperCase();

                            if (Object.values(HttpMethod).includes(httpMethod as HttpMethod)) {
                                const tags = operation.tags as string[] | undefined;
                                const resource = tags?.[0] || path.split('/')[1] || 'Other';

                                endpoints.push({
                                    id: `${path}-${method}`,
                                    method: httpMethod,
                                    path,
                                    resource: `${resource.charAt(0).toUpperCase()}${resource.slice(1)}`,
                                    summary: (operation.summary as string) || undefined,
                                });
                            }
                        }
                    );
                });
            }

            return endpoints;
        } catch (error) {
            console.error('Failed to parse specification for endpoint discovery:', error);

            toast.error('Failed to parse specification', {
                description: 'The generated specification could not be parsed. Please try again.',
            });

            return [];
        }
    }, []);

    useEffect(() => {
        if (!jobStatus) {
            return;
        }

        if (jobStatus.status === 'COMPLETED' && jobStatus.specification) {
            jobCompletedRef.current = true;

            const endpoints = parseEndpointsFromSpecification(jobStatus.specification);

            if (endpoints.length === 0) {
                setError(
                    'No endpoints were found in this documentation. Use the page that describes the endpoints and try again.'
                );
                setIsProcessing(false);
                setJobId(null);

                return;
            }

            setSpecification(jobStatus.specification);
            setDiscoveredEndpoints(endpoints);
            selectAllEndpoints();
            setIsProcessing(false);
            setJobId(null);
            nextStep();
        } else if (jobStatus.status === 'FAILED') {
            jobCompletedRef.current = true;
            setError(jobStatus.errorMessage || 'Generation failed');
            setFailedJobId(useApiConnectorWizardStore.getState().jobId);
            setIsProcessing(false);
            setJobId(null);
        } else if (jobStatus.status === 'CANCELLED') {
            jobCompletedRef.current = true;
            setIsProcessing(false);
            setJobId(null);
        }
    }, [
        jobStatus,
        nextStep,
        parseEndpointsFromSpecification,
        selectAllEndpoints,
        setDiscoveredEndpoints,
        setError,
        setFailedJobId,
        setIsProcessing,
        setJobId,
        setSpecification,
    ]);

    const isValidUrl = useCallback((urlString: string): boolean => {
        try {
            const url = new URL(urlString);

            return url.protocol === 'http:' || url.protocol === 'https:';
        } catch {
            return false;
        }
    }, []);

    const getSpecificationFilteredBySelectedEndpoints = useCallback((): string | null => {
        if (!specification) {
            return null;
        }

        if (selectedEndpointIds.length === discoveredEndpoints.length) {
            return specification;
        }

        try {
            const parsed = yamlParse(specification);
            const filteredPaths: Record<string, Record<string, unknown>> = {};

            if (parsed.paths) {
                Object.entries(parsed.paths).forEach(([path, methods]) => {
                    const pathItemFields: Record<string, unknown> = {};

                    Object.entries(methods as Record<string, unknown>).forEach(([method, operation]) => {
                        const endpointId = `${path}-${method}`;

                        if (selectedEndpointIds.includes(endpointId)) {
                            if (!filteredPaths[path]) {
                                filteredPaths[path] = {};
                            }

                            filteredPaths[path][method] = operation;
                        } else if (!OPENAPI_OPERATION_METHODS.includes(method)) {
                            pathItemFields[method] = operation;
                        }
                    });

                    if (filteredPaths[path]) {
                        Object.assign(filteredPaths[path], pathItemFields);
                    }
                });
            }

            const filteredSpec = {
                ...parsed,
                paths: filteredPaths,
            };

            return yamlStringify(filteredSpec);
        } catch (error) {
            console.error('Failed to filter specification:', error);

            return null;
        }
    }, [discoveredEndpoints.length, selectedEndpointIds, specification]);

    const handleNext = () => {
        if (currentStep === 0) {
            if (!name || !documentationUrl) {
                return;
            }

            if (!isValidUrl(documentationUrl)) {
                toast.error('Invalid URL', {description: 'Please enter a valid URL starting with http:// or https://'});

                return;
            }

            setIsProcessing(true);
            setError(undefined);
            setFailedJobId(null);

            startGenerationMutation.mutate({
                input: {
                    documentationUrl,
                    icon: icon || undefined,
                    name,
                    userPrompt: userPrompt || undefined,
                },
            });
        } else {
            nextStep();
        }
    };

    const handleSave = () => {
        if (!name || !specification) {
            return;
        }

        if (selectedEndpointIds.length === 0) {
            toast.error('No endpoints selected', {description: 'Please select at least one endpoint before saving.'});

            return;
        }

        const filteredSpecification = getSpecificationFilteredBySelectedEndpoints();

        if (!filteredSpecification) {
            toast.error('Error', {description: 'Failed to filter endpoints. Please try again.'});

            return;
        }

        importOpenApiSpecificationMutation.mutate({
            input: {
                icon: icon || undefined,
                name,
                specification: filteredSpecification,
            },
        });
    };

    const handleCancel = async () => {
        if (jobId && isProcessing) {
            try {
                await cancelGenerationMutation.mutateAsync({jobId});
            } catch (error) {
                console.error('Failed to cancel generation job:', error);

                toast.error('Failed to cancel generation', {
                    description: 'The generation job may still be running on the server. You can try again later.',
                });
            }
        }

        reset();
        void navigate(API_CONNECTORS_PATH);
    };

    const canProceed = (() => {
        if (currentStep === 0) {
            return !!name && !!documentationUrl;
        }

        if (currentStep === 1) {
            return selectedEndpointIds.length > 0;
        }

        return true;
    })();

    const isPending = importOpenApiSpecificationMutation.isPending || startGenerationMutation.isPending;

    return {
        canProceed,
        currentStep,
        handleCancel,
        handleNext,
        handleSave,
        isPending,
        isProcessing,
        previousStep,
    };
};

export default useApiConnectorAiPage;
