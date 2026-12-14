interface TimedExecutionI {
    endDate?: Date;
    startDate?: Date;
}

const formatExecutionDuration = (timedExecution?: TimedExecutionI): string | undefined => {
    const startTime = timedExecution?.startDate?.getTime();
    const endTime = timedExecution?.endDate?.getTime();

    if (!startTime || !endTime || endTime < startTime) {
        return undefined;
    }

    const durationMilliseconds = Math.round(endTime - startTime);

    if (durationMilliseconds < 1000) {
        return `${durationMilliseconds}ms`;
    }

    if (durationMilliseconds < 60_000) {
        return `${(durationMilliseconds / 1000).toFixed(1)}s`;
    }

    const minutes = Math.floor(durationMilliseconds / 60_000);
    const seconds = Math.round((durationMilliseconds % 60_000) / 1000);

    return `${minutes}m ${seconds}s`;
};

export default formatExecutionDuration;
