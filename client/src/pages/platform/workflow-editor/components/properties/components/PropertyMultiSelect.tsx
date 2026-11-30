import {MultiSelect, MultiSelectOptionType} from '@/components/MultiSelect/MultiSelect';
import RequiredMark from '@/components/RequiredMark';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Label} from '@/components/ui/label';
import {useClusterElementContext} from '@/pages/platform/workflow-editor/components/properties/ClusterElementContext';
import {useClusterElementOptionsQuery} from '@/shared/middleware/graphql';
import {GetClusterElementNodeOptionsRequest, OptionsDataSource} from '@/shared/middleware/platform/configuration';
import {
    useGetClusterElementNodeOptionsQuery,
    useGetWorkflowNodeOptionsQuery,
} from '@/shared/queries/platform/workflowNodeOptions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {PropertyAllType} from '@/shared/types';
import {CircleQuestionMarkIcon} from 'lucide-react';
import {ReactNode, useMemo} from 'react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/shallow';

import useWorkflowEditorStore from '../../../stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '../../../stores/useWorkflowNodeDetailsPanelStore';
import getFormattedDependencyKey from '../../../utils/getFormattedDependencyKey';
import {resolveMainClusterRootName} from '../../../utils/resolveClusterRootId';
import PropertyFormulaSwitch from './PropertyFormulaSwitch';

interface PropertyMultiSelectProps {
    defaultValue?: string[];
    deletePropertyButton: ReactNode;
    handleInputTypeSwitchButtonClick?: () => void;
    leadingIcon?: ReactNode;
    lookupDependsOnPaths?: Array<string>;
    lookupDependsOnValues?: Array<unknown>;
    onChange?: (value: string[]) => void;
    options?: MultiSelectOptionType[];
    optionsDataSource?: OptionsDataSource;
    path?: string;
    property: PropertyAllType;
    showInputTypeSwitchButton: boolean;
    value: string[];
    workflowId: string;
}

const PropertyMultiSelect = ({
    defaultValue,
    deletePropertyButton,
    handleInputTypeSwitchButtonClick,
    leadingIcon,
    lookupDependsOnPaths,
    lookupDependsOnValues,
    onChange,
    options,
    optionsDataSource,
    path,
    property,
    showInputTypeSwitchButton,
    value,
    workflowId,
}: PropertyMultiSelectProps) => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {currentNode, operationChangeInProgress} = useWorkflowNodeDetailsPanelStore(
        useShallow((state) => ({
            currentNode: state.currentNode,
            operationChangeInProgress: state.operationChangeInProgress,
        }))
    );

    const clusterElementContext = useClusterElementContext();

    const {rootClusterElementNodeData} = useWorkflowEditorStore(
        useShallow((state) => ({
            rootClusterElementNodeData: state.rootClusterElementNodeData,
        }))
    );

    const {description, label, name, placeholder, required} = property;
    const workflowNodeName = currentNode?.name;

    const connectionRequirementMet = useMemo(() => {
        if (currentNode?.connections?.length || currentNode?.connection) {
            return !!currentNode.connectionId;
        }

        return true;
    }, [currentNode?.connections?.length, currentNode?.connection, currentNode?.connectionId]);

    const lookupDependsOnValuesKey = getFormattedDependencyKey(lookupDependsOnValues);

    const queryOptions = useMemo(
        () => ({
            loadDependencyValueKey: lookupDependsOnValuesKey,
            request: {
                environmentId: currentEnvironmentId,
                id: workflowId,
                lookupDependsOnPaths,
                propertyName: path!,
                workflowNodeName: workflowNodeName!,
            },
        }),
        [currentEnvironmentId, lookupDependsOnPaths, lookupDependsOnValuesKey, path, workflowId, workflowNodeName]
    );

    const mainClusterRootName = resolveMainClusterRootName(currentNode, rootClusterElementNodeData);

    const clusterElementQueryOptions: {
        loadDependencyValueKey: string;
        request: GetClusterElementNodeOptionsRequest;
    } = useMemo(
        () => ({
            loadDependencyValueKey: lookupDependsOnValuesKey,
            request: {
                clusterElementType: currentNode?.clusterElementType || '',
                clusterElementWorkflowNodeName: currentNode?.workflowNodeName || '',
                environmentId: currentEnvironmentId,
                id: workflowId,
                lookupDependsOnPaths,
                propertyName: path!,
                workflowNodeName: mainClusterRootName || '',
            },
        }),
        [
            lookupDependsOnValuesKey,
            currentEnvironmentId,
            currentNode?.clusterElementType,
            currentNode?.workflowNodeName,
            workflowId,
            lookupDependsOnPaths,
            path,
            mainClusterRootName,
        ]
    );

    const queryEnabled = useMemo(
        () =>
            !!currentNode &&
            (lookupDependsOnPaths?.length
                ? lookupDependsOnValues?.every((loadDependencyValue) => !!loadDependencyValue)
                : true) &&
            !!connectionRequirementMet &&
            optionsDataSource &&
            !operationChangeInProgress,
        [
            connectionRequirementMet,
            currentNode,
            lookupDependsOnPaths?.length,
            lookupDependsOnValues,
            operationChangeInProgress,
            optionsDataSource,
        ]
    );

    const {data: optionsData, isLoading: isOptionsDataLoading} = useGetWorkflowNodeOptionsQuery(
        queryOptions,
        Boolean(queryEnabled && !currentNode?.clusterElementType)
    );

    const {data: clusterElementOptionsData, isLoading: isClusterElementOptionsDataLoading} =
        useGetClusterElementNodeOptionsQuery(
            clusterElementQueryOptions,
            Boolean(queryEnabled && currentNode?.clusterElementType)
        );

    const clusterElementInputParameters = useMemo(
        () =>
            clusterElementContext?.inputParameters
                ? Object.fromEntries(
                      Object.entries(clusterElementContext.inputParameters).filter(
                          ([, parameterValue]) =>
                              !(
                                  typeof parameterValue === 'string' &&
                                  (parameterValue.startsWith('=') || parameterValue.includes('${'))
                              )
                      )
                  )
                : undefined,
        [clusterElementContext?.inputParameters]
    );

    const clusterElementLookupDependsOnValues = useMemo(
        () =>
            clusterElementInputParameters && lookupDependsOnPaths?.length
                ? lookupDependsOnPaths.map((dependencyPath) => clusterElementInputParameters[dependencyPath])
                : undefined,
        [clusterElementInputParameters, lookupDependsOnPaths]
    );

    const clusterElementContextQueryEnabled = useMemo(() => {
        if (
            !clusterElementContext ||
            (clusterElementContext.connectionRequired === true && clusterElementContext.connectionId == null) ||
            !optionsDataSource ||
            currentNode
        ) {
            return false;
        }

        if (lookupDependsOnPaths?.length) {
            return !!clusterElementLookupDependsOnValues?.every(
                (dependencyValue) => dependencyValue !== undefined && dependencyValue !== null && dependencyValue !== ''
            );
        }

        return true;
    }, [
        clusterElementContext,
        clusterElementLookupDependsOnValues,
        currentNode,
        lookupDependsOnPaths,
        optionsDataSource,
    ]);

    const clusterElementPropertyName = name || path || '';

    const {data: contextClusterElementOptionsData, isLoading: isContextClusterElementOptionsLoading} =
        useClusterElementOptionsQuery(
            {
                clusterElementName: clusterElementContext?.clusterElementName || '',
                componentName: clusterElementContext?.componentName || '',
                componentVersion: clusterElementContext?.componentVersion || 0,
                connectionId: clusterElementContext?.connectionId,
                inputParameters: clusterElementInputParameters,
                lookupDependsOnPaths: lookupDependsOnPaths || [],
                mcpComponentId: clusterElementContext?.mcpComponentId || '',
                propertyName: clusterElementPropertyName,
            },
            {
                enabled: clusterElementContextQueryEnabled,
                queryKey: [
                    'clusterElementOptions',
                    {
                        clusterElementName: clusterElementContext?.clusterElementName,
                        componentName: clusterElementContext?.componentName,
                        componentVersion: clusterElementContext?.componentVersion,
                        connectionId: clusterElementContext?.connectionId,
                        lookupDependsOnValues: clusterElementLookupDependsOnValues,
                        mcpComponentId: clusterElementContext?.mcpComponentId,
                        propertyName: clusterElementPropertyName,
                    },
                ],
            }
        );

    const mappedOptionsData: MultiSelectOptionType[] | undefined = useMemo(() => {
        if (contextClusterElementOptionsData?.clusterElementOptions) {
            return contextClusterElementOptionsData.clusterElementOptions.map((option) => ({
                label: option.label || String(option.value ?? ''),
                value: String(option.value ?? option.label),
            }));
        }

        if (clusterElementOptionsData) {
            return clusterElementOptionsData.map((option) => ({
                ...option,
                label: option.label || '',
                value: option.value ?? option.label,
            }));
        }

        if (optionsData) {
            return optionsData.map((option) => ({
                ...option,
                label: option.label || '',
                value: option.value ?? option.label,
            }));
        }

        return undefined;
    }, [optionsData, clusterElementOptionsData, contextClusterElementOptionsData]);

    const missingConnection = useMemo(
        () =>
            currentNode?.connections?.length &&
            !currentNode.connectionId &&
            lookupDependsOnPaths?.length === 0 &&
            lookupDependsOnValues?.length === 0,
        [currentNode?.connectionId, currentNode?.connections?.length, lookupDependsOnPaths, lookupDependsOnValues]
    );

    const noOptionsAvailable = useMemo(() => {
        const hasValidLookupValues = lookupDependsOnValues?.every((value) => value !== undefined);

        if (options?.length) {
            return false;
        }

        return !lookupDependsOnValues || !hasValidLookupValues;
    }, [lookupDependsOnValues, options]);

    const dependencyMissing = useMemo(
        () => lookupDependsOnPaths?.length && lookupDependsOnValues?.every((value) => value === undefined),
        [lookupDependsOnPaths, lookupDependsOnValues]
    );

    const memoizedPlaceholder = useMemo(() => {
        if (mappedOptionsData?.length) {
            return placeholder || undefined;
        }

        const conditions = [
            {
                condition: !!missingConnection && !connectionRequirementMet && !options?.length,
                placeholder: 'Connection missing...',
            },
            {
                condition: !missingConnection && dependencyMissing,
                placeholder: `${lookupDependsOnPaths} is not defined`,
            },
            {
                condition: !!missingConnection && (!lookupDependsOnValues?.length || !lookupDependsOnPaths?.length),
                placeholder: `${lookupDependsOnPaths} is not defined`,
            },
            {
                condition: lookupDependsOnValues?.length && lookupDependsOnPaths?.length && !options?.length,
                placeholder,
            },
            {
                condition: options?.length,
                placeholder,
            },
            {
                condition: noOptionsAvailable,
                placeholder: 'No options available',
            },
        ];

        const matchingCondition = conditions.find(({condition}) => condition);

        return matchingCondition ? matchingCondition.placeholder : placeholder;
    }, [
        connectionRequirementMet,
        dependencyMissing,
        lookupDependsOnPaths,
        lookupDependsOnValues?.length,
        mappedOptionsData?.length,
        missingConnection,
        noOptionsAvailable,
        options?.length,
        placeholder,
    ]);

    const placeholderClassName = twMerge(
        leadingIcon && 'ml-9',
        (!!(lookupDependsOnValues?.length && !options?.length) || !!missingConnection || !connectionRequirementMet) &&
            'text-content-destructive-primary',
        options?.length && 'text-normal',
        lookupDependsOnValues?.length && lookupDependsOnPaths?.length && !options?.length && 'text-normal',
        dependencyMissing && 'text-content-destructive-primary'
    );

    return (
        <fieldset className="w-full space-y-1">
            {label && (
                <div className="flex w-full items-center justify-between">
                    <div className="flex items-center">
                        <Label className={twMerge(description && 'mr-1', 'gap-0 leading-normal')} htmlFor={name}>
                            {label}

                            {required && <RequiredMark />}
                        </Label>

                        {description && (
                            <Tooltip>
                                <TooltipTrigger>
                                    <CircleQuestionMarkIcon className="size-4 text-muted-foreground" />
                                </TooltipTrigger>

                                <TooltipContent>{description}</TooltipContent>
                            </Tooltip>
                        )}
                    </div>

                    <div className="flex items-center">
                        {showInputTypeSwitchButton && handleInputTypeSwitchButtonClick && (
                            <PropertyFormulaSwitch formulaMode={false} handleClick={handleInputTypeSwitchButtonClick} />
                        )}

                        {deletePropertyButton}
                    </div>
                </div>
            )}

            <MultiSelect
                defaultValue={value ?? defaultValue}
                leadingIcon={leadingIcon as ReactNode}
                onValueChange={(value) => {
                    if (onChange) {
                        onChange(value);
                    }
                }}
                options={mappedOptionsData ?? options ?? []}
                optionsLoading={
                    ((isOptionsDataLoading || isClusterElementOptionsDataLoading) && !!queryEnabled) ||
                    (isContextClusterElementOptionsLoading && clusterElementContextQueryEnabled)
                }
                placeholder={memoizedPlaceholder}
                placeholderClassName={placeholderClassName}
                value={value}
            />
        </fieldset>
    );
};

export default PropertyMultiSelect;
