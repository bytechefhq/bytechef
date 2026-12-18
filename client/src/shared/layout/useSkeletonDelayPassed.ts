import {useLayoutEffect, useState} from 'react';

export const SKELETON_DELAY_MS = 600;

const SKELETON_SWAP_MS = 50;

const loadingPhase = {deadline: 0, endedAt: Number.NEGATIVE_INFINITY, skeletonCount: 0};

const enterLoadingPhase = () => {
    const now = performance.now();

    const continuesPhase = loadingPhase.skeletonCount > 0 || now - loadingPhase.endedAt < SKELETON_SWAP_MS;

    if (!continuesPhase || now < loadingPhase.deadline) {
        loadingPhase.deadline = now + SKELETON_DELAY_MS;
    }

    loadingPhase.skeletonCount += 1;

    return Math.max(0, loadingPhase.deadline - now);
};

const leaveLoadingPhase = () => {
    loadingPhase.endedAt = performance.now();
    loadingPhase.skeletonCount -= 1;
};

const useSkeletonDelayPassed = () => {
    const [skeletonDelayPassed, setSkeletonDelayPassed] = useState(false);

    useLayoutEffect(() => {
        const remainingDelay = enterLoadingPhase();

        if (remainingDelay === 0) {
            setSkeletonDelayPassed(true);

            return leaveLoadingPhase;
        }

        const timerId = setTimeout(() => setSkeletonDelayPassed(true), remainingDelay);

        return () => {
            clearTimeout(timerId);

            leaveLoadingPhase();
        };
    }, []);

    return skeletonDelayPassed;
};

export default useSkeletonDelayPassed;
