// Integration test against the local Next server after packaging signed builds.
import {createHash} from 'node:crypto'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {validate} from '../web/lib/releases.mjs'

const origin = 'http://127.0.0.1:' + Number(process.argv[2] ?? 3310)
const build = validate(JSON.parse(readFileSync('web/public/dist/version.json','utf8')))
const response = await fetch(origin + '/version.json')
assert.equal(response.status,200)
const release = await response.json()
assert.equal(release.versionCode,build.versionCode)
const page = await (await fetch(origin)).text()
assert.ok(page.includes('v'+build.versionName))
for (const [local,remote] of [[build,release],[build.arm64,release.arm64]]) {
  assert.equal(remote.apkUrl,origin+local.apkUrl)
  assert.ok(page.includes(local.apkUrl))
  const apk = await fetch(remote.apkUrl)
  assert.ok(apk.ok)
  const bytes = Buffer.from(await apk.arrayBuffer())
  assert.equal(bytes.length,local.size)
  assert.equal(createHash('sha256').update(bytes).digest('hex'),remote.sha256)
  assert.equal(remote.sha256,local.sha256)
  console.log('Verified',remote.apkUrl,bytes.length,'bytes')
}
