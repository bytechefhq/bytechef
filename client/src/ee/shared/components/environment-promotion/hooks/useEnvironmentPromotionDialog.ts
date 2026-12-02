import {ENVIRONMENT_CONFIGS} from '@/shared/constants/environmentConfigs';
import {
    EnvironmentPromotionPreviewQuery,
    PromotionResourceType,
    useEnvironmentPromotionPreviewQuery,
    useEnvironmentsQuery,
    useLinkEnvironmentPromotionTargetMutation,
    usePromoteToEnvironmentMutation,
} from '@/shared/middleware/graphql';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {QueryClient, useQueryClient} from '@tanstack/react-query';
import {useEffect, useMemo, useRef, useState} from 'react';

export interface EnvironmentOptionI {
    id: number;
    label: string;
}

export type EnvironmentPromotionPreviewConnectionType =
    EnvironmentPromotionPreviewQuery['environmentPromotionPreview']['connections'][number];

export type EnvironmentPromotionPreviewType = EnvironmentPromotionPreviewQuery['environmentPromotionPreview'];

export type EnvironmentPromotionChangeType = EnvironmentPromotionPreviewType['changes'][number];

export type EnvironmentPromotionLinkCandidateType = EnvironmentPromotionPreviewType['linkCandidates'][number];

export const KEEP_EXISTING_CONNECTIONS_VALUE = 'KEEP_EXISTING';

export const PROMOTION_PREVIEW_STALE_MESSAGE = 'The target changed since the preview. Review the changes again.';

const ENVIRONMENT_PROMOTION_ERROR_ENTITY_CLASS = 'EnvironmentPromotionErrorType';

const PROMOTION_PREVIEW_STALE_ERROR_KEY = 107;

const CONNECTION_MAPPING_PARAMETER_PREFIX = 'connectionMapping:';

const RESOURCE_TYPES_WITH_MAPPINGS_IN_PREVIEW: PromotionResourceType[] = [PromotionResourceType.AppInstance];

export const isPromotionPreviewStaleError = (error: unknown): boolean =>
    error instanceof GraphQLResponseError &&
    error.extensions?.entityClass === ENVIRONMENT_PROMOTION_ERROR_ENTITY_CLASS &&
    error.extensions?.errorKey === PROMOTION_PREVIEW_STALE_ERROR_KEY;

export const hasSeveralExistingTargetConnections = (connection: EnvironmentPromotionPreviewConnectionType): boolean =>
    connection.existingTargetConnectionIds.length > 1;

export const countDestructiveChanges = (preview: EnvironmentPromotionPreviewType | undefined): number => {
    if (!preview) {
        return 0;
    }

    return preview.changes.filter((change) => change.destructive).length;
};

export interface UseEnvironmentPromotionDialogProps {
    parameters?: Record<string, string>;
    resourceType: PromotionResourceType;
    sourceEnvironmentId: number;
    sourceId: string;
}

export const computeDefaultTargetEnvironmentId = (
    environmentIds: number[],
    sourceEnvironmentId: number
): number | undefined => {
    if (environmentIds.length === 0) {
        return undefined;
    }

    const sortedEnvironmentIds = [...environmentIds].sort(
        (firstEnvironmentId, secondEnvironmentId) => firstEnvironmentId - secondEnvironmentId
    );

    const sourceIndex = sortedEnvironmentIds.indexOf(sourceEnvironmentId);

    if (sourceIndex === -1) {
        return sortedEnvironmentIds[0];
    }

    for (let offset = 1; offset <= sortedEnvironmentIds.length; offset++) {
        const candidateId = sortedEnvironmentIds[(sourceIndex + offset) % sortedEnvironmentIds.length];

        if (candidateId !== sourceEnvironmentId) {
            return candidateId;
        }
    }

    return undefined;
};

const toPromotionParameters = (
    parameters: Record<string, string>,
    connectionMappings: Record<string, string | undefined>
): {key: string; value: string}[] | undefined => {
    const promotionParameters = [
        ...Object.entries(parameters).map(([key, value]) => ({key, value})),
        ...Object.entries(connectionMappings)
            .filter((entry): entry is [string, string] => entry[1] != null)
            .sort(([firstSourceId], [secondSourceId]) => firstSourceId.localeCompare(secondSourceId))
            .map(([sourceConnectionId, targetConnectionId]) => ({
                key: `${CONNECTION_MAPPING_PARAMETER_PREFIX}${sourceConnectionId}`,
                value: targetConnectionId,
            })),
    ];

    return promotionParameters.length > 0 ? promotionParameters : undefined;
};

const removeEnvironmentPromotionPreviewQueries = (
    queryClient: QueryClient,
    {resourceType, sourceEnvironmentId, sourceId}: UseEnvironmentPromotionDialogProps
) =>
    queryClient.removeQueries({
        queryKey: [
            'environmentPromotionPreview',
            {resourceType, sourceEnvironmentId: sourceEnvironmentId.toString(), sourceId},
        ],
    });

export function useEnvironmentPromotionDialog({
    parameters,
    resourceType,
    sourceEnvironmentId,
    sourceId,
}: UseEnvironmentPromotionDialogProps) {
    const [acknowledgedResetKey, setAcknowledgedResetKey] = useState<string | undefined>(undefined);
    const [isPreviewStale, setPreviewStale] = useState(false);
    const [isReturnToReviewPending, setReturnToReviewPending] = useState(false);
    const [appliedPreviewMappingsKey, setAppliedPreviewMappingsKey] = useState('');
    const [mappings, setMappings] = useState<Record<string, string | undefined>>({});
    const [previewMappings, setPreviewMappings] = useState<Record<string, string | undefined>>({});
    const [settledPreviewHash, setSettledPreviewHash] = useState('');
    const [targetEnvironmentId, setTargetEnvironmentId] = useState<number | undefined>(undefined);

    const previousWizardResetKeyRef = useRef<string | undefined>(undefined);

    const queryClient = useQueryClient();

    const {data: environmentsData} = useEnvironmentsQuery();

    const linkTargetMutation = useLinkEnvironmentPromotionTargetMutation();

    const promoteMutation = usePromoteToEnvironmentMutation();

    const targetEnvironmentOptions = useMemo<EnvironmentOptionI[]>(() => {
        if (!environmentsData?.environments) {
            return [];
        }

        return environmentsData.environments.reduce<EnvironmentOptionI[]>((options, environment) => {
            if (environment?.id == null || +environment.id === sourceEnvironmentId) {
                return options;
            }

            const id = +environment.id;

            options.push({id, label: ENVIRONMENT_CONFIGS[id]?.label ?? environment.name});

            return options;
        }, []);
    }, [environmentsData?.environments, sourceEnvironmentId]);

    const hasMappingsInPreview = RESOURCE_TYPES_WITH_MAPPINGS_IN_PREVIEW.includes(resourceType);

    const parametersKey = JSON.stringify(parameters ?? {});

    const previewMappingsKey = JSON.stringify(
        Object.entries(previewMappings)
            .filter((entry) => entry[1] != null)
            .sort(([firstSourceId], [secondSourceId]) => firstSourceId.localeCompare(secondSourceId))
    );

    const previewParameters = toPromotionParameters(parameters ?? {}, hasMappingsInPreview ? previewMappings : {});

    const previewQueryResult = useEnvironmentPromotionPreviewQuery(
        {
            parameters: previewParameters,
            resourceType,
            sourceEnvironmentId: sourceEnvironmentId.toString(),
            sourceId,
            targetEnvironmentId: targetEnvironmentId ?? 0,
        },
        {
            enabled: targetEnvironmentId != null,
            placeholderData: hasMappingsInPreview
                ? (previousData, previousQuery) =>
                      (previousQuery?.queryKey[1] as {targetEnvironmentId?: number | string} | undefined)
                          ?.targetEnvironmentId === (targetEnvironmentId ?? 0)
                          ? previousData
                          : undefined
                : undefined,
            refetchOnReconnect: false,
            refetchOnWindowFocus: false,
            staleTime: Infinity,
        }
    );

    const preview = previewQueryResult.data?.environmentPromotionPreview;

    const destructiveChangeCount = countDestructiveChanges(preview);

    const previewHash = preview?.destructiveChangesHash || '';

    const isPreviewCurrent = !previewQueryResult.isPlaceholderData && !previewQueryResult.isFetching;

    if (hasMappingsInPreview && preview && isPreviewCurrent) {
        if (appliedPreviewMappingsKey !== previewMappingsKey) {
            setAppliedPreviewMappingsKey(previewMappingsKey);
        } else if (settledPreviewHash !== previewHash) {
            setSettledPreviewHash(previewHash);
        }
    }

    const wizardResetKey = `${targetEnvironmentId}:${hasMappingsInPreview ? settledPreviewHash : previewHash}`;

    const acknowledgementKey = `${targetEnvironmentId}:${previewHash}:${parametersKey}:${previewMappingsKey}`;

    const isDestructiveAcknowledged = acknowledgedResetKey === acknowledgementKey;

    const targetEnvironmentLabel = useMemo(() => {
        if (targetEnvironmentId == null) {
            return '';
        }

        const targetEnvironmentOption = targetEnvironmentOptions.find((option) => option.id === targetEnvironmentId);

        return (
            ENVIRONMENT_CONFIGS[targetEnvironmentId]?.label ||
            targetEnvironmentOption?.label ||
            `environment ${targetEnvironmentId}`
        );
    }, [targetEnvironmentId, targetEnvironmentOptions]);

    const targetCandidateIdsBySourceConnectionId = useMemo(
        () =>
            (preview?.connections ?? []).reduce<Record<string, string[]>>((nextCandidateIds, connection) => {
                nextCandidateIds[connection.sourceConnectionId] = connection.targetCandidates.map(
                    (targetCandidate) => targetCandidate.connectionId
                );

                return nextCandidateIds;
            }, {}),
        [preview]
    );

    const suggestedMappings = useMemo(
        () =>
            (preview?.connections ?? []).reduce<Record<string, string | undefined>>((nextMappings, connection) => {
                nextMappings[connection.sourceConnectionId] = hasSeveralExistingTargetConnections(connection)
                    ? KEEP_EXISTING_CONNECTIONS_VALUE
                    : (connection.suggestedTargetConnectionId ?? undefined);

                return nextMappings;
            }, {}),
        [preview]
    );

    const unresolvedConnectionCount = useMemo(
        () => Object.values(mappings).filter((targetConnectionId) => targetConnectionId == null).length,
        [mappings]
    );

    const handleTargetConnectionIdChange = (sourceConnectionId: string, targetConnectionId: string | undefined) => {
        setMappings((currentMappings) => ({
            ...currentMappings,
            [sourceConnectionId]: targetConnectionId,
        }));

        if (hasMappingsInPreview) {
            setPreviewMappings((currentPreviewMappings) => ({
                ...currentPreviewMappings,
                [sourceConnectionId]:
                    targetConnectionId === KEEP_EXISTING_CONNECTIONS_VALUE ? undefined : targetConnectionId,
            }));
        }
    };

    const handleTargetEnvironmentIdChange = (nextTargetEnvironmentId: number) => {
        setPreviewStale(false);
        setReturnToReviewPending(false);
        setAppliedPreviewMappingsKey('');
        setPreviewMappings({});
        setSettledPreviewHash('');
        setTargetEnvironmentId(nextTargetEnvironmentId);
    };

    const completeReturnToReview = () => setReturnToReviewPending(false);

    const handleLinkTarget = async (targetId: string) => {
        await linkTargetMutation.mutateAsync({
            input: {resourceType, sourceEnvironmentId: sourceEnvironmentId.toString(), sourceId, targetId},
        });

        await previewQueryResult.refetch();
    };

    const setDestructiveAcknowledged = (value: boolean) =>
        setAcknowledgedResetKey(value ? acknowledgementKey : undefined);

    const handlePromote = async () => {
        if (targetEnvironmentId == null) {
            return undefined;
        }

        setPreviewStale(false);
        setReturnToReviewPending(false);

        const connectionMappings = Object.entries(mappings)
            .filter(
                (entry): entry is [string, string] =>
                    entry[1] != null && (targetCandidateIdsBySourceConnectionId[entry[0]] ?? []).includes(entry[1])
            )
            .map(([sourceConnectionId, targetConnectionId]) => ({sourceConnectionId, targetConnectionId}));

        try {
            const {promoteToEnvironment} = await promoteMutation.mutateAsync({
                input: {
                    connectionMappings,
                    expectedDestructiveChangesHash: preview?.destructiveChangesHash,
                    parameters: toPromotionParameters(
                        parameters ?? {},
                        hasMappingsInPreview
                            ? Object.fromEntries(
                                  connectionMappings.map((connectionMapping) => [
                                      connectionMapping.sourceConnectionId,
                                      connectionMapping.targetConnectionId,
                                  ])
                              )
                            : {}
                    ),
                    resourceType,
                    sourceEnvironmentId: sourceEnvironmentId.toString(),
                    sourceId,
                    targetEnvironmentId: targetEnvironmentId.toString(),
                },
            });

            removeEnvironmentPromotionPreviewQueries(queryClient, {resourceType, sourceEnvironmentId, sourceId});

            return promoteToEnvironment;
        } catch (error) {
            if (isPromotionPreviewStaleError(error)) {
                setPreviewStale(true);
                setReturnToReviewPending(true);

                void previewQueryResult.refetch();
            }

            throw error;
        }
    };

    useEffect(() => {
        if (targetEnvironmentId != null || !environmentsData?.environments?.length) {
            return;
        }

        const environmentIds = environmentsData.environments
            .filter((environment): environment is {id: string; name: string} => environment != null)
            .map((environment) => +environment.id);

        const defaultTargetEnvironmentId = computeDefaultTargetEnvironmentId(environmentIds, sourceEnvironmentId);

        if (defaultTargetEnvironmentId != null) {
            setTargetEnvironmentId(defaultTargetEnvironmentId);
        }
    }, [environmentsData?.environments, sourceEnvironmentId, targetEnvironmentId]);

    useEffect(
        () => () =>
            removeEnvironmentPromotionPreviewQueries(queryClient, {resourceType, sourceEnvironmentId, sourceId}),
        [queryClient, resourceType, sourceEnvironmentId, sourceId]
    );

    useEffect(() => {
        const mappingResetKey = hasMappingsInPreview ? `${targetEnvironmentId}` : wizardResetKey;

        if (previousWizardResetKeyRef.current === mappingResetKey) {
            if (hasMappingsInPreview) {
                setMappings((currentMappings) => ({...suggestedMappings, ...currentMappings}));
            }

            return;
        }

        previousWizardResetKeyRef.current = mappingResetKey;

        setMappings(suggestedMappings);
    }, [hasMappingsInPreview, suggestedMappings, targetEnvironmentId, wizardResetKey]);

    return {
        completeReturnToReview,
        destructiveChangeCount,
        handleLinkTarget,
        handlePromote,
        handleTargetConnectionIdChange,
        handleTargetEnvironmentIdChange,
        isDestructiveAcknowledged,
        isLinkTargetPending: linkTargetMutation.isPending,
        isPreviewError: previewQueryResult.isError,
        isPreviewFetching: previewQueryResult.isFetching,
        isPreviewLoading: previewQueryResult.isLoading,
        isPreviewStale,
        isPromotePending: promoteMutation.isPending,
        isReturnToReviewPending,
        mappings,
        preview,
        previewError: previewQueryResult.error,
        setDestructiveAcknowledged,
        targetEnvironmentId,
        targetEnvironmentLabel,
        targetEnvironmentOptions,
        unresolvedConnectionCount,
        wizardResetKey,
    };
}
