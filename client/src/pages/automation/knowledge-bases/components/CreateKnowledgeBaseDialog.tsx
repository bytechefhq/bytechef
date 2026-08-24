import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
    DialogTrigger,
} from '@/components/Dialog';
import {Input} from '@/components/Input/Input';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import useCreateKnowledgeBaseDialog from '@/pages/automation/knowledge-bases/components/hooks/useCreateKnowledgeBaseDialog';
import {COMMAND_INTENT_KEYS} from '@/shared/command-bar/types';
import {useCommandIntent} from '@/shared/command-bar/useCommandIntent';
import {cn} from '@/shared/util/cn-utils';
import {handleActivationKeyDown} from '@/shared/util/keyboard-utils';
import {Loader2, X} from 'lucide-react';
import {ReactNode} from 'react';

interface CreateKnowledgeBaseDialogProps {
    claimsCreateIntent?: boolean;
    trigger?: ReactNode;
    workspaceId: string;
}

const CreateKnowledgeBaseDialog = ({
    claimsCreateIntent = false,
    trigger,
    workspaceId,
}: CreateKnowledgeBaseDialogProps) => {
    const {
        canSubmit,
        createMutation,
        description,
        formatFileSize,
        handleFileChange,
        handleOpenChange,
        handleSubmit,
        maxChunkSize,
        minChunkSizeChars,
        name,
        open,
        overlapSize,
        removeFile,
        selectedFiles,
        setDescription,
        setMaxChunkSize,
        setMinChunkSizeChars,
        setName,
        setOpen,
        setOverlapSize,
        uploading,
    } = useCreateKnowledgeBaseDialog({workspaceId});

    useCommandIntent(COMMAND_INTENT_KEYS.knowledgeBaseCreate, () => setOpen(true), claimsCreateIntent);

    return (
        <Dialog onOpenChange={handleOpenChange} open={open}>
            <DialogTrigger asChild>{trigger ?? <Button>Create Knowledge Base</Button>}</DialogTrigger>

            <DialogContent size="md">
                <DialogMain>
                    <DialogHeader
                        description="Configure chunking settings and optionally upload initial documents."
                        title="Create Knowledge Base"
                    />

                    <DialogBody>
                        <div className="space-y-4 py-4">
                            <div className="space-y-2">
                                <Label htmlFor="name">Name</Label>

                                <Input
                                    disabled={uploading}
                                    id="name"
                                    onChange={(e) => setName(e.target.value)}
                                    placeholder="New KB"
                                    value={name}
                                />
                            </div>

                            <div className="space-y-2">
                                <Label htmlFor="description">Description</Label>

                                <Textarea
                                    disabled={uploading}
                                    id="description"
                                    onChange={(e) => setDescription(e.target.value)}
                                    placeholder="Describe this knowledge base (optional)"
                                    value={description}
                                />
                            </div>

                            <div className="grid grid-cols-2 gap-4">
                                <div className="space-y-2">
                                    <Label htmlFor="minChunkSizeChars">Min Chunk Size (characters)</Label>

                                    <Input
                                        disabled={uploading}
                                        id="minChunkSizeChars"
                                        onChange={(e) => setMinChunkSizeChars(e.target.value)}
                                        type="number"
                                        value={minChunkSizeChars}
                                    />
                                </div>

                                <div className="space-y-2">
                                    <Label htmlFor="maxChunkSize">Max Chunk Size (tokens)</Label>

                                    <Input
                                        disabled={uploading}
                                        id="maxChunkSize"
                                        onChange={(e) => setMaxChunkSize(e.target.value)}
                                        type="number"
                                        value={maxChunkSize}
                                    />
                                </div>
                            </div>

                            <div className="space-y-2">
                                <Label htmlFor="overlapSize">Overlap Size (tokens)</Label>

                                <Input
                                    disabled={uploading}
                                    id="overlapSize"
                                    onChange={(e) => setOverlapSize(e.target.value)}
                                    type="number"
                                    value={overlapSize}
                                />
                            </div>

                            <div className="space-y-2">
                                <Label>Upload Documents</Label>

                                <div
                                    className={cn(
                                        'flex flex-col items-center justify-center rounded-lg border-2 border-dashed border-stroke-neutral-tertiary p-6',
                                        uploading
                                            ? 'cursor-not-allowed opacity-50'
                                            : 'cursor-pointer hover:bg-surface-neutral-primary-hover'
                                    )}
                                    onClick={() => !uploading && document.getElementById('file-upload')?.click()}
                                    onKeyDown={handleActivationKeyDown}
                                    role="button"
                                    tabIndex={0}
                                >
                                    <p className="text-sm text-content-neutral-secondary">
                                        Drop files here or click to browse
                                    </p>

                                    <p className="mt-1 text-xs text-content-neutral-tertiary">
                                        Supported: PDF, DOC, DOCX, TXT, CSV, XLS, XLSX, MD, PPT, PPTX, HTML
                                    </p>

                                    <input
                                        accept=".pdf,.doc,.docx,.txt,.csv,.xls,.xlsx,.md,.ppt,.pptx,.html,.htm"
                                        className="hidden"
                                        disabled={uploading}
                                        id="file-upload"
                                        multiple
                                        onChange={handleFileChange}
                                        type="file"
                                    />
                                </div>
                            </div>

                            {selectedFiles.length > 0 && (
                                <div className="space-y-2">
                                    <Label>Selected Files</Label>

                                    <div className="max-h-[200px] space-y-2 overflow-y-auto">
                                        {selectedFiles.map((file, idx) => (
                                            <div
                                                className="flex items-center justify-between rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary p-2 px-3"
                                                key={idx}
                                            >
                                                <div className="flex flex-1 items-center space-x-2 overflow-hidden">
                                                    <span className="truncate text-sm font-medium">
                                                        {file.file.name}
                                                    </span>

                                                    <span className="text-xs text-content-neutral-tertiary">
                                                        {formatFileSize(file.file.size)}
                                                    </span>
                                                </div>

                                                <div className="ml-2 flex items-center space-x-2">
                                                    {(file.status === 'uploading' || file.status === 'processing') && (
                                                        <div className="flex items-center space-x-2">
                                                            <span className="text-xs text-content-neutral-tertiary">
                                                                {file.status === 'uploading'
                                                                    ? 'Uploading...'
                                                                    : 'Processing...'}
                                                            </span>

                                                            <Loader2 className="h-4 w-4 animate-spin text-content-neutral-tertiary" />
                                                        </div>
                                                    )}

                                                    {file.status === 'completed' && (
                                                        <div className="flex h-4 w-4 items-center justify-center rounded-full bg-green-500">
                                                            <svg
                                                                className="h-3 w-3 text-content-onsurface-primary"
                                                                fill="none"
                                                                stroke="currentColor"
                                                                viewBox="0 0 24 24"
                                                            >
                                                                <path
                                                                    d="M5 13l4 4L19 7"
                                                                    strokeLinecap="round"
                                                                    strokeLinejoin="round"
                                                                    strokeWidth="2"
                                                                />
                                                            </svg>
                                                        </div>
                                                    )}

                                                    {file.status === 'error' && (
                                                        <div className="flex items-center space-x-2">
                                                            <span className="text-xs text-content-destructive">
                                                                {file.statusMessage || 'Error'}
                                                            </span>
                                                        </div>
                                                    )}

                                                    {!uploading && (
                                                        <button
                                                            className="rounded-full p-1 hover:bg-surface-neutral-secondary-hover"
                                                            onClick={() => removeFile(idx)}
                                                        >
                                                            <X className="h-4 w-4 text-content-neutral-secondary" />
                                                        </button>
                                                    )}
                                                </div>
                                            </div>
                                        ))}
                                    </div>
                                </div>
                            )}
                        </div>
                    </DialogBody>

                    <DialogFooter>
                        <Button disabled={uploading} onClick={() => setOpen(false)} variant="ghost">
                            Cancel
                        </Button>

                        <Button disabled={!canSubmit || createMutation.isPending || uploading} onClick={handleSubmit}>
                            {uploading
                                ? `Uploading ${selectedFiles.filter((file) => file.status === 'completed').length}/${selectedFiles.length}...`
                                : createMutation.isPending
                                  ? 'Creating...'
                                  : 'Create'}
                        </Button>
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default CreateKnowledgeBaseDialog;
