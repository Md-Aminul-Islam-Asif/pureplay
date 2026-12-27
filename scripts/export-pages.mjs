// Builds a static GitHub Pages export of the Next.js site into web/out without altering Vercel SSR.
import { cpSync, existsSync, mkdirSync, readFileSync, rmSync, symlinkSync, writeFileSync } from 'node:fs'
import path from 'node:path'
import { execFileSync } from 'node:child_process'

const root = path.resolve(import.meta.dirname, '..')
const webDir = path.join(root, 'web')
const stage = path.join(root, 'tmp', 'pages-build')
const outDir = path.join(webDir, 'out')
const basePath = process.env.PAGES_BASE_PATH ?? '/pureplay'
const repo = process.env.PUREPLAY_REPO || 'Md-Aminul-Islam-Asif/pureplay'

rmSync(stage, { recursive: true, force: true })
rmSync(outDir, { recursive: true, force: true })
mkdirSync(stage, { recursive: true })

for (const item of ['app', 'lib', 'package.json', 'package-lock.json', 'next.config.mjs', 'postcss.config.mjs']) {
  cpSync(path.join(webDir, item), path.join(stage, item), { recursive: true })
}
mkdirSync(path.join(stage, 'public'), { recursive: true })
cpSync(path.join(webDir, 'public', 'atlas.png'), path.join(stage, 'public', 'atlas.png'))

// Reuse installed node_modules from web/
const nmTarget = path.join(webDir, 'node_modules')
const nmLink = path.join(stage, 'node_modules')
if (!existsSync(nmTarget)) throw new Error('Run npm ci in web/ before exporting Pages.')
symlinkSync(nmTarget, nmLink, process.platform === 'win32' ? 'junction' : 'dir')

// Remove dynamic API route (replaced by static out/version.json) and make page statically exportable.
rmSync(path.join(stage, 'app', 'version.json'), { recursive: true, force: true })
const pagePath = path.join(stage, 'app', 'page.jsx')
writeFileSync(pagePath, readFileSync(pagePath, 'utf8').replace("export const dynamic = 'force-dynamic'", "export const dynamic = 'force-static'"))

// Prefix root-relative CSS background image with basePath for subpath hosting.
const cssPath = path.join(stage, 'app', 'styles.css')
writeFileSync(cssPath, readFileSync(cssPath, 'utf8').replaceAll('url(/atlas.png)', `url(${basePath}/atlas.png)`))

const npmCmd = process.platform === 'win32' ? 'npm.cmd' : 'npm'
execFileSync(npmCmd, ['run', 'build'], {
  cwd: stage,
  stdio: 'inherit',
  shell: process.platform === 'win32',
  env: {
    ...process.env,
    GITHUB_PAGES: 'true',
    PAGES_BASE_PATH: basePath,
    PUREPLAY_REPO: repo,
  },
})

cpSync(path.join(stage, 'out'), outDir, { recursive: true })
writeFileSync(path.join(outDir, '.nojekyll'), '')

// Publish static version.json directly from the latest GitHub Release manifest.
const manifestRes = await fetch(`https://github.com/${repo}/releases/latest/download/version.json`, {
  headers: { Accept: 'application/octet-stream' },
  signal: AbortSignal.timeout(15000),
})
if (manifestRes.ok) {
  writeFileSync(path.join(outDir, 'version.json'), await manifestRes.text())
}

rmSync(stage, { recursive: true, force: true })
console.log('Static GitHub Pages export ready at', outDir)
