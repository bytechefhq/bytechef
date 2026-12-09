interface PublishableVersionI {
    status?: string | null;
    version?: number | null;
}

export default function hasNewerPublishedVersion(
    versions: PublishableVersionI[] | undefined,
    currentVersion: number | null | undefined
): boolean {
    if (currentVersion == null) {
        return false;
    }

    return (versions ?? []).some(
        (version) => version.status === 'PUBLISHED' && (version.version ?? 0) > currentVersion
    );
}
