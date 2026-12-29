import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import vm from 'node:vm'

const file = 'core/player/src/main/java/com/pureplay/player/FilteredWebClient.kt'
const source = readFileSync(file, 'utf8').split('GUEST_CLEANUP = """')[1].split('"""')[0]
for (const hostname of ['www.youtube.com', 'm.youtube.com', 'music.youtube.com']) {
  let refresh, clicks = 0, ads = []
  const button = {
    disabled: true, getAttribute: () => null, getClientRects: () => [1],
    click: () => clicks++
  }
  const document = {
    getElementById: () => null, createElement: () => ({}), head: { appendChild() {} },
    querySelectorAll: selector => selector.endsWith(' video') ? ads : [button]
  }
  vm.runInNewContext(source, {
    document, location: { hostname }, MutationObserver: class { observe() {} },
    getComputedStyle: () => ({visibility:'visible', opacity:'1'}),
    setInterval: callback => { refresh = callback }
  })
  const video = { muted: false }
  ads = [video]
  refresh()
  assert.equal(video.muted, true)
  assert.equal(clicks, 0)
  button.disabled = false
  refresh()
  refresh()
  assert.equal(clicks, 1)
  ads = []
  refresh()
  assert.equal(video.muted, false)
  video.muted = true
  ads = [video]
  refresh()
  assert.equal(clicks, 2)
  ads = []
  refresh()
  assert.equal(video.muted, true)
  console.log(hostname, 'passed')
}
