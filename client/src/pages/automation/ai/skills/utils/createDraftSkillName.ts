const MAX_SLUG_LENGTH = 40;

export default function createDraftSkillName(brief: string, uniqueSuffix: string): string {
    const slug = brief
        .toLowerCase()
        .replace(/[^a-z0-9]+/g, '-')
        .replace(/^-+|-+$/g, '')
        .slice(0, MAX_SLUG_LENGTH)
        .replace(/-+$/g, '');

    return `${slug || 'new-skill'}-${uniqueSuffix}`;
}
