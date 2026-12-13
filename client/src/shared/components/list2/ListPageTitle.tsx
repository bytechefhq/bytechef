interface ListPageTitleProps {
    count?: number;
    plural: string;
    singular: string;
    title: string;
}

const ListPageTitle = ({count, plural, singular, title}: ListPageTitleProps) => (
    <h1 className="flex items-baseline gap-2">
        <span className="truncate font-semibold">{title}</span>

        {count !== undefined && (
            <span
                aria-label={`${count} ${count === 1 ? singular : plural}`}
                className="text-base font-medium text-content-neutral-secondary tabular-nums"
            >
                {count}
            </span>
        )}
    </h1>
);

export default ListPageTitle;
