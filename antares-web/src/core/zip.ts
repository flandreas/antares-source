// Zip archives (de)compressed off the page's thread: fflate's asynchronous API runs the work in workers,
// so exporting or importing large projects doesn't freeze the UI.
import { unzip, zip, type AsyncUnzipOptions, type AsyncZippable, type Unzipped } from 'fflate'

export function zipAsync(entries: AsyncZippable, level: 0 | 6 | 9 = 6): Promise<Uint8Array> {
	return new Promise((resolve, reject) => zip(entries, { level }, (error, data) => (error ? reject(error) : resolve(data))))
}

export function unzipAsync(data: Uint8Array, options: AsyncUnzipOptions = {}): Promise<Unzipped> {
	return new Promise((resolve, reject) => unzip(data, options, (error, files) => (error ? reject(error) : resolve(files))))
}
