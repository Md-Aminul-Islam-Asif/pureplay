import {releases} from '../lib/releases.mjs'
import Landing from './landing'
export const dynamic = 'force-dynamic'

export default async function Page() {
  const {latest,history} = await releases()
  return <Landing latest={latest} history={history} publicUrl={process.env.PUREPLAY_SITE_URL || ''} />
}
