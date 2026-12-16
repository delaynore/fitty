import assert from 'node:assert/strict'
import { posix } from 'node:path'
import test from 'node:test'
import { apkFiles, readLegal, siteFiles, verifyHistory } from './legal.mjs'

const ids = ['terms', 'privacy', 'safety']

function fixture() {
  const sources = new Map()
  sources.set('versions.yaml', ids.map(id => record(id, 1, '2026-12-15', true)).join(''))
  for (const id of ids) {
    sources.set(`ru/${id}.md`, '# Документ\n\n## Раздел\n\nТекст & [Политика](privacy.md).\n')
  }
  return sources
}

function record(id, revision, date, required, archived = false) {
  const key = archived ? `${id}-${revision}` : id
  const path = archived ? `archive/ru/${revision}/${id}.md` : `ru/${id}.md`
  return `${key}:\n  path: ${path}\n  revision: ${revision}\n  date: "${date}"\n  requires_reacceptance: ${required}\n`
}

function revise(sources, id, revision, date, required) {
  const previous = load(sources)[id].at(-1)
  const currentRecord = record(id, previous.revision, previous.date, previous.reacceptance)
  const archive = record(id, previous.revision, previous.date, previous.reacceptance, true)
  sources.set('versions.yaml',
    sources.get('versions.yaml').replace(currentRecord, record(id, revision, date, required)) + archive)
  sources.set(`archive/ru/${previous.revision}/${id}.md`, previous.source)
  sources.set(previous.path, `# Документ\n\nТекст редакции ${revision}.\n`)
}

function load(sources) {
  return readLegal(path => {
    assert.ok(sources.has(path), `missing ${path}`)
    return sources.get(path)
  }, sources.keys())
}

test('all current Russian documents are included in APK assets', () => {
  const sources = fixture()
  const files = apkFiles(load(sources))
  assert.equal(files.size, 4)
  const manifest = JSON.parse(files.get('legal/versions.json'))
  assert.deepEqual(Object.keys(manifest), ids)
  for (const id of ids) {
    assert.deepEqual(manifest[id], {
      path: `ru/${id}.md`,
      revision: 1,
      date: '2026-12-15',
      requiredRevision: 1,
    })
    assert.equal(files.get(`legal/${manifest[id].path}`), sources.get(manifest[id].path))
  }
})

test('the consent threshold stays at the latest required revision', () => {
  const sources = fixture()
  revise(sources, 'terms', 2, '2026-12-16', true)
  revise(sources, 'terms', 3, '2026-12-17', false)
  const files = apkFiles(load(sources))
  assert.deepEqual(JSON.parse(files.get('legal/versions.json')).terms, {
    path: 'ru/terms.md',
    revision: 3,
    date: '2026-12-17',
    requiredRevision: 2,
  })
  assert.match(files.get('legal/ru/terms.md'), /Текст редакции 3/)
  assert.equal(files.size, 4)
})

test('validation rejects missing documents, unlisted files and invalid revision metadata', () => {
  for (const [pattern, change] of [
    [/missing ru\/safety/, sources => sources.delete('ru/safety.md')],
    [/Unlisted legal document/, sources => sources.set('ru/other.md', 'Дополнительный текст')],
    [/invalid metadata/, sources =>
      sources.set('versions.yaml', sources.get('versions.yaml').replace('2026-12-15', '2026-02-30'))],
    [/Invalid revision history/, sources =>
      sources.set('versions.yaml', sources.get('versions.yaml').replace('revision: 1', 'revision: 2'))],
    [/Invalid revision history/, sources =>
      sources.set('versions.yaml', sources.get('versions.yaml').replace('true', 'false'))],
    [/Invalid revision history/, sources => revise(sources, 'terms', 2, '2026-12-14', true)],
  ]) {
    const sources = fixture()
    change(sources)
    assert.throws(() => load(sources), pattern)
  }
})

test('CI requires previous text and metadata to survive a revision bump', () => {
  const sources = fixture()
  const before = load(sources)
  sources.set('ru/terms.md', '# Документ\n\nТекст изменён без новой редакции.\n')
  assert.throws(() => verifyHistory(before, load(sources)), /terms revision 1/)
  sources.set('ru/terms.md', before.terms[0].source)
  revise(sources, 'terms', 2, '2026-12-16', false)
  verifyHistory(before, load(sources))
  sources.set('versions.yaml', sources.get('versions.yaml').replaceAll('2026-12-15', '2026-12-14'))
  assert.throws(() => verifyHistory(before, load(sources)), /terms revision 1/)
})

test('the Russian site links to current and archived editions from a subdirectory', () => {
  const sources = fixture()
  revise(sources, 'terms', 2, '2026-12-16', false)
  const files = siteFiles(load(sources))
  const index = files.get('index.html')
  assert.match(index, /lang="ru"/)
  assert.match(index, /archive\/terms\/2\.html">Редакция 2 от 2026-12-16<\/a> · действующая/)
  assert.match(index, /archive\/terms\/1\.html">Редакция 1 от 2026-12-15<\/a>/)
  assert.match(files.get('terms.html'), /Текст редакции 2/)
  const archive = files.get('archive/terms/1.html')
  assert.match(archive, /Текст &amp; <a href="\.\.\/\.\.\/privacy\.html">Политика<\/a>/)
  for (const [path, content] of files) {
    for (const [, href] of content.matchAll(/href="([^"]+)"/g)) {
      assert.ok(files.has(posix.join(posix.dirname(path), href)), `${path}: ${href}`)
    }
  }
})
