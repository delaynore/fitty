import { execFileSync } from 'node:child_process'
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { pathToFileURL } from 'node:url'
import { parse } from 'yaml'
import { validate } from './check.mjs'

const historyAsset = 'prerelease-history.json'
const stableApk = /^fitty-([1-9][0-9]*)\.apk$/
const testApk = /^fitty-prerelease-([1-9][0-9]*)\.apk$/

function releasesWithApk(releases, pattern) {
  return releases.flatMap(release => {
    const codes = release.assets.flatMap(({ name }) => name.match(pattern)?.[1] ?? [])
    if (codes.length > 1) throw Error(`Expected one APK on ${release.tag_name}`)
    return codes.map(code => ({ code: Number(code), release }))
  }).sort((a, b) => b.code - a.code)
}

function isAncestor(git, ref) {
  try {
    git('merge-base', '--is-ancestor', ref, 'HEAD')
    return true
  } catch (error) {
    if (error.status === 1) return false
    throw error
  }
}

function readHistory(previous, loadHistory, currentCode) {
  if (!previous) return []
  const { code, release } = previous
  const history = loadHistory(release.tag_name)
  if (!Array.isArray(history) || history[0]?.versionCode !== code || !release.published_at)
    throw Error(`History does not match ${release.tag_name}`)
  let nextCode = currentCode
  for (const entry of history) {
    if (!Number.isSafeInteger(entry.versionCode) || entry.versionCode <= 0 || entry.versionCode >= nextCode ||
        !entry.versionName?.trim() || !entry.branch?.trim() || !/^[0-9a-f]{40}$/.test(entry.commit) ||
        !Array.isArray(entry.notes))
      throw Error(`Invalid Fitty Test history on ${release.tag_name}`)
    nextCode = entry.versionCode
    for (const note of entry.notes) validate(JSON.stringify(note))
  }
  return [{ ...history[0], publishedAt: release.published_at }, ...history.slice(1)]
}

function newNotePaths(git, stableRef, testCommit) {
  const addedSince = ref => git('diff', '--name-only', '-z', '--no-renames', '--diff-filter=A',
    ref, 'HEAD', '--', 'changelog/').split('\0').filter(Boolean)
  if (!stableRef && !testCommit) {
    return git('ls-tree', '-r', '--name-only', '-z', 'HEAD', '--', 'changelog/').split('\0').filter(Boolean)
  }
  if (!stableRef || !testCommit) return addedSince(stableRef ?? testCommit)
  const sinceStable = new Set(addedSince(stableRef))
  return addedSince(testCommit).filter(path => sinceStable.has(path))
}

export function buildPrereleaseHistory({ versionCode, versionName, branch, releases, git, loadHistory }) {
  if (!Number.isSafeInteger(versionCode) || versionCode <= 0 || !versionName?.trim() || !branch?.trim())
    throw Error('Invalid Fitty Test build metadata')
  const published = releases.filter(release => !release.draft && release.published_at)
  const recorded = published.filter(release => release.prerelease &&
    release.assets.some(({ name }) => name === historyAsset))
  const [previous] = releasesWithApk(recorded, testApk)
  const history = readHistory(previous, loadHistory, versionCode)
  const reachableTags = new Set(git('tag', '--merged', 'HEAD', '--list').trim().split(/\r?\n/))
  const stable = releasesWithApk(published.filter(release => !release.prerelease), stableApk)
    .find(({ release }) => reachableTags.has(release.tag_name))
  const stableRef = stable && `refs/tags/${stable.release.tag_name}`
  const testCommit = history.find(entry => isAncestor(git, entry.commit))?.commit
  const notes = newNotePaths(git, stableRef, testCommit).map(path => {
    if (!/^changelog\/[^/]+\.yaml$/.test(path)) throw Error(`Expected changelog/<name>.yaml: ${path}`)
    const source = git('show', `HEAD:${path}`)
    validate(source)
    return parse(source, { maxAliasCount: 0 })
  })
  const commit = git('rev-parse', 'HEAD').trim()
  const current = { versionCode, versionName, branch, commit, publishedAt: null, notes }
  const fence = '`'.repeat(1 + Math.max(0, ...(branch.match(/`+/g) ?? []).map(run => run.length)))
  const summary = notes.length ? notes.map(note => `- ${note.description}`).join('\n') : 'Изменений для пользователей нет.'
  const description = `Ветка ${fence} ${branch} ${fence}, коммит \`${commit.slice(0, 7)}\`, сборка ${versionCode}.`
  return { history: [current, ...history], markdown: `${description}\n\n## Что изменилось\n\n${summary}\n` }
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) {
  const env = process.env
  const git = (...args) => execFileSync('git', args, { encoding: 'utf8' })
  const loadHistory = tag => JSON.parse(execFileSync('gh', ['release', 'download', tag,
    '--repo', env.GITHUB_REPOSITORY, '--pattern', historyAsset, '--output', '-'], { encoding: 'utf8' }))
  const { history, markdown } = buildPrereleaseHistory({
    versionCode: Number(env.VERSION_CODE),
    versionName: env.VERSION_NAME,
    branch: env.GITHUB_REF_NAME,
    releases: JSON.parse(readFileSync(env.RELEASES_FILE, 'utf8')).flat(),
    git,
    loadHistory,
  })
  const directory = 'app/build/generated/prerelease-history'
  mkdirSync(directory, { recursive: true })
  writeFileSync(`${directory}/prerelease.json`, JSON.stringify(history, null, 2) + '\n')
  writeFileSync(env.NOTES_FILE, markdown)
}
