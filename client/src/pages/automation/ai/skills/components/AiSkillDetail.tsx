import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import LoadingIcon from '@/components/LoadingIcon';
import AiSkillDeleteAlertDialog from '@/pages/automation/ai/skills/components/AiSkillDeleteAlertDialog';
import AiSkillFileAddDialog from '@/pages/automation/ai/skills/components/AiSkillFileAddDialog';
import useAiSkillDetail, {
    type FileTreeNodeI,
    buildFileTree,
    findDefaultFilePath,
    getFileLanguage,
    isMarkdownPath,
} from '@/pages/automation/ai/skills/hooks/useAiSkillDetail';
import useCanManageAiSkill from '@/pages/automation/ai/skills/hooks/useCanManageAiSkill';
import useAiSkillDetailToolbarStore from '@/pages/automation/ai/skills/stores/useAiSkillDetailToolbarStore';
import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import parseFrontmatter from '@/pages/automation/ai/skills/utils/parseFrontmatter';
import useOpenCopilot from '@/shared/components/copilot/hooks/useOpenCopilot';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {useAiSkillFileContentQuery, useAiSkillFilePathsQuery, useAiSkillQuery} from '@/shared/middleware/graphql';
import {EditorContent, useEditor} from '@tiptap/react';
import {StarterKit} from '@tiptap/starter-kit';
import {FileIcon, FileTextIcon, FolderIcon, PlusIcon, TrashIcon} from 'lucide-react';
import {Suspense, lazy, useEffect, useMemo, useRef, useState} from 'react';
import {useParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {Markdown} from 'tiptap-markdown';

const MonacoEditorWrapper = lazy(() => import('@/shared/components/MonacoEditorWrapper'));

interface FileTreeNodeProps {
    node: FileTreeNodeI;
    onRemove?: (path: string) => void;
    onSelect: (path: string) => void;
    selectedPath: string | null;
}

const FileTreeNode = ({node, onRemove, onSelect, selectedPath}: FileTreeNodeProps) => {
    const isSelected = node.type === 'file' && node.path === selectedPath;

    if (node.type === 'directory') {
        return (
            <div>
                <div className="flex items-center gap-1.5 px-2 py-1 text-sm text-content-neutral-secondary">
                    <FolderIcon className="size-4" />

                    <span>{node.name}</span>
                </div>

                <div className="ml-3">
                    {node.children.map((child) => (
                        <FileTreeNode
                            key={child.path}
                            node={child}
                            onRemove={onRemove}
                            onSelect={onSelect}
                            selectedPath={selectedPath}
                        />
                    ))}
                </div>
            </div>
        );
    }

    const isSkillMd = node.path.toLowerCase() === 'skill.md';

    return (
        <div className="group flex items-center">
            <Button
                className={twMerge(
                    'h-auto min-w-0 flex-1 justify-start gap-1.5 rounded px-2 py-1 text-left text-sm font-normal',
                    isSelected &&
                        'bg-surface-brand-secondary text-content-brand-primary hover:bg-surface-brand-secondary hover:text-content-brand-primary active:bg-surface-brand-secondary active:text-content-brand-primary'
                )}
                onClick={() => onSelect(node.path)}
                size="xs"
                type="button"
                variant="ghost"
            >
                {node.name.toLowerCase().endsWith('.md') ? (
                    <FileTextIcon className="size-4 shrink-0" />
                ) : (
                    <FileIcon className="size-4 shrink-0" />
                )}

                <span className="truncate">{node.name}</span>
            </Button>

            {!isSkillMd && onRemove && (
                <Button
                    aria-label={`Remove ${node.name}`}
                    className="h-auto shrink-0 rounded p-1 text-content-neutral-tertiary opacity-0 group-hover:opacity-100 hover:text-content-destructive"
                    onClick={(event) => {
                        event.stopPropagation();

                        onRemove?.(node.path);
                    }}
                    size="xs"
                    type="button"
                    variant="ghost"
                >
                    <TrashIcon className="size-3.5" />
                </Button>
            )}
        </div>
    );
};

const FrontmatterTable = ({frontmatter}: {frontmatter: Record<string, string>}) => (
    <table className="mb-6 w-full border-collapse text-sm">
        <tbody>
            {Object.entries(frontmatter).map(([key, value]) => (
                <tr className="border-b border-b-border/50" key={key}>
                    <td className="py-2 pr-4 font-medium text-content-neutral-secondary">{key}</td>

                    <td className="py-2 text-content-neutral-primary">{value}</td>
                </tr>
            ))}
        </tbody>
    </table>
);

interface MarkdownViewerProps {
    content: string;
    editable: boolean;
    onContentChange: (markdown: string) => void;
}

const MarkdownViewer = ({content, editable, onContentChange}: MarkdownViewerProps) => {
    const {body, frontmatter, rawFrontmatter} = parseFrontmatter(content);

    const rawFrontmatterRef = useRef<string | null>(rawFrontmatter);

    rawFrontmatterRef.current = rawFrontmatter;

    const editor = useEditor({
        content: body,
        editable,
        extensions: [StarterKit, Markdown],
        onUpdate: ({editor: updatedEditor}) => {
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            const markdown = (updatedEditor.storage as any).markdown.getMarkdown() as string;

            const fullContent = rawFrontmatterRef.current
                ? `---\n${rawFrontmatterRef.current}\n---\n\n${markdown}`
                : markdown;

            onContentChange(fullContent);
        },
    });

    useEffect(() => {
        if (editor) {
            editor.commands.setContent(body);
        }
    }, [body, editor]);

    useEffect(() => {
        editor?.setEditable(editable);
    }, [editable, editor]);

    return (
        <div className="overflow-y-auto px-6 pt-0 pb-6">
            {frontmatter && <FrontmatterTable frontmatter={frontmatter} />}

            <div className="prose prose-sm max-w-none dark:prose-invert prose-code:before:content-none prose-code:after:content-none">
                <EditorContent editor={editor} />
            </div>
        </div>
    );
};

interface AiSkillFileContentProps {
    content: string;
    editorLanguage: string;
    isFileContentLoading: boolean;
    onChange: (value: string | undefined) => void;
    readOnly: boolean;
    selectedFilePath: string | null;
    showMarkdownPreview: boolean;
}

const AiSkillFileContentBody = ({
    content,
    editorLanguage,
    isFileContentLoading,
    onChange,
    readOnly,
    showMarkdownPreview,
}: Omit<AiSkillFileContentProps, 'selectedFilePath'>) => {
    if (isFileContentLoading) {
        return (
            <div className="flex items-center justify-center p-8">
                <LoadingIcon />
            </div>
        );
    }

    if (showMarkdownPreview) {
        return (
            <div className="absolute inset-0 overflow-y-auto">
                <MarkdownViewer content={content} editable={false} onContentChange={() => {}} />
            </div>
        );
    }

    return (
        <div className="absolute inset-0">
            <Suspense
                fallback={
                    <div className="flex items-center justify-center p-8">
                        <LoadingIcon />
                    </div>
                }
            >
                <MonacoEditorWrapper
                    defaultLanguage={editorLanguage}
                    onChange={onChange}
                    onMount={() => {}}
                    options={{
                        automaticLayout: true,
                        folding: true,
                        lineNumbers: 'on',
                        minimap: {enabled: false},
                        readOnly,
                        scrollBeyondLastLine: false,
                        wordWrap: 'on',
                    }}
                    value={content}
                />
            </Suspense>
        </div>
    );
};

export const AiSkillFileContent = ({selectedFilePath, ...props}: AiSkillFileContentProps) => {
    if (!selectedFilePath) {
        return (
            <div className="flex flex-1 items-center justify-center text-sm text-content-neutral-tertiary">
                Select a file to view its contents
            </div>
        );
    }

    return (
        <div className="relative min-h-0 flex-1">
            <AiSkillFileContentBody {...props} />
        </div>
    );
};

const AiSkillDetailRoute = () => {
    const [showAddFileDialog, setShowAddFileDialog] = useState(false);
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [fileToRemove, setFileToRemove] = useState<string | null>(null);
    const [isContentDirty, setIsContentDirty] = useState(false);

    const latestContentRef = useRef('');
    const pendingPanelCloseTimeoutRef = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);

    const setCopilotPanelOpen = useCopilotPanelStore((state) => state.setCopilotPanelOpen);
    const setContext = useCopilotStore((state) => state.setContext);

    const setCanManage = useAiSkillDetailToolbarStore((state) => state.setCanManage);
    const setCanSave = useAiSkillDetailToolbarStore((state) => state.setCanSave);
    const setCanToggleView = useAiSkillDetailToolbarStore((state) => state.setCanToggleView);
    const setHandlers = useAiSkillDetailToolbarStore((state) => state.setHandlers);
    const setIsSavingStore = useAiSkillDetailToolbarStore((state) => state.setIsSaving);
    const setViewMode = useAiSkillDetailToolbarStore((state) => state.setViewMode);
    const viewMode = useAiSkillDetailToolbarStore((state) => state.viewMode);
    const resetToolbar = useAiSkillDetailToolbarStore((state) => state.resetToolbar);

    const copilotPendingSkillId = useAiSkillsStore((state) => state.copilotPendingSkillId);
    const setCopilotPendingSkillId = useAiSkillsStore((state) => state.setCopilotPendingSkillId);

    const {skillId: routeSkillId} = useParams<{skillId?: string}>();

    const openCopilot = useOpenCopilot();

    const {
        editorLanguage,
        fileContent,
        filePaths,
        fileTree,
        handleAddFile,
        handleDelete,
        handleDownload,
        handleFileSelect,
        handleRemoveFile,
        handleSaveContent,
        isFileContentLoading,
        isMarkdown,
        isSaving,
        selectedFilePath,
        skill,
    } = useAiSkillDetail();

    const canManage = useCanManageAiSkill(skill?.createdBy);

    useEffect(() => {
        setIsContentDirty(false);
        latestContentRef.current = '';

        setViewMode('preview');
    }, [selectedFilePath, setViewMode]);

    useEffect(() => {
        setCanManage(canManage);
    }, [canManage, setCanManage]);

    useEffect(() => {
        setCanToggleView(selectedFilePath != null && isMarkdown);
    }, [isMarkdown, selectedFilePath, setCanToggleView]);

    useEffect(() => {
        const openCopilot = () => {
            setContext({mode: MODE.BUILD, parameters: {}, source: Source.SKILLS});

            setCopilotPanelOpen(true);
        };

        const save = async () => {
            await handleSaveContent(latestContentRef.current);

            setIsContentDirty(false);
        };

        setHandlers({
            onCopilot: openCopilot,
            onDelete: () => setShowDeleteDialog(true),
            onDownload: handleDownload,
            onSave: save,
        });
    }, [handleDownload, handleSaveContent, setCopilotPanelOpen, setContext, setHandlers]);

    useEffect(() => {
        setCanSave(selectedFilePath != null && isContentDirty && !isSaving);
    }, [isContentDirty, isSaving, selectedFilePath, setCanSave]);

    useEffect(() => {
        setIsSavingStore(isSaving);
    }, [isSaving, setIsSavingStore]);

    useEffect(() => {
        return () => resetToolbar();
    }, [resetToolbar]);

    useEffect(() => {
        clearTimeout(pendingPanelCloseTimeoutRef.current);

        return () => {
            pendingPanelCloseTimeoutRef.current = setTimeout(() => setCopilotPanelOpen(false), 0);
        };
    }, [setCopilotPanelOpen]);

    useEffect(() => {
        if (copilotPendingSkillId == null || copilotPendingSkillId !== routeSkillId) {
            return;
        }

        setCopilotPendingSkillId(null);

        openCopilot({mode: MODE.BUILD, source: Source.SKILLS});
    }, [copilotPendingSkillId, openCopilot, routeSkillId, setCopilotPendingSkillId]);

    if (!skill) {
        return (
            <div className="flex flex-1 items-center justify-center">
                <LoadingIcon />
            </div>
        );
    }

    return (
        <div className="flex min-h-0 flex-1 flex-col overflow-hidden">
            <div className="flex min-h-0 flex-1 overflow-hidden">
                <div className="w-60 shrink-0 border-r border-r-border/50 py-2 pr-2">
                    <div className="mb-1 flex items-center justify-between px-2">
                        <span className="text-xs font-medium text-content-neutral-tertiary uppercase">Files</span>

                        {canManage && (
                            <Button
                                aria-label="Add file"
                                className="h-auto rounded p-1 text-content-neutral-tertiary hover:text-content-neutral-secondary-hover"
                                onClick={() => setShowAddFileDialog(true)}
                                size="xs"
                                type="button"
                                variant="ghost"
                            >
                                <PlusIcon className="size-3.5" />
                            </Button>
                        )}
                    </div>

                    {fileTree.map((node) => (
                        <FileTreeNode
                            key={node.path}
                            node={node}
                            onRemove={canManage ? setFileToRemove : undefined}
                            onSelect={handleFileSelect}
                            selectedPath={selectedFilePath}
                        />
                    ))}
                </div>

                <div className="flex min-w-0 flex-1 flex-col overflow-hidden">
                    <AiSkillFileContent
                        content={isContentDirty ? latestContentRef.current : fileContent}
                        editorLanguage={isMarkdown ? 'markdown' : editorLanguage}
                        isFileContentLoading={isFileContentLoading}
                        onChange={(value) => {
                            setIsContentDirty(true);
                            latestContentRef.current = value ?? '';
                        }}
                        readOnly={!canManage}
                        selectedFilePath={selectedFilePath}
                        showMarkdownPreview={isMarkdown && viewMode === 'preview'}
                    />
                </div>
            </div>

            {showDeleteDialog && (
                <AiSkillDeleteAlertDialog
                    onClose={() => setShowDeleteDialog(false)}
                    onDelete={async () => {
                        setShowDeleteDialog(false);

                        await handleDelete();
                    }}
                />
            )}

            {fileToRemove && (
                <AlertDialog
                    confirmLabel="Remove"
                    description={`This action cannot be undone. This will permanently remove "${fileToRemove}" from the skill.`}
                    onCancel={() => setFileToRemove(null)}
                    onConfirm={async () => {
                        const path = fileToRemove;

                        setFileToRemove(null);

                        await handleRemoveFile(path);
                    }}
                    open
                />
            )}

            {showAddFileDialog && (
                <AiSkillFileAddDialog
                    existingPaths={filePaths}
                    onAdd={async (path) => {
                        setShowAddFileDialog(false);

                        await handleAddFile(path);
                    }}
                    onClose={() => setShowAddFileDialog(false)}
                />
            )}
        </div>
    );
};

interface AiSkillDetailEmbeddedProps {
    skillId: string;
}

/**
 * Read-only rendering of a skill's file tree and content, used when `AiSkillDetail` is embedded
 * outside the settings route (e.g. inside the AI Hub resource panel). It fetches directly by the
 * given `skillId` instead of going through the route-driven `useAiSkillDetail` hook, so it does not
 * touch the settings page's toolbar/copilot/navigation state.
 */
const AiSkillDetailEmbedded = ({skillId}: AiSkillDetailEmbeddedProps) => {
    const [selectedFilePath, setSelectedFilePath] = useState<string | null>(null);

    const {data: skillData} = useAiSkillQuery({id: skillId});
    const {data: filePathsData} = useAiSkillFilePathsQuery({id: skillId});
    const {data: fileContentData, isLoading: isFileContentLoading} = useAiSkillFileContentQuery(
        {id: skillId, path: selectedFilePath ?? ''},
        {enabled: !!selectedFilePath}
    );

    const skill = skillData?.aiSkill;
    const filePaths = useMemo(() => filePathsData?.aiSkillFilePaths ?? [], [filePathsData]);
    const fileTree = useMemo(() => buildFileTree(filePaths), [filePaths]);
    const fileContent = fileContentData?.aiSkillFileContent ?? '';
    const isMarkdown = selectedFilePath ? isMarkdownPath(selectedFilePath) : false;
    const editorLanguage = useMemo(
        () => (selectedFilePath ? getFileLanguage(selectedFilePath) : 'plaintext'),
        [selectedFilePath]
    );

    useEffect(() => {
        if (selectedFilePath !== null || filePaths.length === 0) {
            return;
        }

        const skillMdPath = findDefaultFilePath(filePaths);

        if (skillMdPath) {
            setSelectedFilePath(skillMdPath);
        }
    }, [filePaths, selectedFilePath]);

    if (!skill) {
        return (
            <div className="flex flex-1 items-center justify-center">
                <LoadingIcon />
            </div>
        );
    }

    return (
        <div className="flex min-h-0 flex-1 overflow-hidden">
            <div className="w-60 shrink-0 border-r border-r-border/50 py-2 pr-2">
                {fileTree.map((node) => (
                    <FileTreeNode
                        key={node.path}
                        node={node}
                        onSelect={setSelectedFilePath}
                        selectedPath={selectedFilePath}
                    />
                ))}
            </div>

            <div className="flex min-w-0 flex-1 flex-col overflow-hidden">
                <AiSkillFileContent
                    content={fileContent}
                    editorLanguage={editorLanguage}
                    isFileContentLoading={isFileContentLoading}
                    onChange={() => {}}
                    readOnly
                    selectedFilePath={selectedFilePath}
                    showMarkdownPreview={isMarkdown}
                />
            </div>
        </div>
    );
};

interface AiSkillDetailProps {
    skillId?: string;
}

const AiSkillDetail = ({skillId}: AiSkillDetailProps = {}) => {
    if (skillId) {
        return <AiSkillDetailEmbedded skillId={skillId} />;
    }

    return <AiSkillDetailRoute />;
};

export default AiSkillDetail;
