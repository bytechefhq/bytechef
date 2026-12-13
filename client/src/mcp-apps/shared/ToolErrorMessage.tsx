interface ToolErrorMessageProps {
    details?: string;
    title: string;
}

export default function ToolErrorMessage({details, title}: ToolErrorMessageProps) {
    return (
        <div
            className="flex h-full flex-col items-center justify-center gap-2 overflow-auto bg-surface-neutral-primary p-4 text-center text-sm"
            role="alert"
        >
            <p className="font-semibold text-content-destructive-primary">{title}</p>

            {details && <p className="break-words whitespace-pre-wrap text-content-neutral-secondary">{details}</p>}
        </div>
    );
}
