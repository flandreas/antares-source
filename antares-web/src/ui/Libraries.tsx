import { BookMarked, Settings2 } from 'lucide-react'
import { engine } from '../core/engine'
import { DialogFrame } from './Dialogs'
import { libraryApi, useLibraryImports, type LibraryImport } from './features/library/api'
import { showLibraryManager } from './features/library/LibraryManager'
import { pickFiles } from './projectActions'
import { t } from '../i18n/en/projects'

/**
 * Lets the user choose which libraries the open project (or library) uses: the built-in system libraries and
 * the user's own libraries (desktop: `AddLibraryToDesktopAction`, `RemoveLibraryAction`).
 */
export function LibrariesDialog({ onClose }: { onClose: () => void }) {
	const libraries = useLibraryImports()
	const system = libraries?.filter((l) => l.system) ?? []
	const own = libraries?.filter((l) => !l.system) ?? []
	const inLibrary = engine.state.project?.kind === 'library'
	const editable = engine.state.mode === 'edit'
	return (
		<DialogFrame title={t('componentLibraries')} onCancel={onClose}>
			<div className="dialog-body">
				<p className="libraries-intro">{inLibrary ? t('librariesIntroLibrary') : t('librariesIntroProject')}</p>
				<h3 className="library-section">{t('builtIn')}</h3>
				<ul className="library-list">
					{system.map((lib) => (
						<LibraryRow key={lib.uuid} lib={lib} editable={editable} />
					))}
				</ul>
				<h3 className="library-section">
					{t('yourLibraries')}
					<button
						type="button"
						className="link-btn"
						onClick={() => {
							onClose()
							void showLibraryManager()
						}}
					>
						<Settings2 size={13} /> {t('manage')}
					</button>
				</h3>
				{!libraries ? null : own.length === 0 ? (
					<p className="subtle library-none">
						<BookMarked size={14} /> {t('createOwnLibraries')}
					</p>
				) : (
					<ul className="library-list">
						{own.map((lib) =>
							lib.missing ? (
								<MissingLibraryRow key={lib.uuid} lib={lib} onImport={onClose} />
							) : (
								<LibraryRow key={lib.uuid} lib={lib} editable={editable} />
							),
						)}
					</ul>
				)}
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn btn-primary" onClick={onClose}>
					{t('done')}
				</button>
			</div>
		</DialogFrame>
	)
}

/** A library the open project uses that isn't in this browser, e.g. because the project was shared without it. */
function MissingLibraryRow({ lib, onImport }: { lib: LibraryImport; onImport: () => void }) {
	return (
		<li>
			<div className="library-text">
				<strong className="library-warning">{lib.name}</strong>
				<span className="subtle">{lib.file ? t('missingLibraryFileNote', lib.file) : t('missingLibraryNote')}</span>
				{/* The project files store only this, so it tells libraries apart that are only known by it */}
				<span className="subtle">{t('libraryId', lib.uuid)}</span>
			</div>
			<button
				type="button"
				className="btn btn-sm"
				onClick={() => {
					onImport()
					void pickFiles('.acl')
				}}
			>
				{t('importLibraryFile')}
			</button>
		</li>
	)
}

function LibraryRow({ lib, editable }: { lib: LibraryImport; editable: boolean }) {
	const note = lib.indirect
		? t('indirect')
		: lib.cyclic
			? t('cyclic')
			: lib.description
	const locked = lib.indirect || lib.cyclic || !editable
	return (
		<li>
			<div className="library-text">
				<strong>{lib.name}</strong>
				{note && <span className="subtle">{note}</span>}
			</div>
			<label className="switch" title={lib.indirect || lib.cyclic ? note : undefined}>
				<input
					type="checkbox"
					checked={lib.imported || lib.indirect}
					disabled={locked}
					aria-label={t('use', lib.name)}
					onChange={(e) => {
						void (e.target.checked ? libraryApi.addImport(lib.uuid) : libraryApi.removeImport(lib.uuid))
					}}
				/>
				<span className="switch-track" />
			</label>
		</li>
	)
}
