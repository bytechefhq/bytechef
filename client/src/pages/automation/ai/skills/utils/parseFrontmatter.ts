import {parse} from 'yaml';

export interface ParsedFrontmatterI {
    body: string;
    frontmatter: Record<string, string> | null;
    rawFrontmatter: string | null;
}

function parseFrontmatterYaml(rawFrontmatter: string): Record<string, string> | null {
    try {
        const fields: unknown = parse(rawFrontmatter, {schema: 'failsafe'});

        if (!fields || typeof fields !== 'object' || Array.isArray(fields)) {
            return null;
        }

        return Object.fromEntries(
            Object.entries(fields)
                .filter((entry): entry is [string, string] => typeof entry[1] === 'string')
                .map(([key, value]) => [key, value.trim()])
        );
    } catch {
        return null;
    }
}

export default function parseFrontmatter(content: string): ParsedFrontmatterI {
    const frontmatterMatch = content.match(/^---\r?\n([\s\S]*?)\r?\n---\r?\n([\s\S]*)$/);

    if (!frontmatterMatch) {
        return {body: content, frontmatter: null, rawFrontmatter: null};
    }

    const yamlFrontmatter = parseFrontmatterYaml(frontmatterMatch[1]);

    if (yamlFrontmatter) {
        return {
            body: frontmatterMatch[2].trim(),
            frontmatter: yamlFrontmatter,
            rawFrontmatter: frontmatterMatch[1],
        };
    }

    const frontmatterLines = frontmatterMatch[1].split('\n');
    const frontmatter: Record<string, string> = {};

    for (const line of frontmatterLines) {
        const colonIndex = line.indexOf(':');

        if (colonIndex > 0) {
            const key = line.substring(0, colonIndex).trim();
            const value = line.substring(colonIndex + 1).trim();

            frontmatter[key] = value.replace(/^"|"$/g, '');
        }
    }

    return {body: frontmatterMatch[2].trim(), frontmatter, rawFrontmatter: frontmatterMatch[1]};
}
