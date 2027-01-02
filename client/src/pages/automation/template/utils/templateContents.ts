export const DATA_SYNCS_DIRECTORY = 'data-syncs';

const CONTENT_LABELS = new Map<string, {plural: string; singular: string}>([
    ['agents', {plural: 'agents', singular: 'agent'}],
    [DATA_SYNCS_DIRECTORY, {plural: 'data syncs', singular: 'data sync'}],
]);

export interface TemplateContentI {
    count: number;
    directory: string;
}

export const getContentLabel = ({count, directory}: TemplateContentI): string => {
    const contentLabel = CONTENT_LABELS.get(directory);

    if (!contentLabel) {
        return `${count} ${directory.replaceAll('-', ' ')}`;
    }

    return `${count} ${count === 1 ? contentLabel.singular : contentLabel.plural}`;
};
