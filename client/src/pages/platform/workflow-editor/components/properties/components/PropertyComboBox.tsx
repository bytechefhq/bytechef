import Button from '@/components/Button/Button';
import LoadingIcon from '@/components/LoadingIcon';
import RequiredMark from '@/components/RequiredMark';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Command, CommandEmpty, CommandGroup, CommandInput, CommandItem, CommandList} from '@/components/ui/command';
import {Label} from '@/components/ui/label';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import {useClusterElementContext} from '@/pages/platform/workflow-editor/components/properties/ClusterElementContext';
import useClusterElementContextOptionsQuery from '@/pages/platform/workflow-editor/components/properties/hooks/useClusterElementContextOptionsQuery';
import {ERROR_MESSAGES} from '@/shared/errorMessages';
import {
    WorkflowNodeOptionKeys,
    useGetClusterElementNodeOptionsQuery,
    useGetWorkflowNodeOptionsQuery,
} from '@/shared/queries/platform/workflowNodeOptions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {CheckIcon, ChevronsUpDownIcon, CircleQuestionMarkIcon} from 'lucide-react';
import {FocusEventHandler, KeyboardEvent, ReactNode, useCallback, useEffect, useMemo, useState} from 'react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';
import {useDebouncedCallback} from 'use-debounce';
import {useShallow} from 'zustand/shallow';

import useWorkflowEditorStore from '../../../stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '../../../stores/useWorkflowNodeDetailsPanelStore';
import getFormattedDependencyKey from '../../../utils/getFormattedDependencyKey';
import {resolveMainClusterRootName} from '../../../utils/resolveClusterRootId';
import PropertyFormulaSwitch from './PropertyFormulaSwitch';
import PropertyInput from './property-input/PropertyInput';

import type {
    GetClusterElementNodeOptionsRequest,
    GetWorkflowNodeOptionsRequest,
    Option,
    OptionsDataSource,
} from '@/shared/middleware/platform/configuration';

type ComboBoxItemType = {
    description?: string;
    icon?: string;
    label: string | ReactNode;
    /* eslint-disable @typescript-eslint/no-explicit-any */
    value: any;
    [key: string]: unknown;
};

interface PropertyComboBoxProps {
    arrayIndex?: number;
    defaultValue?: string;
    deletePropertyButton?: ReactNode;
    description?: string;
    dynamicSwitch?: ReactNode;
    error?: boolean;
    errorMessage?: string;
    handleInputTypeSwitchButtonClick?: () => void;
    label?: string;
    lookupDependsOnPaths?: Array<string>;
    lookupDependsOnValues?: Array<unknown>;
    leadingIcon?: ReactNode;
    name?: string;
    onBlur?: FocusEventHandler;
    onLoadedOptionsChange?: (optionValues: Array<string> | undefined) => void;
    onTriggerKeyDown?: (event: KeyboardEvent<HTMLElement>) => void;
    onValueChange?: (value: string) => void;
    options: Array<Option>;
    optionsDataSource?: OptionsDataSource;
    optionsLoadedDynamically?: boolean;
    path?: string;
    placeholder?: string;
    /**
     * Leaf component-property name used by the cluster-element options query, distinct from {@link path} (form binding
     * path) and {@link name} (form Controller name). Required when the form's {@code controlPath} includes prefixes
     * that aren't part of the component's property tree — e.g. {@code "entityParameters.0"} in
     * {@code AddContextSourceDialog}. Without this, the server's {@code getClusterElementProperty} lookup receives the
     * full form path and fails with {@code No value present}.
     */
    propertyName?: string;
    required?: boolean;
    showInputTypeSwitchButton?: boolean;
    /* eslint-disable @typescript-eslint/no-explicit-any */
    value?: any;
    workflowId: string;
    workflowNodeName: string;
}

const PropertyComboBox = ({
    arrayIndex,
    defaultValue,
    deletePropertyButton,
    description,
    dynamicSwitch,
    error,
    errorMessage,
    handleInputTypeSwitchButtonClick,
    label,
    leadingIcon,
    lookupDependsOnPaths,
    lookupDependsOnValues,
    name,
    onBlur,
    onLoadedOptionsChange,
    onTriggerKeyDown,
    onValueChange,
    options: initialOptions,
    optionsDataSource,
    optionsLoadedDynamically,
    path: initialPath,
    placeholder = 'Select...',
    propertyName,
    required,
    showInputTypeSwitchButton,
    value: initialValue,
    workflowId,
    workflowNodeName,
}: PropertyComboBoxProps) => {
    const [open, setOpen] = useState(false);
    const [value, setValue] = useState(initialValue != null ? initialValue.toString() : defaultValue);
    const [inputValue, setInputValue] = useState('');

    const clusterElementContext = useClusterElementContext();

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {currentNode, operationChangeInProgress} = useWorkflowNodeDetailsPanelStore(
        useShallow((state) => ({
            currentNode: state.currentNode,
            operationChangeInProgress: state.operationChangeInProgress,
        }))
    );

    const rootClusterElementNodeData = useWorkflowEditorStore((state) => state.rootClusterElementNodeData);

    const path = useMemo(() => {
        let updatedPath = initialPath;
        if (updatedPath) {
            updatedPath = updatedPath.replace('parameters.', '').replace('parameters', '');

            if (updatedPath.endsWith(`_${arrayIndex}`)) {
                updatedPath = updatedPath.substring(0, updatedPath.lastIndexOf('.')) + `[${arrayIndex}]`;
            }
        } else {
            updatedPath = name;
        }

        return updatedPath;
    }, [initialPath, name, arrayIndex]);

    const connectionRequirementMet = useMemo(() => {
        if (currentNode?.connections?.length || currentNode?.connection) {
            return !!currentNode.connectionId;
        }

        return true;
    }, [currentNode?.connections?.length, currentNode?.connection, currentNode?.connectionId]);

    const lookupDependsOnValuesKey = getFormattedDependencyKey(lookupDependsOnValues);

    const connectionIdKey = currentNode?.connectionId?.toString() ?? '';

    const queryOptions: {
        loadDependencyValueKey: string;
        request: GetWorkflowNodeOptionsRequest;
    } = useMemo(
        () => ({
            loadDependencyValueKey: connectionIdKey
                ? `${lookupDependsOnValuesKey}_${connectionIdKey}`
                : lookupDependsOnValuesKey,
            request: {
                environmentId: currentEnvironmentId,
                id: workflowId,
                lookupDependsOnPaths,
                propertyName: path!,
                searchText: inputValue.length >= 3 ? inputValue : undefined,
                workflowNodeName,
            },
        }),
        [
            connectionIdKey,
            currentEnvironmentId,
            inputValue,
            lookupDependsOnPaths,
            lookupDependsOnValuesKey,
            path,
            workflowId,
            workflowNodeName,
        ]
    );

    const mainClusterRootName = resolveMainClusterRootName(currentNode, rootClusterElementNodeData);

    const clusterElementQueryOptions: {
        loadDependencyValueKey: string;
        request: GetClusterElementNodeOptionsRequest;
    } = useMemo(
        () => ({
            loadDependencyValueKey: connectionIdKey
                ? `${lookupDependsOnValuesKey}_${connectionIdKey}`
                : lookupDependsOnValuesKey,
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
            connectionIdKey,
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

    const {
        data: workflowNodeOptions,
        isLoading,
        isRefetching,
        refetch: refetchWorkflowNodeOptions,
    } = useGetWorkflowNodeOptionsQuery(queryOptions, Boolean(queryEnabled && !currentNode?.clusterElementType));

    const {
        data: clusterElementNodeOptions,
        isLoading: isClusterElementNodeOptionsLoading,
        isRefetching: isClusterElementNodeOptionsRefetching,
    } = useGetClusterElementNodeOptionsQuery(
        clusterElementQueryOptions,
        Boolean(queryEnabled && currentNode?.clusterElementType)
    );

    const clusterElementInputParameters = clusterElementContext?.inputParameters
        ? Object.fromEntries(
              Object.entries(clusterElementContext.inputParameters).filter(
                  ([, parameterValue]) =>
                      !(
                          typeof parameterValue === 'string' &&
                          (parameterValue.startsWith('=') || parameterValue.includes('${'))
                      )
              )
          )
        : undefined;

    const clusterElementLookupDependsOnValues =
        clusterElementInputParameters && lookupDependsOnPaths?.length
            ? lookupDependsOnPaths.map((dependencyPath) => clusterElementInputParameters[dependencyPath])
            : undefined;

    const clusterElementContextQueryEnabled = useMemo(() => {
        if (
            !clusterElementContext ||
            (clusterElementContext.connectionRequired === true && clusterElementContext.connectionId == null) ||
            !optionsDataSource ||
            currentNode
        ) {
            return false;
        }

        if (lookupDependsOnPaths?.length && clusterElementLookupDependsOnValues) {
            return clusterElementLookupDependsOnValues.every(
                (dependencyValue) => dependencyValue !== undefined && dependencyValue !== null && dependencyValue !== ''
            );
        }

        return true;
    }, [
        currentNode,
        lookupDependsOnPaths,
        clusterElementLookupDependsOnValues,
        clusterElementContext,
        optionsDataSource,
    ]);

    // propertyName for the server query is the cluster-element property's leaf name. Fall back to path/name only when
    // an explicit propertyName isn't provided — those are form-binding paths, which can include controlPath prefixes
    // (e.g. "entityParameters.0.baseId") that the server's getClusterElementProperty lookup rejects.
    const clusterElementPropertyName = propertyName ?? path ?? name ?? '';

    const {data: clusterElementOptions, isLoading: isClusterElementOptionsLoading} =
        useClusterElementContextOptionsQuery({
            clusterElementContext,
            enabled: clusterElementContextQueryEnabled,
            inputParameters: clusterElementInputParameters,
            lookupDependsOnPaths,
            lookupDependsOnValues: clusterElementLookupDependsOnValues,
            propertyName: clusterElementPropertyName,
        });

    const options = useMemo(() => {
        if (workflowNodeOptions) {
            return workflowNodeOptions.map((option) => ({
                description: option.description,
                label: option.label ?? option.value,
                value: option.value.toString(),
            }));
        } else if (clusterElementNodeOptions) {
            return clusterElementNodeOptions.map((option) => ({
                description: option.description,
                label: option.label ?? option.value,
                value: option.value.toString(),
            }));
        } else if (clusterElementOptions?.clusterElementOptions) {
            return clusterElementOptions.clusterElementOptions.map((option) => ({
                description: option.description,
                label: option.label ?? option.value,
                value: String(option.value),
            }));
        }

        return initialOptions.map((option) => ({
            ...option,
            value: option.value?.toString() || '',
        }));
    }, [workflowNodeOptions, clusterElementNodeOptions, clusterElementOptions, initialOptions]);

    const refetchingWithoutOptions = (isRefetching || isClusterElementNodeOptionsRefetching) && !options.length;

    const currentOption = useMemo(
        () => (options as Array<ComboBoxItemType>)?.find((option) => String(option.value) === String(value)),
        [options, value]
    );

    const unknownOptionValue = useMemo(() => {
        const hasStaticOptions = !optionsDataSource && !optionsLoadedDynamically && options.length > 0;

        if (!hasStaticOptions || currentOption || value == null || value === '') {
            return undefined;
        }

        const stringValue = String(value);

        if (stringValue.startsWith('=') || stringValue.includes('${')) {
            return undefined;
        }

        return stringValue;
    }, [currentOption, options.length, optionsDataSource, optionsLoadedDynamically, value]);

    const defaultOptionLabel = useMemo(() => {
        if (defaultValue === undefined || defaultValue === null || defaultValue === '') {
            return undefined;
        }

        const defaultOption = (options as Array<ComboBoxItemType>)?.find(
            (option) => String(option.value) === String(defaultValue)
        );

        return typeof defaultOption?.label === 'string' ? defaultOption.label : String(defaultValue);
    }, [defaultValue, options]);

    const missingConnection = useMemo(
        () =>
            currentNode?.connections?.length &&
            !currentNode.connectionId &&
            lookupDependsOnPaths?.length === 0 &&
            lookupDependsOnValues?.length === 0,
        [currentNode?.connectionId, currentNode?.connections?.length, lookupDependsOnPaths, lookupDependsOnValues]
    );

    const noOptionsAvailable = useMemo(() => {
        if (options.length) {
            return false;
        }

        if (clusterElementContextQueryEnabled) {
            return false;
        }

        const hasValidLookupValues = lookupDependsOnValues?.every((value) => value !== undefined);

        return !lookupDependsOnValues || !hasValidLookupValues;
    }, [lookupDependsOnValues, clusterElementContextQueryEnabled, options]);

    const dependencyMissing = useMemo(
        () => lookupDependsOnPaths?.length && lookupDependsOnValues?.some((value) => value === undefined),
        [lookupDependsOnPaths, lookupDependsOnValues]
    );

    const memoizedPlaceholder = useMemo(() => {
        const conditions = [
            {
                condition: !!missingConnection && !connectionRequirementMet && !options.length,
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
                condition: lookupDependsOnValues?.length && lookupDependsOnPaths?.length && !options.length,
                placeholder: placeholder,
            },
            {
                condition: options.length,
                placeholder: placeholder,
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
        missingConnection,
        noOptionsAvailable,
        options.length,
        placeholder,
    ]);

    const placeholderClassName = twMerge(
        leadingIcon && 'ml-9',
        (!!(lookupDependsOnValues?.length && !options.length) || !!missingConnection || !connectionRequirementMet) &&
            'text-content-destructive-primary',
        options.length && 'text-normal',
        lookupDependsOnValues?.length && lookupDependsOnPaths?.length && !options.length && 'text-normal',
        dependencyMissing && 'text-content-destructive-primary'
    );

    const handleValueChange = useCallback(
        (value: string) => {
            setOpen(false);

            setValue(value);

            if (onValueChange) {
                onValueChange(value);
            }
        },
        [onValueChange]
    );

    const handleInputValueChange = useDebouncedCallback((value: string) => {
        setInputValue(value);
    }, 300);

    const queryClient = useQueryClient();

    useEffect(() => {
        if (initialValue != null) {
            setValue(initialValue.toString());
        }
    }, [initialValue]);

    useEffect(() => {
        if (!onLoadedOptionsChange) {
            return;
        }

        const hasLoadedOptions =
            !!optionsDataSource &&
            !!(workflowNodeOptions || clusterElementNodeOptions || clusterElementOptions?.clusterElementOptions);

        onLoadedOptionsChange(hasLoadedOptions ? options.map((option) => String(option.value)) : undefined);
    }, [
        clusterElementNodeOptions,
        clusterElementOptions,
        onLoadedOptionsChange,
        options,
        optionsDataSource,
        workflowNodeOptions,
    ]);

    useEffect(() => {
        if (!optionsLoadedDynamically) {
            return;
        }

        if (inputValue.length < 3) {
            return;
        }

        void queryClient.invalidateQueries({
            queryKey: WorkflowNodeOptionKeys.propertyWorkflowNodeOptions(
                queryOptions.request,
                queryOptions.loadDependencyValueKey
            ),
        });
    }, [
        inputValue,
        optionsLoadedDynamically,
        queryClient,
        queryOptions.loadDependencyValueKey,
        queryOptions.request,
        refetchWorkflowNodeOptions,
        workflowNodeOptions,
    ]);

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

                    <div className="flex items-center gap-1">
                        {dynamicSwitch}

                        {showInputTypeSwitchButton && handleInputTypeSwitchButtonClick && (
                            <PropertyFormulaSwitch formulaMode={false} handleClick={handleInputTypeSwitchButtonClick} />
                        )}

                        {deletePropertyButton}
                    </div>
                </div>
            )}

            <Popover modal onOpenChange={setOpen} open={open}>
                {optionsLoadedDynamically && name && (
                    <PopoverTrigger aria-label={`Select options for property ${label ?? name}`} asChild onBlur={onBlur}>
                        <PropertyInput
                            error={error}
                            errorMessage={errorMessage}
                            leadingIcon={leadingIcon}
                            name={name}
                            onChange={(event) => handleInputValueChange(event.target.value)}
                            placeholder="Foo..."
                            required={required}
                            type="text"
                            value={inputValue}
                        />
                    </PopoverTrigger>
                )}

                {!optionsLoadedDynamically && (
                    <PopoverTrigger aria-label={`Select options for property ${label ?? name}`} asChild onBlur={onBlur}>
                        <Button
                            aria-expanded={open}
                            className={twMerge(
                                'relative h-auto min-h-9 w-full justify-between py-1.5 font-normal whitespace-normal',
                                showInputTypeSwitchButton && 'mt-0',
                                (error || unknownOptionValue) &&
                                    'border-stroke-destructive-secondary ring-[3px] ring-stroke-destructive-secondary focus-visible:border-stroke-destructive-secondary focus-visible:ring-stroke-destructive-secondary'
                            )}
                            disabled={
                                !options.length &&
                                (isRefetching ||
                                    isClusterElementNodeOptionsRefetching ||
                                    noOptionsAvailable ||
                                    !!missingConnection ||
                                    !connectionRequirementMet)
                            }
                            name={name}
                            onKeyDown={onTriggerKeyDown}
                            role="combobox"
                            variant="outline"
                        >
                            {leadingIcon && (
                                <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center rounded-l-md bg-surface-neutral-secondary px-3">
                                    {leadingIcon}
                                </div>
                            )}

                            {lookupDependsOnValues && refetchingWithoutOptions && !currentOption?.label && (
                                <span className={twMerge('flex items-center', leadingIcon && 'ml-9')}>
                                    <LoadingIcon /> Refetching...
                                </span>
                            )}

                            {(lookupDependsOnValues && (isLoading || isClusterElementNodeOptionsLoading)) ||
                            isClusterElementOptionsLoading ? (
                                <span className={twMerge('flex items-center', leadingIcon && 'ml-9')}>
                                    <LoadingIcon /> Loading...
                                </span>
                            ) : null}

                            {((lookupDependsOnValues &&
                                !(isLoading || isClusterElementNodeOptionsLoading || isClusterElementOptionsLoading)) ||
                                !lookupDependsOnValues) && (
                                <>
                                    {currentOption ? (
                                        <span
                                            className={twMerge(
                                                'flex w-full items-center text-left font-normal',
                                                leadingIcon && 'ml-9'
                                            )}
                                        >
                                            {currentOption?.icon && (
                                                <InlineSVG
                                                    className="mr-2 size-6 flex-none"
                                                    src={currentOption?.icon}
                                                />
                                            )}

                                            {currentOption?.label}
                                        </span>
                                    ) : unknownOptionValue ? (
                                        <span
                                            className={twMerge(
                                                'flex w-full items-center text-left font-normal text-content-destructive-primary',
                                                leadingIcon && 'ml-9'
                                            )}
                                        >
                                            {unknownOptionValue}
                                        </span>
                                    ) : (
                                        !refetchingWithoutOptions && (
                                            <span className={placeholderClassName}>
                                                {defaultOptionLabel
                                                    ? `Default (${defaultOptionLabel})`
                                                    : memoizedPlaceholder}
                                            </span>
                                        )
                                    )}
                                </>
                            )}

                            <ChevronsUpDownIcon className="ml-2 size-4 shrink-0 opacity-50" />
                        </Button>
                    </PopoverTrigger>
                )}

                <PopoverContent
                    align="start"
                    className="min-w-combo-box-popper-anchor-width p-0"
                    onOpenAutoFocus={(event) => event.preventDefault()}
                    side="bottom"
                >
                    <Command>
                        {!optionsLoadedDynamically && (
                            <CommandInput className="h-9 border-none ring-0" placeholder="Search..." />
                        )}

                        <CommandList>
                            {!optionsLoadedDynamically && <CommandEmpty>No item found.</CommandEmpty>}

                            <CommandGroup>
                                {optionsLoadedDynamically && (isLoading || isRefetching) && (
                                    <div className="flex items-center gap-2 px-3 py-2">
                                        <LoadingIcon className="size-4" />

                                        <span className="text-sm">Loading options...</span>
                                    </div>
                                )}

                                {optionsLoadedDynamically &&
                                    !isLoading &&
                                    !isRefetching &&
                                    !(options as Array<ComboBoxItemType>)?.length && (
                                        <div className="flex items-center gap-2 px-3 py-2">
                                            <span className="text-sm">Start typing to filter...</span>
                                        </div>
                                    )}

                                {(options as Array<ComboBoxItemType>)?.map((option) => {
                                    const labelAndDescription = [
                                        typeof option.label === 'string' ? option.label : undefined,
                                        option.description,
                                    ];

                                    const nonEmptyStrings = labelAndDescription.filter(
                                        (value): value is string => typeof value === 'string' && value.length > 0
                                    );

                                    return (
                                        <CommandItem
                                            className="cursor-pointer font-normal hover:bg-muted"
                                            key={option.value.toString()}
                                            keywords={nonEmptyStrings}
                                            onSelect={() => handleValueChange(option.value.toString())}
                                            value={option.value.toString()}
                                        >
                                            {option.icon && (
                                                <InlineSVG className="mr-2 size-6 flex-none" src={option.icon} />
                                            )}

                                            {option.description ? (
                                                <div className="flex flex-col gap-1">
                                                    <span>{option.label}</span>

                                                    <p className="text-xs text-muted-foreground">
                                                        {option.description}
                                                    </p>
                                                </div>
                                            ) : (
                                                <span>{option.label}</span>
                                            )}

                                            {option.value === value && <CheckIcon className="ml-auto size-4" />}
                                        </CommandItem>
                                    );
                                })}

                                {!optionsLoadedDynamically && !defaultOptionLabel && (
                                    <CommandItem
                                        className="cursor-pointer font-normal hover:bg-muted"
                                        key="resetOption"
                                        onSelect={() => {
                                            setOpen(false);

                                            if (onValueChange) {
                                                onValueChange('');
                                            }
                                        }}
                                        value=""
                                    >
                                        <span>Select...</span>

                                        {value === '' && <CheckIcon className="ml-auto size-4" />}
                                    </CommandItem>
                                )}
                            </CommandGroup>
                        </CommandList>
                    </Command>
                </PopoverContent>
            </Popover>

            {error && !optionsLoadedDynamically && (
                <p className="mt-2 text-sm text-content-destructive-primary" id={`${name}-error`} role="alert">
                    {errorMessage || ERROR_MESSAGES.PROPERTY.FIELD_REQUIRED}
                </p>
            )}

            {!error && unknownOptionValue && (
                <p className="mt-2 text-sm text-content-destructive-primary" id={`${name}-error`} role="alert">
                    {ERROR_MESSAGES.PROPERTY.OPTION_NOT_AVAILABLE(unknownOptionValue)}
                </p>
            )}
        </fieldset>
    );
};

export default PropertyComboBox;
