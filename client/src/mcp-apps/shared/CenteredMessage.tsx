interface CenteredMessageProps {
    children: string;
}

export default function CenteredMessage({children}: CenteredMessageProps) {
    return (
        <div className="flex h-full items-center justify-center bg-surface-neutral-primary text-sm text-content-neutral-secondary">
            {children}
        </div>
    );
}
