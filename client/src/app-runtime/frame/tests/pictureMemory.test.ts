import {beforeEach, describe, expect, it, vi} from 'vitest';

import {captureDomFunctions} from '../domFunctions';
import {type DrawingI, type PictureMemoryType, createPictureMemory} from '../files/pictureMemory';

const MEGABYTE = 1024 * 1024;

describe('pictureMemory', () => {
    let memory: PictureMemoryType;

    beforeEach(() => {
        memory = createPictureMemory(captureDomFunctions());
    });

    const createDrawing = (key: string, byteCount: number) => {
        const canvas = document.createElement('canvas');

        canvas.width = 20;
        canvas.height = 20;

        return {byteCount, canvas, key, onDrop: vi.fn<() => void>()};
    };

    const addDrawing = (key: string, byteCount: number) => {
        const drawing = createDrawing(key, byteCount);

        expect(memory.makeRoom(byteCount)).toBe(true);

        memory.add(drawing);

        return drawing;
    };

    const isDropped = ({canvas, onDrop}: {canvas: HTMLCanvasElement; onDrop: ReturnType<typeof vi.fn>}) => {
        expect(onDrop).toHaveBeenCalledTimes(canvas.width === 0 && canvas.height === 0 ? 1 : 0);

        return canvas.width === 0;
    };

    it('drops the drawings that are longest out of view, and only as many as it has to', () => {
        const drawings = ['a', 'b', 'c', 'd'].map((key) => addDrawing(key, 16 * MEGABYTE));

        for (const index of [2, 0, 1]) {
            memory.hide(drawings[index]);
        }

        expect(memory.makeRoom(16 * MEGABYTE)).toBe(true);
        expect(drawings.map(isDropped)).toEqual([false, false, true, false]);

        expect(memory.makeRoom(17 * MEGABYTE)).toBe(true);
        expect(drawings.map(isDropped)).toEqual([true, false, true, false]);
    });

    it('counts the time out of view again for a drawing that was seen in between', () => {
        const drawings = ['a', 'b', 'c', 'd'].map((key) => addDrawing(key, 16 * MEGABYTE));

        memory.hide(drawings[0]);
        memory.hide(drawings[1]);
        memory.show(drawings[0]);
        memory.hide(drawings[0]);

        memory.makeRoom(16 * MEGABYTE);

        expect(drawings.map(isDropped)).toEqual([false, true, false, false]);
    });

    it('never drops a drawing in view and drops nothing when that would not be enough', () => {
        const shownDrawing = addDrawing('a', 40 * MEGABYTE);
        const hiddenDrawing = addDrawing('b', 20 * MEGABYTE);

        memory.hide(hiddenDrawing);

        expect(memory.getRoom()).toBe(24 * MEGABYTE);
        expect(memory.makeRoom(24 * MEGABYTE + 1)).toBe(false);
        expect([shownDrawing, hiddenDrawing].map(isDropped)).toEqual([false, false]);

        expect(memory.makeRoom(24 * MEGABYTE)).toBe(true);
        expect([shownDrawing, hiddenDrawing].map(isDropped)).toEqual([false, true]);
    });

    it('gives a part of the free room only', () => {
        addDrawing('a', 24 * MEGABYTE);

        expect(memory.makeRoom(10 * MEGABYTE + 1, 0.25)).toBe(false);
        expect(memory.makeRoom(10 * MEGABYTE, 0.25)).toBe(true);
    });

    it('finds only drawings that belong to no picture', () => {
        const drawing: DrawingI = addDrawing('a', MEGABYTE);
        const onDrop = vi.fn();

        memory.hide(drawing);

        expect(memory.take('a', onDrop)).toBeUndefined();

        drawing.onDrop = undefined;

        expect(memory.take('b', onDrop)).toBeUndefined();
        expect(memory.take('a', onDrop)).toBe(drawing);
        expect(memory.take('a', onDrop)).toBeUndefined();
        expect(drawing.onDrop).toBe(onDrop);
    });

    it('counts a tiny drawing as 16 KB, so that their number has an end', () => {
        const drawings = Array.from({length: 4096}, (_, index) => addDrawing(String(index), 4));

        expect(memory.getRoom()).toBe(0);

        drawings.forEach(memory.hide);

        expect(memory.makeRoom(4)).toBe(true);
        expect(drawings.filter(isDropped)).toEqual([drawings[0]]);
    });

    it('lets everything go', () => {
        const drawings = ['a', 'b'].map((key) => addDrawing(key, MEGABYTE));

        memory.hide(drawings[1]);
        memory.clear();

        expect(drawings.map(isDropped)).toEqual([true, true]);
        expect(memory.getRoom()).toBe(64 * MEGABYTE);
        expect(memory.take('b', vi.fn())).toBeUndefined();
    });
});
