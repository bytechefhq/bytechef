import Button from '@/components/Button/Button';
import {CollapsibleTrigger} from '@/components/ui/collapsible';
import {ChevronRightIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

interface ListItemExpandButtonProps {
    className?: string;
    disabled?: boolean;
    hidden?: boolean;
    label: string;
}

const ListItemExpandButton = ({className, disabled, hidden, label}: ListItemExpandButtonProps) => {
    if (hidden) {
        return (
            <span
                aria-hidden="true"
                className={twMerge('mr-3 size-5 flex-none', className)}
                data-testid="list-item-expand-placeholder"
            />
        );
    }

    return (
        <CollapsibleTrigger asChild disabled={disabled} onClick={(event) => event.stopPropagation()}>
            <Button
                aria-label={label}
                className={twMerge(
                    'group/expand mr-3 flex-none data-[state=open]:bg-surface-brand-secondary data-[state=open]:text-content-brand-primary',
                    className
                )}
                data-interactive
                icon={<ChevronRightIcon className="duration-300 group-data-[state=open]/expand:rotate-90" />}
                size="iconXxs"
                variant="ghost"
            />
        </CollapsibleTrigger>
    );
};

export default ListItemExpandButton;
