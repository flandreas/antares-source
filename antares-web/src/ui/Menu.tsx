import { useEffect, useLayoutEffect, useRef, useState, type ReactNode, type RefObject } from 'react'
import { createPortal } from 'react-dom'
import { ArrowLeft, ChevronRight } from 'lucide-react'
import { formatShortcut, isTouch } from './hooks'
import { t } from '../i18n/en/common'

/** Active floating menus and popovers; opening a new one or a modal closes the others. */
const openMenuClosers = new Set<() => void>()

/** Closes all currently open floating menus and popovers, except [except] if given. */
export function closeAllMenus(except?: () => void) {
	for (const close of [...openMenuClosers]) {
		if (close !== except) close()
	}
}

/** Registers a floating menu or popover closer and immediately dismisses any other open menus. */
export function registerOpenMenu(close: () => void): () => void {
	closeAllMenus(close)
	openMenuClosers.add(close)
	return () => {
		openMenuClosers.delete(close)
	}
}

/** A menu entry: an item, a separator, a heading, or a group of entries shown in place when chosen (a submenu). */
export type MenuEntry = MenuItem | 'separator' | { heading: string } | MenuGroup

/** Entries that open in place of the menu, with a way back, e.g. "Arrange ▸". */
export interface MenuGroup {
	label: string
	icon?: ReactNode
	children: MenuEntry[]
}

type MenuItem = {
			label: string
			icon?: ReactNode
			shortcut?: string
			disabled?: boolean
			danger?: boolean
			checked?: boolean
			/** Renders a trailing chevron indicating a submenu opens in place. */
			submenu?: boolean
			/** When true, selecting the item swaps menus in place instead of closing. */
			keepOpen?: boolean
			/** Subtle styling for a submenu "Back" navigation entry. */
			back?: boolean
			/** On desktop, the group this entry opens as a flyout next to the menu (instead of [onSelect]). */
			flyout?: MenuGroup
			onSelect: () => void
	  }

type PanelEntry = MenuItem | 'separator' | { heading: string }

export type MenuCloseReason = 'escape' | 'outside' | 'select' | 'tab'

interface MenuProps {
	entries: MenuEntry[]
	/** Viewport position of the menu's top-left corner (adjusted to stay on screen). */
	x: number
	y: number
	onClose: (reason?: MenuCloseReason) => void
	/** Optional handler for ArrowLeft (e.g. returning to a parent menu). */
	onBack?: () => void
	/** Optional handler for ArrowRight on an entry without submenu (e.g. the next menu of a menu bar). */
	onForward?: () => void
	/** Trigger element so clicking it toggles closed instead of closing and immediately reopening. */
	triggerRef?: RefObject<HTMLElement | null>
	minWidth?: number
	/**
	 * Leaves out the icons (check marks stay). Menus of commands are plain, like the menu bar; menus that create items
	 * keep the item kinds' icons.
	 */
	plain?: boolean
}

/** A flyout submenu: closed and positioned by its parent menu, which handles outside clicks for both. */
interface NestedProps {
	/** Left edge to use instead of [MenuProps.x] when the flyout doesn't fit right of its parent */
	flipX?: number
	/** Whether the flyout takes the keyboard focus (opened with the keyboard or a click, not by hovering) */
	focused?: boolean
	/** Called when the pointer moves into the flyout */
	onEnter?: () => void
}

/** Hovering a submenu entry this long opens its flyout, so passing over it on the way elsewhere doesn't. */
const FLYOUT_DELAY = 150

/** Minimum top offset so floating menus never cover the top bar. */
function menuMinTop(): number {
	const topbar = document.querySelector('.topbar')
	if (!topbar) return 8
	const rect = topbar.getBoundingClientRect()
	return rect.height > 0 ? Math.ceil(rect.bottom) + 4 : 8
}

/** Moves focus back to the visible circuit/symbol canvas if no modal, menu, or text input took focus. */
export function focusActiveCanvas() {
	requestAnimationFrame(() => {
		if (document.querySelector('.dialog-backdrop, .menu, .projects-home')) return
		const active = document.activeElement
		if (active instanceof HTMLElement && (active.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(active.tagName))) return
		document.querySelector<HTMLCanvasElement>('canvas.editor-canvas:not(.hidden)')?.focus({ preventScroll: true })
	})
}

/**
 * A floating menu, used for dropdowns and context menus. On desktop, groups open as flyouts next to the menu (on hover,
 * click or →); on touch screens they open in place, with a Back entry and ←.
 */
export function Menu(props: MenuProps & NestedProps) {
	const [path, setPath] = useState<MenuGroup[]>([])
	const group = path[path.length - 1]
	const back = () => setPath(path.slice(0, -1))
	const flatten = (entries: MenuEntry[]): PanelEntry[] =>
		entries.map((e) =>
			typeof e === 'object' && 'children' in e
				? {
						label: e.label,
						icon: e.icon,
						submenu: true,
						keepOpen: true,
						disabled: e.children.length === 0,
						flyout: isTouch ? undefined : e,
						onSelect: () => setPath([...path, e]),
					}
				: e,
		)
	const entries: PanelEntry[] = group
		? [
				{ label: t('back'), icon: <ArrowLeft size={15} />, back: true, keepOpen: true, onSelect: back },
				'separator',
				{ heading: group.label },
				...flatten(group.children),
			]
		: flatten(props.entries)
	return <MenuPanel key={path.length} {...props} entries={entries} onBack={group ? back : props.onBack} />
}

function MenuPanel({
	entries: rawEntries,
	x,
	y,
	onClose,
	onBack,
	onForward,
	triggerRef,
	minWidth = 200,
	plain,
	flipX,
	focused = true,
	onEnter,
}: Omit<MenuProps, 'entries'> & NestedProps & { entries: PanelEntry[] }) {
	const nested = flipX !== undefined
	// Drop leading, trailing and repeated separators that come from combining entry groups
	const entries: PanelEntry[] = []
	for (const e of rawEntries) {
		if (e === 'separator' && (entries.length === 0 || entries[entries.length - 1] === 'separator')) continue
		entries.push(e)
	}
	if (entries[entries.length - 1] === 'separator') entries.pop()

	const selectable = entries
		.map((e, i) => (typeof e === 'object' && 'onSelect' in e && !e.disabled ? i : -1))
		.filter((i) => i >= 0)

	const ref = useRef<HTMLDivElement>(null)
	const itemRefs = useRef<Array<HTMLButtonElement | null>>([])
	const [layout, setLayout] = useState<{ x: number; y: number; maxHeight: number }>(() => {
		const top = Math.max(menuMinTop(), y)
		return { x, y: top, maxHeight: Math.max(120, window.innerHeight - top - 8) }
	})
	// Touch-opened menus start without a highlighted row, which would look pressed
	const highlightFirst = focused && !isTouch
	const [active, setActive] = useState(() => (highlightFirst ? (selectable[0] ?? -1) : -1))
	/** The open flyout submenu: the index of its entry and where it opens */
	const [flyout, setFlyout] = useState<{ index: number; x: number; y: number; flipX: number; focused: boolean } | null>(null)
	const flyoutTimer = useRef(0)
	useEffect(() => () => clearTimeout(flyoutTimer.current), [])
	const openFlyout = (index: number, focus: boolean) => {
		clearTimeout(flyoutTimer.current)
		const rect = itemRefs.current[index]?.getBoundingClientRect()
		if (!rect) return
		setFlyout({ index, x: rect.right - 2, y: rect.top - 5, flipX: rect.left + 2, focused: focus })
	}
	const closeFlyout = (refocus: boolean) => {
		clearTimeout(flyoutTimer.current)
		const index = flyout?.index
		setFlyout(null)
		if (refocus && index !== undefined) focusIndex(index)
	}
	// Fades the edges that have more entries to scroll to (long menus on short screens)
	const [more, setMore] = useState({ above: false, below: false })
	const updateMore = () => {
		const el = ref.current
		if (!el) return
		const next = { above: el.scrollTop > 1, below: el.scrollTop + el.clientHeight < el.scrollHeight - 1 }
		setMore((old) => (old.above === next.above && old.below === next.below ? old : next))
	}
	useLayoutEffect(updateMore)

	const stateRef = useRef({ entries, selectable, active, onClose, onBack, onForward, flyout, openFlyout })
	stateRef.current = { entries, selectable, active, onClose, onBack, onForward, flyout, openFlyout }

	const focusIndex = (index: number) => {
		setActive(index)
		if (index >= 0) {
			const item = itemRefs.current[index]
			item?.focus({ preventScroll: true })
			item?.scrollIntoView({ block: 'nearest' })
		}
	}

	useLayoutEffect(() => {
		if (nested) return
		const closer = () => stateRef.current.onClose('outside')
		return registerOpenMenu(closer)
	}, [nested])

	useLayoutEffect(() => {
		const el = ref.current
		if (!el) return
		const position = () => {
			const minTop = menuMinTop()
			const naturalHeight = el.scrollHeight + 2
			const width = el.getBoundingClientRect().width
			// A flyout that doesn't fit right of its parent opens to the left
			const left = flipX !== undefined && x + width > window.innerWidth - 8 ? flipX - width : x
			const clampedX = Math.max(8, Math.min(left, window.innerWidth - width - 8))
			const spaceBelow = window.innerHeight - y - 8
			const top =
				naturalHeight <= spaceBelow
					? Math.max(minTop, y)
					: Math.max(minTop, window.innerHeight - naturalHeight - 8)
			const maxHeight = Math.max(120, window.innerHeight - top - 8)
			setLayout({ x: clampedX, y: top, maxHeight })
		}
		position()
		const first = stateRef.current.selectable[0]
		if (highlightFirst && first !== undefined) {
			setActive(first)
			itemRefs.current[first]?.focus({ preventScroll: true })
		} else if (focused) {
			el.focus({ preventScroll: true })
		}
		window.addEventListener('resize', position)
		return () => window.removeEventListener('resize', position)
	}, [x, y])

	useEffect(() => {
		const selectEntry = (entry: PanelEntry | undefined) => {
			if (!entry || typeof entry !== 'object' || !('onSelect' in entry) || entry.disabled) return
			if (entry.flyout) {
				stateRef.current.openFlyout(stateRef.current.entries.indexOf(entry), true)
				return
			}
			if (entry.keepOpen) {
				entry.onSelect()
				return
			}
			stateRef.current.onClose('select')
			entry.onSelect()
		}

		const onPointer = (e: PointerEvent) => {
			const target = e.target as Node | null
			// Clicks into this menu or one of its flyouts
			if (target instanceof Element && target.closest('.menu')) return
			if (triggerRef?.current?.contains(target)) return
			stateRef.current.onClose('outside')
		}
		const onBlur = () => stateRef.current.onClose('outside')
		const onKeyDown = (e: KeyboardEvent) => {
			const { entries: list, selectable: enabled, active: cur, onClose: close, onBack: back, onForward: forward, flyout: open } = stateRef.current
			// A focused flyout handles the keys (its handler runs after this one)
			if (open?.focused) return
			if (e.key === 'Escape') {
				e.preventDefault()
				e.stopPropagation()
				close('escape')
			} else if (e.key === 'Tab') {
				e.preventDefault()
				e.stopPropagation()
				close('tab')
			} else if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
				e.preventDefault()
				e.stopPropagation()
				if (enabled.length === 0) return
				const idx = enabled.indexOf(cur)
				const next = e.key === 'ArrowDown' ? (idx < 0 ? 0 : idx + 1) : idx < 0 ? enabled.length - 1 : idx - 1
				focusIndex(enabled[(next + enabled.length) % enabled.length]!)
			} else if (e.key === 'Home') {
				e.preventDefault()
				e.stopPropagation()
				if (enabled.length > 0) focusIndex(enabled[0]!)
			} else if (e.key === 'End') {
				e.preventDefault()
				e.stopPropagation()
				if (enabled.length > 0) focusIndex(enabled[enabled.length - 1]!)
			} else if (e.key === 'ArrowLeft' && back) {
				e.preventDefault()
				e.stopPropagation()
				back()
			} else if (e.key === 'ArrowRight') {
				const entry = cur >= 0 ? list[cur] : undefined
				if (typeof entry === 'object' && 'onSelect' in entry && entry.submenu && !entry.disabled) {
					e.preventDefault()
					e.stopPropagation()
					selectEntry(entry)
				} else if (forward) {
					e.preventDefault()
					e.stopPropagation()
					forward()
				}
			} else if ((e.key === 'Enter' || e.key === ' ') && cur >= 0) {
				e.preventDefault()
				e.stopPropagation()
				selectEntry(list[cur])
			}
		}
		if (!nested) {
			window.addEventListener('pointerdown', onPointer, true)
			window.addEventListener('blur', onBlur)
		}
		window.addEventListener('keydown', onKeyDown, true)
		return () => {
			window.removeEventListener('pointerdown', onPointer, true)
			window.removeEventListener('blur', onBlur)
			window.removeEventListener('keydown', onKeyDown, true)
		}
	}, [triggerRef, nested])

	const openGroup = flyout ? entries[flyout.index] : undefined
	const flyoutGroup = typeof openGroup === 'object' && 'flyout' in openGroup ? openGroup.flyout : undefined

	return createPortal(
		<div
			ref={ref}
			className={`menu${more.above ? ' more-above' : ''}${more.below ? ' more-below' : ''}`}
			role="menu"
			tabIndex={-1}
			style={{ left: layout.x, top: layout.y, minWidth, maxHeight: layout.maxHeight }}
			onContextMenu={(e) => e.preventDefault()}
			onScroll={updateMore}
			onPointerEnter={() => {
				clearTimeout(flyoutTimer.current)
				onEnter?.()
			}}
		>
			{entries.map((entry, i) => {
				if (entry === 'separator') return <div key={i} className="menu-separator" role="separator" />
				if ('heading' in entry)
					return (
						<div key={i} className="menu-heading">
							{entry.heading}
						</div>
					)
				return (
					<button
						key={i}
						ref={(el) => {
							itemRefs.current[i] = el
						}}
						type="button"
						role={entry.checked === undefined ? 'menuitem' : 'menuitemcheckbox'}
						aria-checked={entry.checked}
						aria-haspopup={entry.flyout ? 'menu' : undefined}
						aria-expanded={entry.flyout ? flyout?.index === i : undefined}
						tabIndex={active === i ? 0 : -1}
						className={`menu-item${entry.danger ? ' danger' : ''}${entry.back ? ' menu-back' : ''}${active === i || flyout?.index === i ? ' active' : ''}`}
						disabled={entry.disabled}
						onPointerEnter={(e) => {
							if (e.pointerType === 'touch') return
							if (!entry.disabled) focusIndex(i)
							// Hovering opens a flyout, or closes another, after a moment
							clearTimeout(flyoutTimer.current)
							if (entry.flyout && !entry.disabled) {
								if (flyout?.index !== i) flyoutTimer.current = window.setTimeout(() => openFlyout(i, false), FLYOUT_DELAY)
							} else if (flyout) {
								flyoutTimer.current = window.setTimeout(() => closeFlyout(false), FLYOUT_DELAY)
							}
						}}
						onClick={() => {
							if (entry.flyout) {
								openFlyout(i, true)
								return
							}
							if (entry.keepOpen) {
								entry.onSelect()
								return
							}
							onClose('select')
							entry.onSelect()
						}}
					>
						<span className="menu-icon">{entry.checked ? '✓' : plain && !entry.back ? null : entry.icon}</span>
						<span className="menu-label">{entry.label}</span>
						{entry.shortcut && <kbd className="menu-shortcut">{formatShortcut(entry.shortcut)}</kbd>}
						{entry.submenu && <ChevronRight size={14} className="menu-submenu-chevron" aria-hidden="true" />}
					</button>
				)
			})}
			{flyout && flyoutGroup && (
				<Menu
					key={flyout.index}
					entries={flyoutGroup.children}
					x={flyout.x}
					y={flyout.y}
					flipX={flyout.flipX}
					focused={flyout.focused}
					minWidth={180}
					plain={plain}
					onEnter={() => {
						clearTimeout(flyoutTimer.current)
						setFlyout((f) => (f && !f.focused ? { ...f, focused: true } : f))
					}}
					onBack={() => closeFlyout(true)}
					onClose={(reason) => (reason === 'escape' ? closeFlyout(true) : onClose(reason))}
				/>
			)}
		</div>,
		document.body,
	)
}

/** A button that opens a dropdown [Menu] below itself. */
export function MenuButton({
	entries,
	children,
	className = 'btn',
	title,
	ariaLabel,
	align = 'left',
	disabled,
	returnFocusToCanvas,
	plain,
}: {
	entries: () => MenuEntry[]
	children: ReactNode
	className?: string
	title?: string
	ariaLabel?: string
	align?: 'left' | 'right'
	disabled?: boolean
	returnFocusToCanvas?: boolean
	/** See [MenuProps.plain] */
	plain?: boolean
}) {
	const ref = useRef<HTMLButtonElement>(null)
	const [open, setOpen] = useState<{ x: number; y: number } | null>(null)
	return (
		<>
			<button
				ref={ref}
				type="button"
				className={`${className}${open ? ' pressed' : ''}`}
				title={title}
				aria-label={ariaLabel}
				disabled={disabled}
				aria-haspopup="menu"
				aria-expanded={!!open}
				onClick={() => {
					if (open) return setOpen(null)
					const r = ref.current!.getBoundingClientRect()
					setOpen({ x: align === 'left' ? r.left : r.right - 220, y: r.bottom + 4 })
				}}
			>
				{children}
			</button>
			{open && (
				<Menu
					entries={entries()}
					x={open.x}
					y={open.y}
					minWidth={220}
					plain={plain}
					triggerRef={ref}
					onClose={(reason) => {
						setOpen(null)
						if (reason === 'escape' || reason === 'tab') {
							ref.current?.focus({ preventScroll: true })
						} else if (reason === 'select' && returnFocusToCanvas) {
							focusActiveCanvas()
						}
					}}
				/>
			)}
		</>
	)
}
