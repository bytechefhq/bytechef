import Button from '@/components/Button/Button';
import {TEMPLATE_CATEGORIES} from '@/pages/automation/templates/constants/templateCategories';
import {useTemplatesFilters} from '@/pages/automation/templates/hooks/useTemplatesFilters';

export function TemplatesLayoutContainerCategoryFilters() {
    const {category: activeCategory = 'all', setCategory} = useTemplatesFilters();

    return (
        <div className="flex flex-wrap gap-2">
            {TEMPLATE_CATEGORIES.map((category) => (
                <Button
                    className="rounded-full"
                    key={category.id}
                    onClick={() => setCategory(category.id === 'all' ? undefined : category.id)}
                    size="sm"
                    variant={category.id === activeCategory ? 'default' : 'outline'}
                >
                    {category.label}
                </Button>
            ))}
        </div>
    );
}
