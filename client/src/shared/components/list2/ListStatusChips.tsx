import {twMerge} from 'tailwind-merge';

export interface ListStatusChipOptionI {
    label: string;
    value?: string;
}

interface ListStatusChipsProps {
    label: string;
    onChange: (value?: string) => void;
    options: ListStatusChipOptionI[];
    value?: string;
}

const ListStatusChips = ({label, onChange, options, value}: ListStatusChipsProps) => (
    <div aria-label={label} className="flex flex-wrap items-center gap-1" role="group">
        {options.map((option) => {
            const selected = (option.value || undefined) === (value || undefined);

            return (
                <button
                    aria-pressed={selected}
                    className={twMerge(
                        'h-7 rounded-full border border-stroke-neutral-secondary px-3 text-xs font-medium text-content-neutral-secondary transition-colors hover:bg-surface-neutral-primary-hover focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                        selected &&
                            'border-stroke-brand-primary bg-surface-brand-secondary text-content-brand-primary hover:bg-surface-brand-secondary'
                    )}
                    key={option.value || 'all'}
                    onClick={() => onChange(option.value)}
                    type="button"
                >
                    {option.label}
                </button>
            );
        })}
    </div>
);

export default ListStatusChips;
