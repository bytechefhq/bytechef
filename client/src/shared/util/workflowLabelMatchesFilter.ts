const workflowLabelMatchesFilter = (label: string | undefined, filterQuery: string) => {
    const normalizedFilterQuery = filterQuery.trim().toLowerCase();

    return !normalizedFilterQuery || (label || '').toLowerCase().includes(normalizedFilterQuery);
};

export default workflowLabelMatchesFilter;
