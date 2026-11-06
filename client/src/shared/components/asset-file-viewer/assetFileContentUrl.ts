export const getAssetFileContentUrl = (
    fileId: string,
    {contentRevision, inline = false}: {contentRevision?: string; inline?: boolean} = {}
): string => {
    const searchParams = new URLSearchParams();

    if (inline) {
        searchParams.set('disposition', 'inline');
    }

    if (contentRevision) {
        searchParams.set('revision', contentRevision);
    }

    const query = searchParams.toString();

    return `/api/automation/internal/asset-files/${fileId}/content${query ? `?${query}` : ''}`;
};
