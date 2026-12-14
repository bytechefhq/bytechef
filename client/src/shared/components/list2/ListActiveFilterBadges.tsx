import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {XIcon} from 'lucide-react';

export interface ListActiveFilterI {
    id: string;
    label: string;
    onClear: () => void;
}

interface ListActiveFilterBadgesProps {
    filters: ListActiveFilterI[];
    onResetFilters: () => void;
}

const ListActiveFilterBadges = ({filters, onResetFilters}: ListActiveFilterBadgesProps) => {
    if (filters.length === 0) {
        return null;
    }

    return (
        <div className="flex flex-wrap items-center gap-2">
            {filters.map((filter) => (
                <Badge className="text-xs" key={filter.id} styleType="primary-outline">
                    <span>{filter.label}</span>

                    <Button
                        aria-label={`Clear filter ${filter.label}`}
                        className="ml-1 size-4 p-0"
                        icon={<XIcon className="size-3" />}
                        onClick={filter.onClear}
                        size="iconXxs"
                        variant="ghost"
                    />
                </Badge>
            ))}

            {filters.length > 1 && <Button label="Clear all" onClick={onResetFilters} size="xs" variant="link" />}
        </div>
    );
};

export default ListActiveFilterBadges;
