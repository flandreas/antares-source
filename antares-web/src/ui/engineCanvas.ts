import { useCallback, useRef } from 'react'
import { attachCanvas, type AttachOptions } from '../core/canvasHost'
import { engine } from '../core/engine'

/**
 * A ref for a `<canvas>` that the engine draws, bound with the Kotlin method at [path] (e.g. 'bindSideCanvas')
 * called with [args] and the canvas. Each canvas element is handed over once and released when it unmounts.
 */
export function useEngineCanvas(path: string, args: unknown[] = [], options?: AttachOptions): (canvas: HTMLCanvasElement | null) => void {
	const detach = useRef<(() => void) | null>(null)
	const latest = useRef({ path, args, options })
	latest.current = { path, args, options }
	return useCallback((canvas: HTMLCanvasElement | null) => {
		detach.current?.()
		detach.current = null
		if (canvas) {
			const { path, args, options } = latest.current
			detach.current = attachCanvas(engine, canvas, { path: path.split('.'), args }, options)
		}
	}, [])
}
