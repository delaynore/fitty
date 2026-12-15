import { execFileSync } from 'node:child_process'
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'
import { parse } from 'yaml'
import { validate } from './check.mjs'

const env = process.env
const git = (...args) => execFileSync('git', args, { encoding: 'utf8' })
const previous = env.PREVIOUS_TAG
const history = env.PREVIOUS_HISTORY
  ? JSON.parse(readFileSync(env.PREVIOUS_HISTORY, 'utf8'))
  : parse(readFileSync('release-history/stable.yaml', 'utf8'))
if (!Array.isArray(history) || !history.length) throw Error('Stable history is empty or invalid')
const code = Number(env.VERSION_CODE)
if (!Number.isSafeInteger(code) || code <= 0 || !env.VERSION_NAME?.trim()) throw Error('Invalid version')
const seen = new Set()
for (const release of history) {
  if (!Number.isSafeInteger(release.versionCode) || seen.has(release.versionCode) ||
      release.versionCode >= code || typeof release.versionName !== 'string' || !Array.isArray(release.notes))
    throw Error('Invalid or duplicate history entry')
  seen.add(release.versionCode)
  for (const note of release.notes) validate(JSON.stringify(note))
}
if (env.PREVIOUS_HISTORY) {
  if (history[0].versionCode !== Number(env.PREVIOUS_CODE) || !env.PREVIOUS_PUBLISHED_AT)
    throw Error('Previous release does not match history')
  history[0].publishedAt = env.PREVIOUS_PUBLISHED_AT
} else if (previous !== 'v2.0.0-build-9' || history[0].versionCode !== 9) {
  throw Error('Missing history asset for previous stable release')
}
git('merge-base', '--is-ancestor', previous, 'HEAD')
const changes = git('diff', '--name-status', '-z', '--no-renames', previous, 'HEAD', '--', 'changelog/').split('\0')
const notes = []
for (let i = 0; i < changes.length - 1; i += 2) {
  const [status, path] = changes.slice(i, i + 2)
  if (status !== 'A' || !/^changelog\/[^/]+\.yaml$/.test(path))
    throw Error(`Released changelog entry changed or removed: ${path}`)
  const source = git('show', `HEAD:${path}`)
  validate(source)
  notes.push(parse(source, { maxAliasCount: 0 }))
}
const current = { versionCode: code, versionName: env.VERSION_NAME, publishedAt: null, notes }
const result = [current, ...history]
mkdirSync('app/build/generated/release-history', { recursive: true })
writeFileSync('app/build/generated/release-history/stable.json', JSON.stringify(result, null, 2) + '\n')
const summary = notes.length ? notes.map(note => `- ${note.description}`).join('\n') : 'Изменений для пользователей нет.'
writeFileSync(env.NOTES_FILE, `## Что изменилось\n\n${summary}\n`)
