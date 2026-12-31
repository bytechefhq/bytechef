import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import PageLoader from '@/components/PageLoader';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import MonacoEditorLoader from '@/shared/components/MonacoEditorLoader';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {CompletionContextType, ScriptLanguageType} from '@/shared/components/monaco/completion/completionTypes';
import {useCompletionContext} from '@/shared/components/monaco/completion/useCompletionContext';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    CustomComponent,
    CustomComponentActionDefinition,
    CustomComponentLanguage,
    CustomComponentStatus,
    CustomComponentTriggerDefinition,
    useCustomComponentDefinitionQuery,
    useCustomComponentQuery,
    useCustomComponentSourceQuery,
    usePublishCustomComponentMutation,
    useUpdateCustomComponentSourceMutation,
} from '@/shared/middleware/graphql';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {getCustomComponentDraftKey, useSourceDraftStore} from '@/shared/stores/useSourceDraftStore';
import {useQueryClient} from '@tanstack/react-query';
import {ArrowLeftIcon, SendIcon, SparklesIcon, ZapIcon} from 'lucide-react';
import {Suspense, lazy, useEffect, useMemo, useRef, useState} from 'react';
import {useLocation, useNavigate, useParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import CustomComponentDefinitionItemList from './components/CustomComponentDefinitionItemList';

import type {editor} from 'monaco-editor';

const MonacoEditorWrapper = lazy(() => import('@/shared/components/MonacoEditorWrapper'));

const MONACO_LANGUAGE_BY_CUSTOM_COMPONENT_LANGUAGE: Record<CustomComponentLanguage, string> = {
    [CustomComponentLanguage.Java]: 'java',
    [CustomComponentLanguage.Javascript]: 'javascript',
    [CustomComponentLanguage.Python]: 'python',
    [CustomComponentLanguage.Ruby]: 'ruby',
};

interface CustomComponentDetailHeaderProps {
    customComponent: CustomComponent | undefined;
    isPublishDisabled: boolean;
    isPublishing: boolean;
    isSaveDisabled: boolean;
    isSaving: boolean;
    onAskCopilot?: () => void;
    onBack?: () => void;
    onPublish: () => void;
    onSave: () => void;
    showSaveButton: boolean;
    status?: CustomComponentStatus;
}

const CustomComponentDetailHeader = ({
    customComponent,
    isPublishDisabled,
    isPublishing,
    isSaveDisabled,
    isSaving,
    onAskCopilot,
    onBack,
    onPublish,
    onSave,
    showSaveButton,
    status,
}: CustomComponentDetailHeaderProps) => (
    <Header
        centerTitle
        className="3xl:w-full"
        position="main"
        right={
            showSaveButton && (
                <div className="flex items-center gap-1">
                    <Button disabled={isSaveDisabled} label={isSaving ? 'Saving...' : 'Save'} onClick={onSave} />

                    <Button
                        disabled={isPublishDisabled}
                        icon={<SendIcon />}
                        label={isPublishing ? 'Publishing...' : 'Publish'}
                        onClick={onPublish}
                        variant="outline"
                    />

                    {onAskCopilot && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    aria-label="Ask Copilot"
                                    className="relative"
                                    icon={
                                        <>
                                            <SparklesIcon />

                                            <CopilotBetaTag />
                                        </>
                                    }
                                    onClick={onAskCopilot}
                                    size="icon"
                                    variant="ghost"
                                />
                            </TooltipTrigger>

                            <TooltipContent>Open Copilot panel (Beta)</TooltipContent>
                        </Tooltip>
                    )}
                </div>
            )
        }
        title={
            <div className="flex items-center gap-2">
                {onBack && (
                    <Button
                        aria-label="Back"
                        icon={<ArrowLeftIcon className="size-5" />}
                        onClick={onBack}
                        size="icon"
                        variant="ghost"
                    />
                )}

                <span>{customComponent?.title || customComponent?.name || 'Custom Component'}</span>

                {customComponent?.language && (
                    <Badge label={customComponent.language} styleType="secondary-filled" weight="semibold" />
                )}

                {status && (
                    <Badge
                        className={twMerge(status !== CustomComponentStatus.Draft && 'border-transparent')}
                        label={status === CustomComponentStatus.Draft ? 'DRAFT' : 'PUBLISHED'}
                        styleType={status === CustomComponentStatus.Draft ? 'secondary-filled' : 'success-outline'}
                        weight="semibold"
                    />
                )}
            </div>
        }
    />
);

interface CustomComponentMetadataProps {
    customComponent: CustomComponent;
}

const CustomComponentMetadata = ({customComponent}: CustomComponentMetadataProps) => (
    <div className="border-b border-b-border/50 px-6 py-4">
        <div className="flex items-center gap-3">
            <span className="text-sm text-content-neutral-secondary">{customComponent.name}</span>

            {customComponent.componentVersion && (
                <Badge label={`v${customComponent.componentVersion}`} styleType="secondary-filled" weight="semibold" />
            )}

            <Badge
                label={customComponent.enabled ? 'Enabled' : 'Disabled'}
                styleType={customComponent.enabled ? 'success-filled' : 'secondary-filled'}
                weight="semibold"
            />
        </div>

        {customComponent.description && (
            <p className="mt-2 text-sm text-content-neutral-secondary">{customComponent.description}</p>
        )}
    </div>
);

interface CustomComponentDefinitionListProps {
    items: Array<CustomComponentActionDefinition | CustomComponentTriggerDefinition>;
    title: string;
}

const CustomComponentDefinitionList = ({items, title}: CustomComponentDefinitionListProps) => (
    <div>
        <h4 className="mb-2 flex items-center gap-1 text-sm font-semibold text-content-neutral-secondary">
            <ZapIcon className="size-4" />

            <span>
                {title} ({items.length})
            </span>
        </h4>

        <CustomComponentDefinitionItemList emptyMessage={`No ${title.toLowerCase()} defined`} items={items} />
    </div>
);

interface CustomComponentJavaDefinitionProps {
    actions: Array<CustomComponentActionDefinition>;
    customComponent: CustomComponent;
    triggers: Array<CustomComponentTriggerDefinition>;
}

const CustomComponentJavaDefinition = ({actions, customComponent, triggers}: CustomComponentJavaDefinitionProps) => (
    <div className="flex min-h-0 flex-1 flex-col overflow-y-auto">
        <CustomComponentMetadata customComponent={customComponent} />

        <div className="grid grid-cols-2 gap-6 px-6 py-4">
            <CustomComponentDefinitionList items={actions} title="Actions" />

            <CustomComponentDefinitionList items={triggers} title="Triggers" />
        </div>
    </div>
);

const SCRIPT_MONACO_LANGUAGES = ['javascript', 'python', 'ruby'];

interface CustomComponentSourceEditorProps {
    monacoLanguage: string;
    onChange: (value: string | undefined) => void;
    value: string;
}

const CustomComponentSourceEditor = ({monacoLanguage, onChange, value}: CustomComponentSourceEditorProps) => {
    const [model, setModel] = useState<editor.ITextModel>();

    const completionContext = useMemo<CompletionContextType | undefined>(
        () =>
            SCRIPT_MONACO_LANGUAGES.includes(monacoLanguage)
                ? {kind: 'customComponent', language: monacoLanguage as ScriptLanguageType}
                : undefined,
        [monacoLanguage]
    );

    useCompletionContext(model, completionContext);

    return (
        <div className="flex min-h-0 flex-1 flex-col overflow-hidden">
            <div className="relative min-h-0 flex-1">
                <div className="absolute inset-0">
                    <Suspense fallback={<MonacoEditorLoader />}>
                        <MonacoEditorWrapper
                            defaultLanguage={monacoLanguage}
                            onChange={onChange}
                            onMount={(mountedEditor) => setModel(mountedEditor.getModel() ?? undefined)}
                            options={{
                                automaticLayout: true,
                                folding: true,
                                lineNumbers: 'on',
                                minimap: {enabled: false},
                                scrollBeyondLastLine: false,
                                wordWrap: 'on',
                            }}
                            value={value}
                        />
                    </Suspense>
                </div>
            </div>
        </div>
    );
};

interface CustomComponentDetailProps {
    customComponentId?: string;
    keepUnsavedDraft?: boolean;
    onCustomComponentIdChange?: (customComponentId: string) => void;
}

const CustomComponentDetail = ({
    customComponentId: customComponentIdProp,
    keepUnsavedDraft,
    onCustomComponentIdChange,
}: CustomComponentDetailProps = {}) => {
    const params = useParams<{id: string}>();

    const id = customComponentIdProp ?? params.id ?? '';

    const draftKey = keepUnsavedDraft ? getCustomComponentDraftKey(id) : undefined;

    const [initialDraft] = useState(() => (draftKey ? useSourceDraftStore.getState().drafts[draftKey] : undefined));
    const [isSourceDirty, setIsSourceDirty] = useState(initialDraft !== undefined);

    const latestSourceRef = useRef(initialDraft?.content ?? '');

    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);
    const setContext = useCopilotStore((state) => state.setContext);
    const setCopilotPanelOpen = useCopilotPanelStore((state) => state.setCopilotPanelOpen);

    const location = useLocation();
    const navigate = useNavigate();
    const queryClient = useQueryClient();

    const {
        data: customComponentData,
        error: customComponentError,
        isLoading: customComponentLoading,
    } = useCustomComponentQuery({id}, {enabled: !!id});

    const customComponent = customComponentData?.customComponent ?? undefined;
    const language = customComponent?.language ?? undefined;
    const isJavaComponent = language === CustomComponentLanguage.Java;
    const isEditableLanguage = !!language && !isJavaComponent;

    const {
        data: sourceData,
        error: sourceError,
        isLoading: sourceLoading,
    } = useCustomComponentSourceQuery({id}, {enabled: !!id && isEditableLanguage});

    const {
        data: definitionData,
        error: definitionError,
        isLoading: definitionLoading,
    } = useCustomComponentDefinitionQuery({id}, {enabled: !!id && isJavaComponent});

    const updateCustomComponentSourceMutation = useUpdateCustomComponentSourceMutation({
        onSuccess: (result, variables) => {
            const savedLatestSource = latestSourceRef.current === variables.content;

            if (savedLatestSource) {
                setIsSourceDirty(false);
            }

            const updatedId = result.updateCustomComponentSource.id;

            if (keepUnsavedDraft) {
                const {clearDraft, setDraft} = useSourceDraftStore.getState();

                clearDraft(getCustomComponentDraftKey(String(variables.id)));

                if (!savedLatestSource) {
                    setDraft(getCustomComponentDraftKey(updatedId || String(variables.id)), {
                        content: latestSourceRef.current,
                    });
                }
            }

            if (updatedId && updatedId !== id) {
                void queryClient.invalidateQueries({queryKey: ['customComponents']});

                if (customComponentIdProp) {
                    onCustomComponentIdChange?.(updatedId);
                } else {
                    void navigate(location.pathname.replace(/\/[^/]+$/, `/${updatedId}`));
                }
            } else {
                void queryClient.invalidateQueries({queryKey: ['customComponent', {id}]});
                void queryClient.invalidateQueries({queryKey: ['customComponentSource', {id}]});
            }
        },
    });

    const publishCustomComponentMutation = usePublishCustomComponentMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['customComponent', {id}]});
            void queryClient.invalidateQueries({queryKey: ['customComponents']});
        },
    });

    const sourceValue = sourceData?.customComponentSource ?? '';
    const actions = definitionData?.customComponentDefinition?.actions ?? [];
    const triggers = definitionData?.customComponentDefinition?.triggers ?? [];

    const isPublishDisabled =
        customComponent?.status !== CustomComponentStatus.Draft ||
        isSourceDirty ||
        publishCustomComponentMutation.isPending;

    const handleBack = customComponentIdProp ? undefined : () => navigate(-1);

    const handleAskCopilot =
        copilotEnabled && !customComponentIdProp
            ? () => {
                  setContext({
                      environmentId: DEVELOPMENT_ENVIRONMENT,
                      mode: MODE.ASK,
                      parameters: {customComponentId: id},
                      source: Source.CUSTOM_COMPONENT,
                  });

                  setCopilotPanelOpen(true);
              }
            : undefined;

    const handlePublish = () => {
        publishCustomComponentMutation.mutate({id});
    };

    const handleSave = () => {
        updateCustomComponentSourceMutation.mutate({content: latestSourceRef.current, id});
    };

    const handleSourceChange = (value: string | undefined) => {
        setIsSourceDirty(true);
        latestSourceRef.current = value ?? '';

        if (draftKey) {
            useSourceDraftStore.getState().setDraft(draftKey, {content: latestSourceRef.current});
        }
    };

    useEffect(() => {
        return registerPostTurn(Source.CUSTOM_COMPONENT, () => {
            void queryClient.invalidateQueries({queryKey: ['customComponent', {id}]});
            void queryClient.invalidateQueries({queryKey: ['customComponentSource', {id}]});
            void queryClient.invalidateQueries({queryKey: ['customComponents']});
        });
    }, [id, queryClient, registerPostTurn]);

    return (
        <LayoutContainer
            header={
                <CustomComponentDetailHeader
                    customComponent={customComponent}
                    isPublishDisabled={isPublishDisabled}
                    isPublishing={publishCustomComponentMutation.isPending}
                    isSaveDisabled={!isSourceDirty || updateCustomComponentSourceMutation.isPending}
                    isSaving={updateCustomComponentSourceMutation.isPending}
                    onAskCopilot={handleAskCopilot}
                    onBack={handleBack}
                    onPublish={handlePublish}
                    onSave={handleSave}
                    showSaveButton={isEditableLanguage}
                    status={customComponent?.status ?? undefined}
                />
            }
            leftSidebarOpen={false}
        >
            <PageLoader
                errors={[customComponentError, isJavaComponent ? definitionError : sourceError]}
                loading={customComponentLoading || (isJavaComponent ? definitionLoading : sourceLoading)}
            >
                {customComponent &&
                    (isJavaComponent ? (
                        <CustomComponentJavaDefinition
                            actions={actions}
                            customComponent={customComponent}
                            triggers={triggers}
                        />
                    ) : (
                        language && (
                            <CustomComponentSourceEditor
                                monacoLanguage={MONACO_LANGUAGE_BY_CUSTOM_COMPONENT_LANGUAGE[language]}
                                onChange={handleSourceChange}
                                value={isSourceDirty ? latestSourceRef.current : sourceValue}
                            />
                        )
                    ))}
            </PageLoader>
        </LayoutContainer>
    );
};

export default CustomComponentDetail;
