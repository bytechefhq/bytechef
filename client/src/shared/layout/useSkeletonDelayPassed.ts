import {useEffect, useState} from 'react';

export const SKELETON_DELAY_MS = 400;

const skeletonDelay = {deadline: 0, location: ''};

const startSkeletonDelay = () => {
    const now = performance.now();
    const location = window.location.pathname + window.location.search;

    if (location !== skeletonDelay.location) {
        skeletonDelay.deadline = now + SKELETON_DELAY_MS;
        skeletonDelay.location = location;
    }

    return Math.max(0, skeletonDelay.deadline - now);
};

const useSkeletonDelayPassed = () => {
    const [skeletonDelayRemaining] = useState(startSkeletonDelay);
    const [skeletonDelayPassed, setSkeletonDelayPassed] = useState(skeletonDelayRemaining === 0);

    useEffect(() => {
        const timerId = setTimeout(() => setSkeletonDelayPassed(true), skeletonDelayRemaining);

        return () => clearTimeout(timerId);
    }, [skeletonDelayRemaining]);

    return skeletonDelayPassed;
};

export default useSkeletonDelayPassed;
