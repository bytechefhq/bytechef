export function cutText(text: string, maximumLength: number) {
    if (text.length <= maximumLength) {
        return text;
    }

    const cut = text.slice(0, maximumLength);

    return /[\ud800-\udbff]$/.test(cut) ? cut.slice(0, -1) : cut;
}
