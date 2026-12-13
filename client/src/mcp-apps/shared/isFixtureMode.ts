export function isFixtureMode(): boolean {
    return (
        new URLSearchParams(window.location.search).has('fixture') || (import.meta.env.DEV && window.parent === window)
    );
}
