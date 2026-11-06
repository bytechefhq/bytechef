export const formatBytes = (bytes: number): string => {
    if (!bytes) {
        return '0 B';
    }

    const units = ['B', 'KB', 'MB', 'GB', 'TB'];
    const exponent = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1);
    const value = bytes / Math.pow(1024, exponent);

    return `${value.toFixed(value >= 10 || exponent === 0 ? 0 : 1)} ${units[exponent]}`;
};

export const formatDate = (value: number | string | null | undefined): string => {
    if (value == null) {
        return '';
    }

    const millis = typeof value === 'number' ? value : Number(value);

    if (Number.isNaN(millis)) {
        return '';
    }

    return new Date(millis).toLocaleString();
};
