import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import useListItemDetailsSheet from '@/shared/components/list-item-details-sheet/hooks/useListItemDetailsSheet';
import {ApiConnectorEndpoint, useApiConnectorsQuery} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect, useMemo} from 'react';
import {toast} from 'sonner';
import {parse as yamlParse, stringify as yamlStringify} from 'yaml';

import {useEndpointDetailPanelStore} from '../../stores/useEndpointDetailPanelStore';

interface UseApiConnectorEndpointDetailPanelI {
    apiConnectorName: string | undefined;
    calculateEditorHeight: (content: string | null) => string;
    copilotEnabled: boolean;
    copilotPanelOpen: boolean;
    editorOptions: {
        automaticLayout: boolean;
        folding: boolean;
        lineNumbers: 'on';
        minimap: {enabled: boolean};
        readOnly: boolean;
        scrollBeyondLastLine: boolean;
        wordWrap: 'on';
    };
    endpointRemoved: boolean;
    endpointYaml: string | null;
    handleCopilotClick: () => void;
    handleCopilotClose: () => void;
    handleOpenChange: (open: boolean) => void;
    isOpen: boolean;
    selectedEndpoint: ApiConnectorEndpoint | undefined;
    specification: string | undefined;
}

export default function useApiConnectorEndpointDetailPanel(): UseApiConnectorEndpointDetailPanelI {
    const {
        apiConnectorId,
        apiConnectorName: openedApiConnectorName,
        closePanel,
        isOpen,
        selectedEndpoint: openedEndpoint,
        specification: openedSpecification,
    } = useEndpointDetailPanelStore();

    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const queryClient = useQueryClient();

    const {data: apiConnectorsData} = useApiConnectorsQuery({}, {enabled: isOpen});

    const apiConnector = apiConnectorsData?.apiConnectors?.find(
        (currentApiConnector) => currentApiConnector?.id === apiConnectorId
    );

    const currentEndpoint = apiConnector?.endpoints?.find(
        (endpoint) => endpoint?.path === openedEndpoint?.path && endpoint?.httpMethod === openedEndpoint?.httpMethod
    );

    const endpointRemoved = !!apiConnectorsData && !currentEndpoint;
    const selectedEndpoint = currentEndpoint ?? openedEndpoint;

    const apiConnectorName = apiConnector?.name ?? openedApiConnectorName;
    const specification = apiConnector?.specification ?? openedSpecification;

    const copilotParameters = useMemo(
        () => ({
            apiConnectorId,
            httpMethod: openedEndpoint?.httpMethod ?? undefined,
            path: openedEndpoint?.path ?? undefined,
        }),
        [apiConnectorId, openedEndpoint]
    );

    const handlePanelOpenChange = useCallback(
        (open: boolean) => {
            if (!open) {
                closePanel();
            }
        },
        [closePanel]
    );

    const {copilotEnabled, copilotPanelOpen, handleCopilotClick, handleCopilotClose, handleOpenChange} =
        useListItemDetailsSheet({
            copilotParameters,
            copilotSource: Source.API_CONNECTOR,
            onOpenChange: handlePanelOpenChange,
        });

    const extractEndpointSpec = useCallback(() => {
        if (!specification || !selectedEndpoint) {
            return null;
        }

        const path = selectedEndpoint.path;
        const method = selectedEndpoint.httpMethod?.toLowerCase();

        if (!path || !method) {
            return specification;
        }

        try {
            const parsedSpec = yamlParse(specification);

            if (!parsedSpec.paths?.[path]?.[method]) {
                return null;
            }

            const endpointSpec = {
                info: parsedSpec.info,
                openapi: parsedSpec.openapi,
                paths: {
                    [path]: {
                        [method]: parsedSpec.paths[path][method],
                    },
                },
                servers: parsedSpec.servers,
            };

            return yamlStringify(endpointSpec);
        } catch (error) {
            console.error('Failed to parse YAML specification when extracting endpoint spec:', error);

            toast.error('Failed to parse specification', {
                description: 'Could not extract endpoint details. Showing full specification instead.',
            });

            return specification;
        }
    }, [selectedEndpoint, specification]);

    const endpointYaml = useMemo(() => extractEndpointSpec(), [extractEndpointSpec]);

    const editorOptions = useMemo(
        () => ({
            automaticLayout: true,
            folding: true,
            lineNumbers: 'on' as const,
            minimap: {enabled: false},
            readOnly: true,
            scrollBeyondLastLine: false,
            wordWrap: 'on' as const,
        }),
        []
    );

    const calculateEditorHeight = useCallback((content: string | null) => {
        if (!content) {
            return '200px';
        }

        const lineCount = content.split('\n').length;
        const lineHeight = 19;
        const minHeight = 200;
        const maxHeight = 500;
        const calculatedHeight = Math.min(Math.max(lineCount * lineHeight, minHeight), maxHeight);

        return `${calculatedHeight}px`;
    }, []);

    useEffect(() => {
        return registerPostTurn(Source.API_CONNECTOR, () => {
            void queryClient.invalidateQueries({queryKey: ['apiConnectors']});
        });
    }, [queryClient, registerPostTurn]);

    return {
        apiConnectorName,
        calculateEditorHeight,
        copilotEnabled,
        copilotPanelOpen,
        editorOptions,
        endpointRemoved,
        endpointYaml,
        handleCopilotClick,
        handleCopilotClose,
        handleOpenChange,
        isOpen,
        selectedEndpoint,
        specification,
    };
}
