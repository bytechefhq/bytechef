export const getHttpMethodBadgeColor = (method?: string | null): string => {
    switch (method?.toUpperCase()) {
        case 'GET':
            return 'bg-surface-brand-secondary text-content-brand-primary';
        case 'POST':
            return 'bg-surface-success-secondary text-content-success-primary';
        case 'PUT':
            return 'bg-surface-warning-secondary text-content-warning-primary';
        case 'PATCH':
            return 'bg-orange-50 text-orange-700 dark:bg-orange-950 dark:text-orange-400';
        case 'DELETE':
            return 'bg-surface-destructive-secondary text-content-destructive-primary';
        default:
            return 'bg-surface-neutral-secondary text-content-neutral-primary';
    }
};
