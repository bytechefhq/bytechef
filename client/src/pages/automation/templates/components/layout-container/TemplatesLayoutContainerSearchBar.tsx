import {Input} from '@/components/Input/Input';
import {useTemplatesFilters} from '@/pages/automation/templates/hooks/useTemplatesFilters';
import {Search} from 'lucide-react';
import {ChangeEvent, useState} from 'react';
import {useDebouncedCallback} from 'use-debounce';

export function TemplatesLayoutContainerSearchBar({placeholder}: {placeholder: string}) {
    const {query, setQuery} = useTemplatesFilters();

    const [inputValue, setInputValue] = useState(query ?? '');
    const [syncedQuery, setSyncedQuery] = useState(query);

    // The query can change without typing (Back, a shared link); show what the results are filtered by.
    if (query !== syncedQuery) {
        setSyncedQuery(query);
        setInputValue(query ?? '');
    }

    const updateQuery = useDebouncedCallback((value: string) => setQuery(value), 600);

    const handleInputChange = (event: ChangeEvent<HTMLInputElement>) => {
        setInputValue(event.target.value);

        updateQuery(event.target.value);
    };

    return (
        <div className="relative mx-auto max-w-2xl">
            <Search className="absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />

            <Input
                className="h-12 border-border bg-background pl-10"
                onChange={handleInputChange}
                placeholder={placeholder}
                value={inputValue}
            />
        </div>
    );
}
