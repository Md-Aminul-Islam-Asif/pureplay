import {
  Home, SquarePlay, Clapperboard, CircleUserRound, EllipsisVertical, Bell, Search, Signal, Wifi,
  BatteryFull, ChevronDown, Shuffle, SkipBack, SkipForward, Pause, Repeat2, Heart,
  ThumbsUp, ThumbsDown, MessageCircle, Share2, Camera, Cast, Music2
} from 'lucide-react'

export function Mark() {
  return <svg aria-hidden="true" viewBox="0 0 40 42" className="mark">
    <path fill="currentColor" fillRule="evenodd" d="M3 7.1Q3 0 10.2 3.3L36 17.7Q41.6 21 36 24.5L10.2 38.7Q3 42.3 3 35.2ZM14.8 13.5V28.5L28.2 21Z"/>
  </svg>
}
function Status() {
  return <div className="status flex items-center"><b>9:41</b><span className="lens"/><Signal fill="currentColor"/><Wifi/><BatteryFull/></div>
}
function Video() {
  return <>
    <div className="mob-brand"><Mark/>PurePlay <span/><Cast/><Bell/><Search/></div>
    <div className="categories"><b>All</b><b>Music</b><b>Travel</b><b>Gaming</b><b>Live</b></div>
    <div className="poster hills"><time>14:28</time></div>
    <div className="video-title"><span className="avatar hills"/><div><strong>Iceland in 4K – Journey Through the Highlands</strong><p>Roam North · 2.4M views · 5 days ago</p></div><EllipsisVertical/></div>
    <div className="poster phones"><time>9:42</time></div>
    <div className="video-title"><span className="avatar phones"/><div><strong>Are these the best headphones of the year?</strong><p>Sound Lab · 840K views · 1 week ago</p></div><EllipsisVertical/></div>
    <div className="bottom-tabs">{[[Home,'Home'],[Clapperboard,'Shorts'],[SquarePlay,'Subscriptions'],[CircleUserRound,'You']].map(([Icon,t])=><span key={t}><Icon/>{t}</span>)}</div>
  </>
}
function Music() {
  return <>
    <div className="player-top"><ChevronDown/><b><Music2/> PurePlay Music</b><EllipsisVertical/></div>
    <div className="cover sunset" />
    <div className="track"><div><b>Afterglow</b><p>Nova Lane</p></div><Heart/></div>
    <div className="progress"><i/></div>
    <div className="flex justify-between track-times"><span>1:24</span><span>3:47</span></div>
    <div className="transport"><Shuffle/><SkipBack fill="white"/><b><Pause fill="black"/></b><SkipForward fill="white"/><Repeat2/></div>
    <div className="music-tabs"><b>Up next</b><b>Lyrics</b><b>Related</b></div>
  </>
}
function Shorts() {
  return <>
    <div className="short-bg skate" />
    <div className="short-top"><b>Shorts</b><Search/><Camera/></div>
    <div className="reactions"><ThumbsUp/>72K<ThumbsDown/>Dislike<MessageCircle/>461<Share2/>Share</div>
    <div className="short-desc"><b>@westcoastskate</b><p>Golden days at Venice Beach ☀</p><span><Music2/> Original audio</span></div>
  </>
}
const screens = [Video,Music,Shorts]
export function Phones({selected}) {
  return <div className="duo" aria-hidden="true">
    {[1,0].map(layer=>{
      const n = (selected + layer) % 3
      const Screen = screens[n]
      return <div key={layer} className={'handset '+(layer?'rear':'front')}>
        <div key={n} className={'display mode-'+n}>
          <Status/><Screen/><i className="home-bar" />
        </div>
      </div>
    })}
  </div>
}

export function Waves() {
  return <svg className="waves" viewBox="0 0 1100 680" preserveAspectRatio="none" aria-hidden="true">
    <defs><linearGradient id="strand">
        <stop offset="0" stopColor="#1ffdbc" stopOpacity="0"/>
        <stop offset=".38" stopColor="#12efac" stopOpacity=".6"/>
        <stop offset=".55" stopColor="#98ffe0" stopOpacity=".42"/>
        <stop offset="1" stopColor="#24ecc5" stopOpacity=".67"/>
    </linearGradient></defs>
    {Array.from({length:49},(_,i)=>
      <path d={`M0 ${400+i*4} C260 ${400+i*6} 283 ${100+i*6} 492 ${299+i*3} S770 ${560+i*3} 1130 ${110+i*6}`}
        key={i} fill="none" stroke="url(#strand)" strokeWidth=".86" opacity={.24+.56*Math.sin(i/49*Math.PI)}/>
    )}
  </svg>
}
