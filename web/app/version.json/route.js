import { releases, absolute } from '../../lib/releases.mjs'
export const dynamic = 'force-dynamic'
export async function GET(request) {
  const {latest} = await releases()
  if (!latest) return Response.json({error:'No verified release available'},{status:503})
  // Next normalizes loopback addresses in request.url. Preserve the actual host for direct LAN use.
  const incoming = new URL(request.url)
  const host = request.headers.get('host') || ''
  if (/^[a-z0-9.-]+(?::\d{1,5})?$/i.test(host)) incoming.host = host
  const origin = process.env.PUREPLAY_SITE_URL || incoming.origin
  return Response.json(absolute(latest,origin),{headers:{'Cache-Control':'public, max-age=60, must-revalidate'}})
}
