import EmptyList from '@/components/EmptyList';
import TemplateRetryButton from '@/pages/automation/template/components/TemplateRetryButton';
import {getLoadErrorMessage} from '@/pages/automation/template/utils/getLoadErrorMessage';
import {CircleAlertIcon, LayoutTemplateIcon} from 'lucide-react';
import {Link, To} from 'react-router-dom';

interface TemplateLoadErrorProps {
    backLabel: string;
    backTo: To;
    error: unknown;
    isError: boolean;
    isFetching: boolean;
    onRetry: () => void;
}

const TemplateLoadError = ({backLabel, backTo, error, isError, isFetching, onRetry}: TemplateLoadErrorProps) => (
    <div className="flex size-full items-center justify-center bg-surface-main p-6">
        <EmptyList
            button={
                <div className="flex flex-wrap items-center justify-center gap-3">
                    {isError && <TemplateRetryButton isFetching={isFetching} onRetry={onRetry} />}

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
            message={isError ? getLoadErrorMessage(error) : 'It may have been removed or renamed.'}
            title={isError ? "Couldn't load this template" : 'Template not found'}
        />
    </div>
);

export default TemplateLoadError;
