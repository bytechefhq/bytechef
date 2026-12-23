import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {getRandomId} from '@/shared/util/random-utils';
import {
    DragEvent,
    ForwardedRef,
    MutableRefObject,
    ReactNode,
    Ref,
    Suspense,
    forwardRef,
    lazy,
    memo,
    useCallback,
    useEffect,
    useMemo,
    useRef,
    useState,
} from 'react';

import './PropertyMentionsInput.css';

import RequiredMark from '@/components/RequiredMark';
import {Label} from '@/components/ui/label';
import {Skeleton} from '@/components/ui/skeleton';
import {createEditorPillTarget} from '@/pages/platform/workflow-editor/components/datapills/pillTarget';
import {useCanvasPropertyEditorContext} from '@/pages/platform/workflow-editor/components/properties/CanvasPropertyEditorContext';
import PropertyFormulaSwitch from '@/pages/platform/workflow-editor/components/properties/components/PropertyFormulaSwitch';
import ExpressionHelpNote from '@/pages/platform/workflow-editor/components/properties/components/property-mentions-input/ExpressionHelpNote';
import PropertyMentionsInputEditor from '@/pages/platform/workflow-editor/components/properties/components/property-mentions-input/PropertyMentionsInputEditor';
import useOpenDataPillPanel from '@/pages/platform/workflow-editor/hooks/useOpenDataPillPanel';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {ERROR_MESSAGES} from '@/shared/errorMessages';
import {ControlType} from '@/shared/middleware/platform/configuration';
import {Editor} from '@tiptap/react';
import {CircleQuestionMarkIcon, SquareFunctionIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const PropertyFormulaEditorPopover = lazy(
    () =>
        import('@/pages/platform/workflow-editor/components/properties/components/property-mentions-input/PropertyFormulaEditorPopover')
);

const PropertyMentionsInputEditorSheet = lazy(
    () =>
        import('@/pages/platform/workflow-editor/components/properties/components/property-mentions-input/PropertyMentionsInputEditorSheet')
);

interface PropertyMentionsInputProps {
    autoFocus?: boolean;
    cancelPendingSaveRef?: MutableRefObject<(() => void) | null>;
    className?: string;
    controlType?: ControlType;
    copilotAnchorRef?: Ref<HTMLDivElement>;
    defaultValue?: string;
    deletePropertyButton?: ReactNode;
    description?: string;
    disableAutoSave?: boolean;
    dynamicSwitch?: ReactNode;
    error?: boolean;
    errorMessage?: string;
    expressionEnabled?: boolean;
    focusRequest?: {initialInput?: string; token: number};
    handleFromAiClick?: (fromAi: boolean) => void;
    handleInputTypeSwitchButtonClick?: () => void;
    isFromAi?: boolean;
    isFormulaMode?: boolean;
    label?: string;
    leadingIcon?: ReactNode;
    legacyMixed?: boolean;
    onSinglePillAbandoned?: () => boolean | void;
    onValueChange?: (value: string | number) => void;
    onValueClear?: () => void;
    path?: string;
    pillRequired?: boolean;
    placeholder?: string;
    required?: boolean;
    setIsFormulaMode?: (isFormulaMode: boolean) => void;
    showInputTypeSwitchButton?: boolean;
    singlePill?: boolean;
    toolProperty?: boolean;
    type?: string;
    validateBeforeSave?: (value: string | number) => boolean;
    value?: string;
}

const PropertyMentionsInput = forwardRef<Editor, PropertyMentionsInputProps>(
    (
        {
            autoFocus,
            cancelPendingSaveRef,
            className,
            controlType,
            copilotAnchorRef,
            defaultValue,
            deletePropertyButton,
            description,
            disableAutoSave,
            dynamicSwitch,
            error,
            errorMessage,
            expressionEnabled,
            focusRequest,
            handleFromAiClick,
            handleInputTypeSwitchButtonClick,
            isFormulaMode,
            isFromAi,
            label,
            leadingIcon,
            legacyMixed,
            onSinglePillAbandoned,
            onValueChange,
            onValueClear,
            path,
            pillRequired,
            placeholder,
            required = false,
            setIsFormulaMode,
            showInputTypeSwitchButton = false,
            singlePill,
            toolProperty,
            type = 'STRING',
            validateBeforeSave,
            value,
        },
        ref: ForwardedRef<Editor>
    ) => {
        const [isFocused, setIsFocused] = useState(false);

        const acceptsPillRef = useRef(false);
        const formulaEditorCancelPendingSaveRef = useRef<(() => void) | null>(null);
        const inlineEditorCancelPendingSaveRef = useRef<(() => void) | null>(null);
        const isInitialLoadRef = useRef(true);
        const localEditorRef = useRef<Editor | null>(null);

        acceptsPillRef.current = expressionEnabled !== false && !isFromAi;

        const {componentDefinitions, dataPills, taskDispatcherDefinitions, workflow} = useWorkflowDataStore(
            useShallow((state) => ({
                componentDefinitions: state.componentDefinitions,
                dataPills: state.dataPills,
                taskDispatcherDefinitions: state.taskDispatcherDefinitions,
                workflow: state.workflow,
            }))
        );

        const {clearPillTarget, pillTarget, setPillTarget, workflowNodeDetailsPanelOpen} =
            useWorkflowNodeDetailsPanelStore(
                useShallow((state) => ({
                    clearPillTarget: state.clearPillTarget,
                    pillTarget: state.pillTarget,
                    setPillTarget: state.setPillTarget,
                    workflowNodeDetailsPanelOpen: state.workflowNodeDetailsPanelOpen,
                }))
            );

        const openDataPillPanel = useOpenDataPillPanel();

        const canvasPropertyEditor = useCanvasPropertyEditorContext();

        const registerPillTarget = useCallback(
            (editor: Editor) =>
                setPillTarget(
                    createEditorPillTarget({
                        acceptsPill: () => acceptsPillRef.current,
                        editor,
                        singlePill,
                    })
                ),
            [setPillTarget, singlePill]
        );

        const onFocus = (editor: Editor) => {
            registerPillTarget(editor);

            if (workflowNodeDetailsPanelOpen && !canvasPropertyEditor && expressionEnabled !== false) {
                openDataPillPanel();
            }
        };

        const elementId = useMemo(() => `mentions-input-${getRandomId()}`, []);
        const labelId = useMemo(() => `${elementId}-label`, [elementId]);

        const handleEditorValueChange = useCallback(
            (newValue?: string | number) => {
                if (typeof newValue === 'string') {
                    const startsWithEquals = newValue.trim().startsWith('=');

                    if (startsWithEquals && setIsFormulaMode && expressionEnabled !== false) {
                        setIsFormulaMode(true);

                        const processedValue = newValue.trim().substring(1);

                        localEditorRef.current?.commands?.setContent(processedValue);
                        localEditorRef.current?.commands?.focus('end');

                        if (localEditorRef.current) {
                            registerPillTarget(localEditorRef.current);
                        }

                        return false;
                    }
                }

                return true;
            },
            [expressionEnabled, registerPillTarget, setIsFormulaMode]
        );

        const getPropertyMentionsInputEditorRef = useCallback(
            (instance: Editor | null) => {
                localEditorRef.current = instance;

                if (typeof ref === 'function') {
                    ref(instance);
                } else if (ref && 'current' in ref) {
                    ref.current = instance;
                }
            },
            [ref]
        );

        const handleDragOver = useCallback((event: DragEvent<HTMLDivElement>) => {
            if (event.dataTransfer.types.includes('application/bytechef-datapill')) {
                event.preventDefault();
                event.dataTransfer.dropEffect = 'copy';
            }
        }, []);

        const handleDragEnter = useCallback((event: DragEvent<HTMLDivElement>) => {
            if (event.dataTransfer.types.includes('application/bytechef-datapill')) {
                event.preventDefault();
            }
        }, []);

        // Ensure localEditorRef stays in sync with parent ref
        useEffect(() => {
            if (ref && typeof ref !== 'function' && 'current' in ref && ref.current && !localEditorRef.current) {
                localEditorRef.current = ref.current;
            }
        }, [ref]);

        useEffect(() => {
            if (!pillTarget || !localEditorRef.current) {
                setIsFocused(false);

                return;
            }

            setIsFocused(pillTarget.owner === localEditorRef.current);
        }, [pillTarget]);

        useEffect(() => {
            const editorAtMount = localEditorRef;

            return () => {
                if (editorAtMount.current) {
                    clearPillTarget(editorAtMount.current);
                }
            };
        }, [clearPillTarget]);

        useEffect(() => {
            if (!cancelPendingSaveRef) {
                return;
            }

            cancelPendingSaveRef.current = () => {
                inlineEditorCancelPendingSaveRef.current?.();
                formulaEditorCancelPendingSaveRef.current?.();
            };

            return () => {
                cancelPendingSaveRef.current = null;
            };
        }, [cancelPendingSaveRef]);

        // Check initial value for formula mode
        useEffect(() => {
            if (isInitialLoadRef.current && setIsFormulaMode && expressionEnabled !== false) {
                const initialValue = value ?? defaultValue;

                if (typeof initialValue === 'string' && initialValue.trim().startsWith('=')) {
                    setIsFormulaMode(true);
                }

                isInitialLoadRef.current = false;
            }
        }, [value, defaultValue, expressionEnabled, setIsFormulaMode]);

        const showLockedFormulaSwitch = controlType === 'FORMULA_MODE' && expressionEnabled !== false && !isFromAi;

        const showFormulaEditor = !!isFormulaMode && expressionEnabled !== false && !isFromAi;

        const showEditorSheet =
            !showFormulaEditor &&
            (controlType === 'RICH_TEXT' || controlType === 'TEXT_AREA' || controlType === 'FORMULA_MODE');

        return (
            <fieldset className={twMerge('relative w-full', label && 'space-y-1')} data-pill-target="">
                {(label ||
                    description ||
                    showInputTypeSwitchButton ||
                    showLockedFormulaSwitch ||
                    dynamicSwitch ||
                    showFormulaEditor) && (
                    <div className={twMerge('flex w-full items-center justify-between', !label && 'justify-end')}>
                        {label && (
                            <div className="flex items-center">
                                <Label
                                    className={twMerge(description && 'mr-1', 'gap-0 leading-normal')}
                                    htmlFor={elementId}
                                    id={labelId}
                                >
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
                        )}

                        <div className="flex items-center gap-1">
                            {showFormulaEditor && (
                                <Suspense fallback={<Skeleton className="size-6" />}>
                                    <PropertyFormulaEditorPopover
                                        cancelPendingSaveRef={formulaEditorCancelPendingSaveRef}
                                        componentDefinitions={componentDefinitions}
                                        controlType={controlType}
                                        dataPills={dataPills}
                                        disableAutoSave={disableAutoSave}
                                        expressionEnabled={expressionEnabled}
                                        onEditorFocus={onFocus}
                                        onValueChange={onValueChange}
                                        onValueClear={onValueClear}
                                        path={path}
                                        placeholder={placeholder}
                                        setIsFormulaMode={setIsFormulaMode}
                                        taskDispatcherDefinitions={taskDispatcherDefinitions}
                                        title={label ?? ''}
                                        toolProperty={toolProperty}
                                        type={type}
                                        validateBeforeSave={validateBeforeSave}
                                        value={value ?? defaultValue}
                                        workflow={workflow}
                                    />
                                </Suspense>
                            )}

                            {showEditorSheet && (
                                <Suspense fallback={<Skeleton className="size-6" />}>
                                    <PropertyMentionsInputEditorSheet
                                        componentDefinitions={componentDefinitions}
                                        controlType={controlType}
                                        dataPills={dataPills}
                                        onValueChange={onValueChange}
                                        path={path}
                                        placeholder={placeholder}
                                        taskDispatcherDefinitions={taskDispatcherDefinitions}
                                        title={label ?? ''}
                                        type={type}
                                        value={value}
                                        workflow={workflow}
                                    />
                                </Suspense>
                            )}

                            {dynamicSwitch}

                            {showInputTypeSwitchButton && handleInputTypeSwitchButtonClick && (
                                <PropertyFormulaSwitch
                                    formulaMode={!!isFormulaMode}
                                    handleClick={handleInputTypeSwitchButtonClick}
                                />
                            )}

                            {showLockedFormulaSwitch && <PropertyFormulaSwitch disabled formulaMode />}

                            {deletePropertyButton}
                        </div>
                    </div>
                )}

                <div
                    className={twMerge(
                        'relative flex items-center rounded-md transition-colors',
                        error &&
                            'border-stroke-destructive-secondary text-content-destructive ring-stroke-destructive-secondary focus-within:ring-stroke-destructive-secondary',
                        label && 'mt-1',
                        leadingIcon && 'rounded-md border border-stroke-neutral-secondary',
                        isFormulaMode &&
                            !error &&
                            'border border-violet-500 shadow-[0_0_0_4px_theme(colors.violet.100)] dark:border-violet-400 dark:shadow-[0_0_0_4px_theme(colors.violet.950)]',
                        isFocused && 'ring-2 ring-ring',
                        isFocused && isFormulaMode && !error && 'ring-violet-500 dark:ring-violet-400'
                    )}
                    onDragEnter={handleDragEnter}
                    onDragOver={handleDragOver}
                    ref={copilotAnchorRef}
                    title={controlType}
                >
                    {leadingIcon && (
                        <span
                            className={twMerge(
                                'pointer-events-none absolute inset-y-0 left-0 flex items-center rounded-l-md bg-surface-neutral-secondary px-3',
                                isFormulaMode &&
                                    !error &&
                                    'bg-violet-100 text-violet-700 dark:bg-violet-950 dark:text-violet-300'
                            )}
                        >
                            {isFromAi ? <SquareFunctionIcon className="size-4" /> : leadingIcon}
                        </span>
                    )}

                    <div
                        className={twMerge(
                            'property-mentions-editor flex h-full min-h-9 w-full rounded-md bg-surface-neutral-primary dark:bg-surface-neutral-secondary',
                            isFormulaMode && 'property-mentions-editor--formula-mode',
                            leadingIcon && 'min-h-[34px] border-0 pr-0.5 pl-10',
                            className
                        )}
                    >
                        <PropertyMentionsInputEditor
                            autoFocus={autoFocus}
                            cancelPendingSaveRef={inlineEditorCancelPendingSaveRef}
                            className={twMerge('px-2 py-2', leadingIcon && 'py-[7px]')}
                            componentDefinitions={componentDefinitions}
                            controlType={controlType}
                            dataPills={dataPills}
                            disableAutoSave={disableAutoSave}
                            elementId={elementId}
                            expressionEnabled={expressionEnabled}
                            focusRequest={focusRequest}
                            handleFromAiClick={handleFromAiClick}
                            isFormulaMode={isFormulaMode}
                            isFromAi={isFromAi}
                            labelId={labelId}
                            legacyMixed={legacyMixed}
                            onChange={(editorValue) => handleEditorValueChange(editorValue)}
                            onFocus={onFocus}
                            onFormulaKey={
                                singlePill && showInputTypeSwitchButton ? handleInputTypeSwitchButtonClick : undefined
                            }
                            onSinglePillAbandoned={onSinglePillAbandoned}
                            onValueChange={onValueChange}
                            onValueClear={onValueClear}
                            path={path}
                            pillRequired={pillRequired}
                            placeholder={placeholder}
                            ref={getPropertyMentionsInputEditorRef}
                            setIsFormulaMode={setIsFormulaMode}
                            singlePill={singlePill}
                            taskDispatcherDefinitions={taskDispatcherDefinitions}
                            toolProperty={toolProperty}
                            type={type}
                            validateBeforeSave={validateBeforeSave}
                            value={value ?? defaultValue}
                            workflow={workflow}
                        />
                    </div>
                </div>

                {error && (
                    <p className="mt-2 text-sm text-content-destructive" role="alert">
                        {errorMessage || ERROR_MESSAGES.PROPERTY.FIELD_REQUIRED}
                    </p>
                )}

                {showFormulaEditor && <ExpressionHelpNote />}
            </fieldset>
        );
    }
);

PropertyMentionsInput.displayName = 'PropertyMentionsInput';

export default memo(PropertyMentionsInput);
