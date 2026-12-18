import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { pathToFileURL } from 'node:url'
import { parse } from 'yaml'

export function validate(source) {
  const note = parse(source, { maxAliasCount: 0 })
  if (!['added', 'changed', 'fixed', 'removed'].includes(note?.type))
    throw Error('Expected type added, changed, fixed or removed')
  if (Object.keys(note).some(key => !['type', 'description', 'issue'].includes(key)))
    throw Error('Unexpected field. Use type, description and optional issue')
  if ('issue' in note && !(Number.isSafeInteger(note.issue) && note.issue > 0))
    throw Error('Expected a positive issue number')
  const text = note.description
  if (typeof text !== 'string' || !/[а-яё]/iu.test(text) ||
      [...new Intl.Segmenter('ru', { granularity: 'sentence' }).segment(text.trim())].length > 2)
    throw Error('Write one or two sentences in Russian')
}

export function check(changes, pr, read) {
  let added = false
  for (const [status, path] of changes) {
    if (!/^changelog\/[^/]+\.yaml$/.test(path))
      throw Error('Expected changelog/<name>.yaml')
    try {
      validate(read(path))
    } catch (error) {
      throw Error(path + ': ' + error.message)
    }
    if (status === 'A') added = true
  }
  if (added) return
  const hasNoChangelog = pr.labels.some(label => label.name === 'no-changelog')
  const hasReason = pr.user?.login === 'dependabot[bot]' || /^No changelog:[ \t]*\S/im.test(pr.body ?? '')
  if (!hasNoChangelog || !hasReason)
    throw Error('Add a changelog/*.yaml file or use the no-changelog label and a No changelog: reason in the PR body')
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) {
  const event = JSON.parse(readFileSync(process.env.GITHUB_EVENT_PATH, 'utf8'))
  // Compare the PR merge commit with its base, including filenames with spaces.
  const fields = execFileSync('git', ['diff', '--name-status', '-z', '--no-renames',
    '--diff-filter=AMT', 'HEAD^1', 'HEAD', '--', 'changelog/'], { encoding: 'utf8' }).split('\0')
  const changes = []
  for (let i = 0; i < fields.length - 1; i += 2) changes.push(fields.slice(i, i + 2))
  check(changes, event.pull_request, path =>
    execFileSync('git', ['show', 'HEAD:' + path], { encoding: 'utf8' }))
}
