import { execFileSync } from 'node:child_process'
import { mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const ids = ['terms', 'privacy', 'safety']
const fields = ['path', 'revision', 'date', 'requires_reacceptance']
const manifestPath = 'versions.yaml'
const utf8 = new TextDecoder('utf-8', { fatal: true })

function decode(bytes) {
  return utf8.decode(bytes).replace(/\r\n/g, '\n')
}

function readManifest(source) {
  // The manifest uses YAML block mappings with plain keys and scalar values.
  const entries = new Map()
  let entry
  for (const [index, line] of source.split('\n').entries()) {
    if (/^\s*(#.*)?$/.test(line)) continue
    const header = /^([a-z]+(?:-[1-9]\d*)?):$/.exec(line)
    if (header && !entries.has(header[1])) {
      entry = new Map()
      entries.set(header[1], entry)
      continue
    }
    const field = /^ {2}([a-z_]+): (\S+)$/.exec(line)
    if (!field || !entry || !fields.includes(field[1]) || entry.has(field[1])) {
      throw Error(`${manifestPath}:${index + 1}: invalid or duplicate entry`)
    }
    entry.set(field[1], field[2])
  }
  return entries
}

export function readLegal(read, paths) {
  const editions = Object.fromEntries(ids.map(id => [id, []]))
  const current = new Map()
  const expectedPaths = new Set([manifestPath])
  for (const [key, entry] of readManifest(read(manifestPath))) {
    const [id, archivedRevision] = key.split('-')
    if (!ids.includes(id)) throw Error(`Unknown legal document: ${key}`)
    const path = entry.get('path')
    const expectedPath = archivedRevision ? `archive/ru/${archivedRevision}/${id}.md` : `ru/${id}.md`
    const revision = Number(entry.get('revision'))
    const date = /^"(\d{4}-\d{2}-\d{2})"$/.exec(entry.get('date'))?.[1]
    const parsedDate = new Date(date)
    const reacceptance = entry.get('requires_reacceptance')
    if (path !== expectedPath || !Number.isSafeInteger(revision) || revision < 1 ||
        String(revision) !== entry.get('revision') ||
        (archivedRevision && Number(archivedRevision) !== revision) ||
        !date || Number.isNaN(parsedDate.getTime()) || parsedDate.toISOString().slice(0, 10) !== date ||
        !['true', 'false'].includes(reacceptance)) {
      throw Error(`${manifestPath}: invalid metadata for ${key}`)
    }
    const source = read(path)
    const title = /^# ([^\n]+)\n\n/.exec(source)?.[1]
    if (!title || !/[а-яё]/iu.test(title) || !source.slice(title.length + 4).trim()) {
      throw Error(`${path}: expected a Russian title and document body`)
    }
    const edition = { id, path, revision, date, reacceptance: reacceptance === 'true', source, title }
    editions[id].push(edition)
    expectedPaths.add(path)
    if (!archivedRevision) current.set(id, edition)
  }
  for (const id of ids) {
    const history = editions[id].sort((a, b) => a.revision - b.revision)
    if (!current.has(id)) throw Error(`Missing current legal document: ${id}`)
    if (history.at(-1) !== current.get(id) || !history[0].reacceptance ||
        history.some((edition, index) => edition.revision !== index + 1 ||
          (index > 0 && edition.date < history[index - 1].date))) {
      throw Error(`Invalid revision history for ${id}`)
    }
  }
  for (const path of paths) {
    if (!expectedPaths.has(path)) throw Error(`Unlisted legal document: ${path}`)
  }
  return editions
}

export function verifyHistory(previous, next) {
  for (const id of ids) {
    for (const before of previous[id]) {
      const after = next[id][before.revision - 1]
      if (!after || after.source !== before.source || after.date !== before.date ||
          after.reacceptance !== before.reacceptance) {
        throw Error(`Keep the original text, date and consent flag for ${id} revision ${before.revision}`)
      }
    }
  }
}

export function apkFiles(editions) {
  const files = new Map()
  const manifest = {}
  for (const id of ids) {
    const history = editions[id]
    const { path, revision, date, source } = history.at(-1)
    const requiredRevision = history.findLast(edition => edition.reacceptance).revision
    manifest[id] = { path, revision, date, requiredRevision }
    files.set(`legal/${path}`, source)
  }
  files.set('legal/versions.json', JSON.stringify(manifest, null, 2) + '\n')
  return files
}

function escapeHtml(text) {
  return text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;').replaceAll("'", '&#39;')
}

function inlineHtml(markdown, prefix) {
  return markdown.split(/(\[[^\]\n]+\]\([^()\s]+\))/g).map(part => {
    const link = /^\[([^\]]+)\]\(([^)]+)\)$/.exec(part)
    if (!link) return escapeHtml(part)
    const [, label, target] = link
    const id = ids.find(id => target === `${id}.md`)
    if (!id && !target.startsWith('https://')) throw Error(`Unsupported legal link: ${target}`)
    const href = id ? `${prefix}${id}.html` : target
    return `<a href="${escapeHtml(href)}">${escapeHtml(label)}</a>`
  }).join('')
}

function page(title, content) {
  return `<!doctype html>
<html lang="ru">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${escapeHtml(title)}</title>
<style>
  html { color-scheme: light dark; }
  body { max-width: 46rem; margin: 0 auto; padding: 1.5rem; font: 1rem/1.65 system-ui, sans-serif; }
  h1, h2 { line-height: 1.2; }
  a { text-underline-offset: .15em; }
</style>
<main>
${content}
</main>
</html>
`
}

function documentPage(edition, prefix) {
  const blocks = edition.source.trim().split(/\n\s*\n/)
  const title = `<h1>${escapeHtml(edition.title)}</h1>`
  const metadata = `<p>Редакция ${edition.revision} от <time datetime="${edition.date}">${edition.date}</time></p>`
  const body = blocks.slice(1).map(block => {
    if (/^## [^\n]+$/.test(block)) return `<h2>${inlineHtml(block.slice(3), prefix)}</h2>`
    if (/^(?:#|[-*] |\d+\. |\x60)/m.test(block)) {
      throw Error(`${edition.path}: use paragraphs, second-level headings and links`)
    }
    return `<p>${inlineHtml(block, prefix)}</p>`
  }).join('\n')
  return page(edition.title, `<nav><a href="${prefix}index.html">Документы Fitty</a></nav>\n${title}\n${metadata}\n${body}`)
}

export function siteFiles(editions) {
  const files = new Map()
  const sections = ids.map(id => {
    const history = editions[id]
    const current = history.at(-1)
    files.set(`${id}.html`, documentPage(current, ''))
    const links = history.toReversed().map(edition => {
      const path = `archive/${id}/${edition.revision}.html`
      files.set(path, documentPage(edition, '../../'))
      const status = edition === current ? ' · действующая' : ''
      return `<li><a href="${path}">Редакция ${edition.revision} от ${edition.date}</a>${status}</li>`
    })
    return `<section><h2><a href="${id}.html">${escapeHtml(current.title)}</a></h2>\n<ul>\n${links.join('\n')}\n</ul></section>`
  })
  files.set('index.html', page('Документы Fitty', `<h1>Документы Fitty</h1>\n${sections.join('\n')}`))
  return files
}

function previousEditions(root, ref) {
  const git = (...args) => execFileSync('git', args, { cwd: root })
  const commit = decode(git('rev-parse', '--verify', '--end-of-options', `${ref}^{commit}`)).trim()
  const paths = decode(git('ls-tree', '-r', '-z', '--name-only', commit, '--', 'legal/'))
    .split('\0').filter(Boolean).map(path => path.slice('legal/'.length))
  if (!paths.includes(manifestPath)) return undefined
  return readLegal(path => decode(git('show', `${commit}:legal/${path}`)), paths.filter(path => path.endsWith('.md')))
}

function main([target, output, base]) {
  if (!['apk', 'site'].includes(target) || !output) {
    throw Error('Usage: node scripts/legal.mjs <apk|site> <output-directory> [base-ref]')
  }
  const root = fileURLToPath(new URL('../', import.meta.url))
  const legal = join(root, 'legal')
  const paths = readdirSync(legal, { recursive: true })
    .filter(path => path.endsWith('.md')).map(path => path.replaceAll('\\', '/'))
  const editions = readLegal(path => decode(readFileSync(join(legal, path))), paths)
  if (base) {
    const previous = previousEditions(root, base)
    if (previous) verifyHistory(previous, editions)
  }
  const files = target === 'apk' ? apkFiles(editions) : siteFiles(editions)
  for (const [path, content] of files) {
    const destination = join(output, path)
    mkdirSync(dirname(destination), { recursive: true })
    writeFileSync(destination, content)
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  try {
    main(process.argv.slice(2))
  } catch (error) {
    console.error(error.message)
    process.exitCode = 1
  }
}
