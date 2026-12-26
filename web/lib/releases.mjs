import {readFile} from 'node:fs/promises'
import path from 'node:path'

export function validate(input, repo = '') {
  const {versionCode,versionName,apkUrl,sha256,forceUpdate,releaseDate,changelog,size,arm64} = input
  if (!Number.isSafeInteger(versionCode) || versionCode <= 0 ||
      !/^\d+\.\d+\.\d+$/.test(versionName) || typeof forceUpdate !== 'boolean' ||
      typeof changelog !== 'string' || !/^\d{4}-\d\d-\d\d$/.test(releaseDate)) throw Error('Invalid release')
  const prefix = repo ? `https://github.com/${repo}/releases/download/v${versionName}/` : '/dist/'
  function file(asset) {
    if (!asset.apkUrl.startsWith(prefix) || !/^[\w.-]+\.apk$/.test(asset.apkUrl.slice(prefix.length)) ||
        !/^[a-f0-9]{64}$/i.test(asset.sha256) || !(asset.size>0)) throw Error('Untrusted package')
    return {apkUrl:asset.apkUrl, sha256:asset.sha256, size:asset.size}
  }
  return {versionCode,versionName,...file({apkUrl,sha256,size}),forceUpdate,releaseDate,changelog,
    ...(arm64 ? {arm64:file(arm64)} : {})}
}
export function absolute(manifest,origin) {
  const resolve = file => ({...file, apkUrl:new URL(file.apkUrl,origin).href})
  return {...resolve(manifest), ...(manifest.arm64 ? {arm64:resolve(manifest.arm64)} : {})}
}

async function get(url, accept = 'application/json') {
  const response = await fetch(url, { headers:{Accept:accept}, next:{revalidate:120},signal:AbortSignal.timeout(8000) })
  if (!response.ok) throw Error('Release unavailable')
  return response.json()
}

export async function releases() {
  const repo = process.env.PUREPLAY_REPO
  if (!repo) {
    try {
      const data = await readFile(path.join(process.cwd(),'public','dist','version.json'),'utf8')
      return {latest:validate(JSON.parse(data)),history:[]}
    } catch { return {latest:null, history:[]} }
  }
  if (!/^[\w.-]+\/[\w.-]+$/.test(repo)) return {latest:null, history:[]}
  const [current,archive] = await Promise.allSettled([
    get(`https://github.com/${repo}/releases/latest/download/version.json`,'application/octet-stream')
      .then(data => validate(data,repo)),
    get(`https://api.github.com/repos/${repo}/releases?per_page=30`)
  ])
  const latest = current.value || null
  const history = (archive.value || []).filter(row => !row.draft && !row.prerelease &&
    /^v\d+\.\d+\.\d+$/.test(row.tag_name) && row.tag_name !== 'v'+latest?.versionName).map(row => ({
      versionName:row.tag_name.slice(1),releaseDate:row.published_at?.slice(0,10),changelog:row.body || '',
      href:`https://github.com/${repo}/releases/tag/${row.tag_name}`,
  }))
  return {latest,history}
}
