import { useState } from 'react'
import { BookMarked, Download, MoreHorizontal, Pencil, Plus, SquarePen, Trash2, Upload } from 'lucide-react'
import { engine } from '../../../core/engine'
import { DialogFrame, dialogs } from '../../Dialogs'
import { MenuButton } from '../../Menu'
import { libraryApi, useUserLibraries, type LibraryImport } from './api'
import { deleteLibrary, exportLibrary, importLibrary, openLibrary, renameLibrary } from './actions'
import { t } from '../../../i18n/en/library'

/** Shows the user's libraries (desktop: `ShowLibrariesDialogAction` with `LibraryPersistencePanel`). */
export function showLibraryManager(): Promise<null> {
	return dialogs.custom<null>((done) => <LibraryManager onClose={() => done(null)} />, 'library-manager')
}

/**
 * Lists the user's own libraries: reusable circuits that projects can use like the built-in components.
 * Libraries can be created, edited (opened like a project), renamed, deleted, exported and imported as `.acl` files.
 */
function LibraryManager({ onClose }: { onClose: () => void }) {
	const libraries = useUserLibraries()
	const simulating = engine.state.mode === 'simulate'

	const create = async () => {
		const uuid = await createLibrary()
		if (uuid) {
			void openLibrary(uuid)
			onClose()
		}
	}

	return (
		<DialogFrame title={t('yourLibrariesTitle')} onCancel={onClose} wide>
			<div className="dialog-body library-manager">
				<p className="subtle library-intro">
					{t('managerIntroBefore')}
					<em>{t('componentLibraries')}</em>
					{t('managerIntroAfter')}
				</p>
				<div className="library-manager-actions">
					<button type="button" className="btn btn-primary" onClick={() => void create()}>
						<Plus size={15} /> {t('newLibrary')}
					</button>
					<button type="button" className="btn" onClick={() => void importLibrary()}>
						<Upload size={15} /> {t('importLibraryFile')}
					</button>
				</div>
				{libraries === undefined ? null : libraries.length === 0 ? (
					<div className="library-empty">
						<BookMarked size={22} />
						<p>{t('noLibraries')}</p>
					</div>
				) : (
					<ul className="user-library-list">
						{libraries.map((lib) => (
							<li key={lib.uuid} className={lib.isOpen ? 'current' : ''}>
								<BookMarked size={16} className="user-library-icon" />
								<div className="library-text">
									<strong className="truncate">{lib.name}</strong>
									{lib.description && <span className="subtle clamp-2">{lib.description}</span>}
								</div>
								{lib.isOpen ? (
									<span className="pill">{t('open')}</span>
								) : (
									<button
										type="button"
										className="btn btn-sm"
										disabled={simulating}
										onClick={() => {
											void openLibrary(lib.uuid)
											onClose()
										}}
										title={t('openToEdit')}
									>
										<SquarePen size={14} /> {t('edit')}
									</button>
								)}
								<MenuButton
									className="icon-btn small"
									title={t('more')}
									align="right"
									entries={() => [
										{ label: t('renameEllipsis'), icon: <Pencil size={15} />, onSelect: () => void renameLibrary(lib.uuid, lib.name) },
										{ label: t('exportAcl'), icon: <Download size={15} />, onSelect: () => void exportLibrary(lib.uuid, lib.name) },
										'separator',
										{
											label: t('deleteEllipsis'),
											icon: <Trash2 size={15} />,
											danger: true,
											disabled: lib.isOpen,
											onSelect: () => void deleteLibrary(lib.uuid, lib.name),
										},
									]}
								>
									<MoreHorizontal size={15} />
								</MenuButton>
							</li>
						))}
					</ul>
				)}
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn" onClick={onClose}>
					{t('close')}
				</button>
			</div>
		</DialogFrame>
	)
}

/** Asks for name, description and base library of a new library (desktop: `CreateLibraryPanel`). Returns its UUID. */
export async function createLibrary(): Promise<string | null> {
	const [libraries, bases] = await Promise.all([libraryApi.list(), libraryApi.imports()])
	const existing = libraries.map((l) => l.name)
	const info = await dialogs.custom<{ name: string; description: string; base: string }>((done) => (
		<CreateLibraryDialog existing={existing} bases={bases} done={done} />
	))
	if (!info) return null
	return (await libraryApi.create(info.name, info.description, info.base)) || null
}

function CreateLibraryDialog({
	existing,
	bases,
	done,
}: {
	existing: string[]
	bases: LibraryImport[]
	done: (info: { name: string; description: string; base: string } | null) => void
}) {
	const [name, setName] = useState(() => {
		const base = t('defaultLibraryName')
		let candidate = base
		for (let i = 2; existing.includes(candidate); i++) candidate = `${base} ${i}`
		return candidate
	})
	const [description, setDescription] = useState('')
	const [base, setBase] = useState(() => bases.find((b) => b.isDefault)?.uuid ?? '')
	const [touched, setTouched] = useState(false)
	const error = !name.trim() ? t('enterName') : existing.includes(name.trim()) ? t('libraryExists') : null
	return (
		<DialogFrame title={t('newLibrary')} onCancel={() => done(null)}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					setTouched(true)
					if (!error) done({ name: name.trim(), description, base })
				}}
			>
				<div className="dialog-body library-form">
					<label className="field">
						<span className="field-label">{t('name')}</span>
						<input className="input" value={name} autoFocus onFocus={(e) => e.target.select()} onChange={(e) => setName(e.target.value)} />
						{touched && error && <span className="field-error">{error}</span>}
					</label>
					<label className="field">
						<span className="field-label">{t('description')}</span>
						<textarea className="input" rows={3} value={description} onChange={(e) => setDescription(e.target.value)} />
					</label>
					<label className="field">
						<span className="field-label">{t('componentsFrom')}</span>
						<select className="input select" value={base} onChange={(e) => setBase(e.target.value)}>
							<option value="">{t('none')}</option>
							{bases.map((b) => (
								<option key={b.uuid} value={b.uuid}>
									{b.name}
								</option>
							))}
						</select>
						<span className="field-hint">{t('componentsFromHint')}</span>
					</label>
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={() => done(null)}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-primary">
						{t('createAndEdit')}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}
