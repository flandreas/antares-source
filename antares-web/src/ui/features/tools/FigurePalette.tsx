// Ready-made figures for symbols (desktop: `FigureGroupsPanel`): gate outlines, multiplexer, ALU, … A click adds the
// figure in the middle of the symbol.
import { useEffect, useRef, useState } from 'react'
import { engine } from '../../../core/engine'
import { t } from '../../../i18n/en/tools'

interface FigureGroup {
	name: string
	figures: Array<{ id: string; name: string }>
}

const THUMB_W = 64
const THUMB_H = 48

/** Thumbnails by figure id, rendered once per page (they don't depend on the circuit). */
const thumbnails = new Map<string, Promise<string>>()

function thumbnail(id: string): Promise<string> {
	let url = thumbnails.get(id)
	if (!url) {
		url = engine.call<string>(['tools', 'figureThumbnail'], id, THUMB_W, THUMB_H, window.devicePixelRatio || 1).catch(() => '')
		thumbnails.set(id, url)
	}
	return url
}

function Figure({ id, name, onPick }: { id: string; name: string; onPick: () => void }) {
	const [url, setUrl] = useState('')
	useEffect(() => {
		let cancelled = false
		void thumbnail(id).then((u) => !cancelled && setUrl(u))
		return () => {
			cancelled = true
		}
	}, [id])
	return (
		<button type="button" className="figure-item" title={name} aria-label={name} onClick={onPick}>
			{url ? <img src={url} alt="" width={THUMB_W} height={THUMB_H} /> : <span className="figure-placeholder" />}
			<span className="figure-name truncate">{name}</span>
		</button>
	)
}

export function FigurePalette({ onClose }: { onClose: () => void }) {
	const [groups, setGroups] = useState<FigureGroup[] | null>(null)
	const ref = useRef<HTMLDivElement>(null)

	useEffect(() => {
		void engine.api.tools.figures().then((json) => setGroups(JSON.parse(json) as FigureGroup[]))
	}, [])

	// Closes on Escape and on a press outside (the toggle button handles its own presses)
	useEffect(() => {
		const onKey = (e: KeyboardEvent) => {
			if (e.key !== 'Escape') return
			e.stopPropagation()
			onClose()
		}
		const onDown = (e: PointerEvent) => {
			const target = e.target as Element | null
			if (!ref.current?.contains(target) && !target?.closest('.figure-toggle')) onClose()
		}
		window.addEventListener('keydown', onKey, true)
		window.addEventListener('pointerdown', onDown, true)
		return () => {
			window.removeEventListener('keydown', onKey, true)
			window.removeEventListener('pointerdown', onDown, true)
		}
	}, [onClose])

	return (
		<div ref={ref} className="figure-palette" role="dialog" aria-label={t('figures')}>
			{groups?.map((g) => (
				<section key={g.name}>
					<h3>{g.name}</h3>
					<div className="figure-grid">
						{g.figures.map((f) => (
							<Figure
								key={f.id}
								id={f.id}
								name={f.name}
								onPick={() => {
									void engine.api.tools.placeFigure(f.id)
									onClose()
								}}
							/>
						))}
					</div>
				</section>
			))}
			<p className="figure-hint subtle">{t('figuresHint')}</p>
		</div>
	)
}
