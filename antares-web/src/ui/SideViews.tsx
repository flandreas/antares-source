import { X } from 'lucide-react'
import { engine } from '../core/engine'
import type { EditorState, SideView } from '../core/types'
import { useEngineCanvas } from './engineCanvas'
import { t } from '../i18n/en/common'

/** Sub-circuits opened in their own views, stacked next to the circuit (like the desktop's side panels). */
export function SideViews({ state }: { state: EditorState }) {
	const count = state.sideViews.length
	if (count === 0) return null
	return (
		<div className="side-views">
			{state.sideViews.map((view) => (
				<SideViewPanel key={view.id} view={view} />
			))}
		</div>
	)
}

function SideViewPanel({ view }: { view: SideView }) {
	const canvas = useEngineCanvas('bindSideCanvas', [view.id])
	return (
		<section className="side-view" style={view.color ? { borderColor: view.color } : undefined}>
			<header>
				<span className="side-view-dot" style={view.color ? { background: view.color } : undefined} />
				<span className="truncate">{view.title}</span>
				<button type="button" className="icon-btn small" title={t('closeView')} onClick={() => void engine.api.closeSideView(view.id)}>
					<X size={14} />
				</button>
			</header>
			<canvas ref={canvas} className="side-view-canvas" />
		</section>
	)
}
