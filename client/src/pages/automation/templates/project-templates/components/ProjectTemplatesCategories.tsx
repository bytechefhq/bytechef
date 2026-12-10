import {GalleryCategoryI} from '@/pages/automation/templates/project-templates/utils/projectTemplateGallery';
import {Link, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

const CATEGORY_PARAM = 'category';

interface ProjectTemplatesCategoriesProps {
    activeCategoryId?: string;
    categories: GalleryCategoryI[];
    totalCount: number;
}

/**
 * The gallery's categories as links, so each filter is a URL: Back restores it and it can be shared. The search query
 * stays as it is.
 */
const ProjectTemplatesCategories = ({activeCategoryId, categories, totalCount}: ProjectTemplatesCategoriesProps) => {
    const [searchParams] = useSearchParams();

    const searchFor = (categoryId?: string) => {
        const nextSearchParams = new URLSearchParams(searchParams);

        if (categoryId) {
            nextSearchParams.set(CATEGORY_PARAM, categoryId);
        } else {
            nextSearchParams.delete(CATEGORY_PARAM);
        }

        const nextSearch = nextSearchParams.toString();

        return nextSearch ? `?${nextSearch}` : '';
    };

    const items = [{count: totalCount, id: undefined, label: 'All'}, ...categories];

    return (
        <nav
            aria-label="Template categories"
            className="flex shrink-0 gap-1 overflow-x-auto border-b border-stroke-neutral-secondary bg-surface-neutral-primary px-4 py-2 md:w-60 md:flex-col md:overflow-x-visible md:overflow-y-auto md:border-r md:border-b-0 md:px-3 md:py-5"
        >
            {items.map((item) => {
                const selected = item.id === activeCategoryId;

                return (
                    <Link
                        aria-current={selected ? 'page' : undefined}
                        className={twMerge(
                            'flex shrink-0 items-center justify-between gap-3 rounded-md px-2.5 py-1.5 text-sm whitespace-nowrap text-content-neutral-primary hover:bg-surface-neutral-primary-hover focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                            selected &&
                                'bg-surface-brand-secondary font-semibold text-content-brand-primary hover:bg-surface-brand-secondary',
                            item.count === 0 && !selected && 'text-content-neutral-secondary'
                        )}
                        key={item.id ?? 'all'}
                        replace
                        to={{search: searchFor(item.id)}}
                    >
                        <span>{item.label}</span>

                        <span aria-hidden="true" className="text-xs font-normal text-content-neutral-secondary">
                            {item.count}
                        </span>

                        <span className="sr-only">
                            {item.count === 1 ? ', 1 template' : `, ${item.count} templates`}
                        </span>
                    </Link>
                );
            })}
        </nav>
    );
};

export default ProjectTemplatesCategories;
