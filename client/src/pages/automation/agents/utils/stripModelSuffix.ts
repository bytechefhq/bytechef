const MODEL_SUFFIX = 'Model';

const stripModelSuffix = (title: string): string => {
    if (!title.endsWith(MODEL_SUFFIX)) {
        return title;
    }

    const prefix = title.slice(0, -MODEL_SUFFIX.length);
    const trimmedPrefix = prefix.trimEnd();

    return trimmedPrefix.length < prefix.length ? trimmedPrefix : title;
};

export default stripModelSuffix;
