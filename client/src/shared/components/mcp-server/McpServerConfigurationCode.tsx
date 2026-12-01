import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Card} from '@/components/ui/card';
import {AlertTriangleIcon, CheckIcon, CopyIcon, RefreshCwIcon} from 'lucide-react';
import {useEffect, useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

interface McpServerConfigurationCodePropsI {
    codeSnippet: string;
    onRefresh?: () => void;
    sensitive?: boolean;
}

const McpServerConfigurationCode = ({codeSnippet, onRefresh, sensitive = true}: McpServerConfigurationCodePropsI) => {
    const [copied, setCopied] = useState(false);
    const [refreshed, setRefreshed] = useState(false);
    const [showRefreshDialog, setShowRefreshDialog] = useState(false);

    const copiedTimeoutRef = useRef<ReturnType<typeof setTimeout>>(undefined);
    const refreshedTimeoutRef = useRef<ReturnType<typeof setTimeout>>(undefined);

    const handleCopy = () => {
        void navigator.clipboard.writeText(codeSnippet);

        setCopied(true);

        clearTimeout(copiedTimeoutRef.current);

        copiedTimeoutRef.current = setTimeout(() => setCopied(false), 2000);
    };

    const handleRefreshConfirm = () => {
        setShowRefreshDialog(false);
        setRefreshed(true);

        clearTimeout(refreshedTimeoutRef.current);

        refreshedTimeoutRef.current = setTimeout(() => setRefreshed(false), 300);

        onRefresh?.();
    };

    useEffect(
        () => () => {
            clearTimeout(copiedTimeoutRef.current);
            clearTimeout(refreshedTimeoutRef.current);
        },
        []
    );

    return (
        <Card className="relative gap-0 overflow-hidden border-border bg-card py-0">
            <div className="flex items-center justify-between border-b border-border bg-muted/30 px-4 py-2">
                <div className="flex items-center gap-2">
                    {sensitive && (
                        <Tooltip>
                            <TooltipTrigger>
                                <Badge
                                    className="flex items-center gap-1 border border-destructive"
                                    icon={<AlertTriangleIcon className="size-4 text-destructive" />}
                                    label="Sensitive"
                                    styleType="outline-outline"
                                />
                            </TooltipTrigger>

                            <TooltipContent>
                                This URL gives access to your tools and data. Only share it with trusted applications.
                            </TooltipContent>
                        </Tooltip>
                    )}
                </div>

                <div className="flex items-center gap-2">
                    {onRefresh && (
                        <button
                            aria-label="Regenerate server URL"
                            className="rounded p-1 hover:bg-muted"
                            disabled={refreshed}
                            onClick={() => setShowRefreshDialog(true)}
                        >
                            <RefreshCwIcon
                                className={twMerge('size-4 text-muted-foreground', refreshed && 'animate-spin')}
                            />
                        </button>
                    )}

                    <button
                        aria-label="Copy server URL"
                        className="rounded p-1 hover:bg-muted"
                        disabled={refreshed}
                        onClick={handleCopy}
                    >
                        {copied ? (
                            <CheckIcon className="size-4" />
                        ) : (
                            <CopyIcon className="size-4 text-muted-foreground" />
                        )}
                    </button>
                </div>
            </div>

            <pre className="overflow-x-auto p-4">
                <div className="relative max-w-(--breakpoint-lg)">
                    <code className="font-mono text-sm leading-relaxed text-foreground">{codeSnippet}</code>
                </div>
            </pre>

            <AlertDialog
                confirmLabel="Regenerate"
                description="The current URL stops working immediately. Every application that uses it must be updated with the new URL."
                onCancel={() => setShowRefreshDialog(false)}
                onConfirm={handleRefreshConfirm}
                open={showRefreshDialog}
                title="Regenerate server URL?"
            />
        </Card>
    );
};

export default McpServerConfigurationCode;
