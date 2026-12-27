import { createHash } from 'node:crypto'
import { readFileSync, mkdirSync, copyFileSync, writeFileSync, existsSync } from 'node:fs'
import { version } from './version.mjs'

const { GITHUB_REPOSITORY: repo, GITHUB_REF_NAME: tag = 'v1.0.3' } = process.env
const dist = process.argv[2] || 'web/public/dist'
const { versionName, versionCode } = version(tag)
const base = repo ? `https://github.com/${repo}/releases/download/${tag}` : '/dist'
const dir = 'app/build/outputs/apk/release'
const metadata = JSON.parse(readFileSync(dir + '/output-metadata.json','utf8'))
mkdirSync(dist, {recursive:true})
function pack(abi) {
  const entry = metadata.elements.find(file => (file.filters.find(f => f.filterType === 'ABI')?.value ?? 'universal') === abi)
  if (!entry || entry.versionCode !== versionCode || entry.versionName !== versionName || entry.outputFile.includes('unsigned')) {
    throw Error('Expected a signed ' + abi + ' APK matching ' + tag)
  }
  const name = `PurePlay-${tag}-${abi}.apk`
  const path = dist + '/' + name
  copyFileSync(dir + '/' + entry.outputFile, path)
  const bytes = readFileSync(path)
  return { apkUrl: base+'/'+name, sha256:createHash('sha256').update(bytes).digest('hex'), size:bytes.length }
}
const notes = existsSync('RELEASE.md') ? readFileSync('RELEASE.md','utf8').trim() : 'PurePlay for Android'
const manifest = {
  versionName, versionCode, ...pack('universal'), arm64: pack('arm64-v8a'),
  releaseDate: new Date().toISOString().slice(0,10), changelog:notes,
  forceUpdate: process.env.FORCE_UPDATE === 'true'
}
writeFileSync(dist+'/version.json', JSON.stringify(manifest,null,2)+'\n')
console.log(manifest)
