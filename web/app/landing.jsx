'use client'
import {useState,useEffect,useRef} from 'react'
import {QRCodeSVG} from 'qrcode.react'
import { Download, QrCode, X, ArrowUpRight, ChevronDown, Check, Copy,
  Film, Music2, Clapperboard, AudioLines, Zap, RefreshCw, UserRoundCheck, ShieldCheck, PackageOpen,
  ArrowDownToLine, Menu, CircleHelp, ArrowUp } from 'lucide-react'
import {Mark,Phones,Waves} from './phones'

const nav = [['Preview','preview'],['Features','features'],['Install guide','install'],['Releases','releases']]
const modes = [[Film,'Video'],[Music2,'Music'],[Clapperboard,'Shorts']]
const benefits = [
  [AudioLines,'Video & Music','Switch between YouTube and your music with one tap.'],
  [Zap,'120Hz ready','Scroll at higher refresh rates on supported displays.'],
  [UserRoundCheck,'Google sync','See your subscriptions, likes and playlists, or stay a guest.'],
  [RefreshCw,'In-app updates','Get a prompt when a new signed version is ready.']
]
const guide = [
  [ArrowDownToLine,'Get the APK','Tap Download Latest APK on your phone. On a computer, scan the QR code with your phone’s camera.'],
  [ShieldCheck,'Allow this source','Open the download. If prompted, tap Settings and enable “Allow from this source” for your browser.'],
  [PackageOpen,'Install PurePlay','Return to the prompt, tap Install, then Open. You can turn the browser permission back off afterward.']
]
function Brand() {
  return <a className="brand flex items-center" href="#top"><Mark/>PurePlay</a>
}
const size = n => (n/1048576).toFixed(1)+' MB'
const date = s => new Date(s+'T00:00:00Z').toLocaleDateString('en-US',{year:'numeric',month:'short',day:'numeric',timeZone:'UTC'})
function CopyButton({value,label}) {
  const [copied,set] = useState(false)
  return <button className="copy" onClick={async()=>{
    try { await navigator.clipboard.writeText(value); set(true);setTimeout(()=>set(false),2000) }
    catch { window.prompt('Copy this value',value) }
  }}>{copied?<Check/>:<Copy/>}{copied?'Copied':label}</button>
}
export default function Landing({latest,history,publicUrl}) {
  const [menu,openMenu] = useState(false)
  const [mode,choose] = useState(0)
  const [link,setLink] = useState('')
  const [local,isLocal] = useState(false)
  const dialog = useRef(null)
  useEffect(()=>{
    if (!latest) return
    const url = new URL(latest.apkUrl,publicUrl||window.location.origin)
    setLink(url.href)
    isLocal(['localhost','127.0.0.1','[::1]'].includes(url.hostname))
  },[latest,publicUrl])
  function download(small = false) {
    const label = small ? 'Download' : 'Download Latest APK'
    return <a className={small?'button small':'button primary'} href={latest?.apkUrl||'#releases'} download={!!latest}>
      <Download size={small?16:21} strokeWidth={2.3}/>{label}
    </a>
  }
  return <div id="top">
    <header>
      <div className="wrap flex items-center justify-between">
        <Brand/>
        <nav className={menu?'open':''}>{nav.map(([text,id])=>
          <a key={id} href={'#'+id} onClick={()=>openMenu(false)}>{text}</a>)}</nav>
        <div className="flex items-center gap-4">{download(true)}<button aria-label="Toggle navigation" className="menu" aria-expanded={menu} onClick={()=>openMenu(!menu)}>{menu?<X/>:<Menu/>}</button></div>
      </div>
    </header>
    <main>
      <section className="hero wrap" id="preview" aria-label="PurePlay preview">
        <div className="copy-block">
          <a href="#releases" className="badge"><i/>{latest?'v'+latest.versionName+' available':'Android app'}<span>·</span>{latest?'Latest release':'Release archive'}<ArrowUpRight size={14}/></a>
          <h1>Your videos.<br/><em>Your music.</em></h1>
          <p className="lede">YouTube, Shorts, and your music library in one private Android app. No ads added by PurePlay.</p>
          <div className="actions flex items-center gap-3">
            {download()}
            <button type="button" className="button qr" onClick={()=>dialog.current.showModal()}><QrCode size={21}/>Scan QR</button>
          </div>
          <div className="meta flex items-center">
            <svg viewBox="0 0 24 18" width="18" fill="currentColor" aria-hidden="true"><path fillRule="evenodd" d="M0 17a12 12 0 0 1 5.74-10.3L3 .9 4.3.3l2.84 5.7a12 12 0 0 1 9.72 0L19.7.3 21 .9l-2.74 5.8A12 12 0 0 1 24 17ZM5 12a1.3 1.3 0 1 0 2.6 0A1.3 1.3 0 1 0 5 12M16.4 12a1.3 1.3 0 1 0 2.6 0A1.3 1.3 0 1 0 16.4 12"/></svg>
            Android 8.0+ <span>•</span>{latest && <>{size(latest.size)}<span>•</span></>} Universal APK
          </div>
        </div>
        <div className="stage">
          <Waves/>
          <Phones selected={mode}/>
          <div className="switcher" role="group" aria-label="App preview">
            {modes.map(([Icon,name],index)=><button key={name} aria-pressed={mode===index}
              onClick={()=>choose(index)}><Icon/>{name}</button>)}
          </div>
          <div className="sr-only" aria-live="polite">{modes[mode][1]} mode preview</div>
        </div>
      </section>
      <section className="wrap features" id="features" aria-label="Features">
        {benefits.map(([Icon,title,detail])=><article key={title}><div className="feature-icon"><Icon/></div><h3>{title}</h3><p>{detail}</p></article>)}
      </section>
      <section className="wrap section" id="install">
        <span className="overline">Install guide</span>
        <h2>Ready in three steps.</h2>
        <div className="grid gap-5 md:grid-cols-3">
          {guide.map(([Icon,title,detail],index)=><article key={title} className="step">
            <div className="flex items-center justify-between"><Icon/><span>0{index+1}</span></div>
            <h3>{title}</h3><p>{detail}</p>
          </article>)}
        </div>
        <p className="tip"><CircleHelp size={18}/>For future updates, Android may ask you to allow installs from PurePlay itself.</p>
      </section>
      <section className="wrap section" id="releases">
        <span className="overline">Release archive</span>
        <h2>What’s new</h2>
        {!latest && <p className="unavailable">No signed APK is available here yet. Check back once a release is published.</p>}
        {[latest,...history].filter(Boolean).map(row=><details key={row.versionName} open={row===latest}>
          <summary><strong>v{row.versionName}</strong>{row===latest&&<b>Latest</b>}<time>{date(row.releaseDate)}</time><ChevronDown/></summary>
          <div className="release">
            <p className="whitespace-pre-line">{row.changelog}</p>
            {row===latest ? <>
              <div className="flex flex-wrap gap-3">
                <a href={row.apkUrl} className="button small"><Download size={16}/>Universal · {size(row.size)}</a>
                {row.arm64 && <a href={row.arm64.apkUrl} className="button small qr"><Download size={16}/>ARM64 · {size(row.arm64.size)}</a>}
              </div>
              <div className="hash">Universal SHA-256 <code>{row.sha256}</code><CopyButton value={row.sha256} label="Copy"/></div>
              {row.arm64 && <div className="hash">ARM64 SHA-256 <code>{row.arm64.sha256}</code><CopyButton value={row.arm64.sha256} label="Copy"/></div>}
            </> : <a href={row.href} className="inline-flex gap-1 text-teal-300">View on GitHub <ArrowUpRight size={18}/></a>}
          </div>
        </details>)}
        <p className="disclaimer">PurePlay is independent of YouTube and Google. YouTube handles its own playback and may show ads. Offline and background playback are available for your own media. Google access requires a configured build. Screens shown are illustrative.</p>
      </section>
    </main>
    <footer><div className="wrap flex items-center justify-between"><Brand/><a href="#top" className="flex items-center gap-2">Back to top <ArrowUp size={16}/></a></div></footer>
    <dialog ref={dialog} onClick={e=>{if(e.target===dialog.current) dialog.current.close()}}>
      <div className="dialog-card">
        <button aria-label="Close" className="close" onClick={()=>dialog.current.close()}><X/></button>
        <h3>Download on Android</h3>
        {latest && link ? <>
          {local ? <p>This download is on this computer only. Open the site on a network address your phone can reach to generate a scannable link.</p> :
            <><p>Point your phone’s camera at the code to get PurePlay v{latest.versionName}.</p>
              <QRCodeSVG value={link} size={213} marginSize={4} bgColor="#ffffff" fgColor="#081011" level="M"/></>}
          <CopyButton value={link} label="Copy download link"/>
        </> : <p>The QR code appears when a signed APK is available.</p>}
      </div>
    </dialog>
  </div>
}
