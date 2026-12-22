import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import {CircleAlertIcon, LayoutTemplateIcon, Loader2Icon, RefreshCwIcon} from 'lucide-react';
import {Link, To} from 'react-router-dom';

interface TemplateLoadErrorProps {
    backLabel: string;
    backTo: To;
    error: unknown;
    isError: boolean;
    isFetching: boolean;
    onRetry: () => void;
}

const TemplateLoadError = ({backLabel, backTo, error, isError, isFetching, onRetry}: TemplateLoadErrorProps) => {
    const errorMessage = error instanceof Error && error.message ? error.message.replace(/\.$/, '') : undefined;

    return (
        <div className="flex size-full items-center justify-center bg-surface-main p-6">
            <EmptyList
                button={
                    <div className="flex flex-wrap items-center justify-center gap-3">
                        {isError && (
                            <Button
                                disabled={isFetching}
                                icon={isFetching ? <Loader2Icon className="animate-spin" /> : <RefreshCwIcon />}
                                label={isFetching ? 'Trying again…' : 'Try again'}
                                onClick={onRetry}
                                variant="outline"
                            />
                        )}

                        <Link className="text-sm text-content-brand-primary hover:underline" to={backTo}>
                            {backLabel}
                        </Link>
                    </div>
                }
                icon={
                    isError ? (
                        <CircleAlertIcon className="size-10 text-content-destructive-primary" />
                    ) : (
                        <LayoutTemplateIcon className="size-10 text-content-neutral-secondary" />
                    )
                }
                message={
                    isError
                        ? `${errorMessage ? `${errorMessage}. ` : ''}Check your connection and try again.`
                        : 'It may have been removed or renamed.'
                }
                title={isError ? "Couldn't load this template" : 'Template not found'}
            />
        </div>
    );
};

export default TemplateLoadError;
