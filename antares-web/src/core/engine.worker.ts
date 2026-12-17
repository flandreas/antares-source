// Entry point of the engine worker: the Kotlin editor, simulation and canvas drawing run here, off the page's thread.
import { EngineHost } from './engineHost'
import type { FromWorker, ToWorker } from './protocol'

interface WorkerScope {
	postMessage(message: FromWorker, transfer: Transferable[]): void
	onmessage: ((e: MessageEvent<ToWorker>) => void) | null
}

const scope = self as unknown as WorkerScope
const host = new EngineHost((message, transfer) => scope.postMessage(message, transfer ?? []))
scope.onmessage = (e) => host.handle(e.data)
