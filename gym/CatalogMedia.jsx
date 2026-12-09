import { useEffect, useState } from 'react'
import { useStore } from '../store/useStore.js'
import { exerciseNameFor, t } from '../lib/i18n.js'
import { reducedMotion } from '../lib/seasonal.js'
import { muscleWeightsOf } from '../lib/muscles.js'
import photos from '../lib/repique-photos.json'
import BodyMap from './BodyMap.jsx'
import Icon from './Icon.jsx'

export function RepiqueThumb({ ex }) {
  const image = photos[ex.id]
  if (image) return <img className="thumb" loading="lazy" src={'repique-media/' + image + '_0.jpg'} alt="" />
  return <img className="thumb" loading="lazy" src={'repique-muscles/' + encodeURIComponent(ex.tg) + '.svg'} alt="" />
}

export function RepiqueMedia({ ex, minimizable, compact }) {
  const [playing, play] = useState(() => !reducedMotion())
  const [frame, setFrame] = useState(0)
  const size = useStore(s => s.S.gifSize)
  const update = useStore(s => s.update)
  const image = photos[ex.id]
  const visible = !minimizable || size !== 'off'
  useEffect(() => {
    if (!image || !playing || !visible) return
    const timer = setInterval(() => setFrame(n => 1 - n), 1100)
    return () => clearInterval(timer)
  }, [image, playing, visible])
  if (!visible) return null
  const mini = minimizable && size === 'mini'
  return <div className={'exmedia' + (mini ? ' mini' : '') + (compact ? ' compact' : '')}>
    {image ? <button type="button" onClick={() => play(!playing)} aria-label={playing ? t('Pause animation') : t('Play animation')}
      style={{ width: '100%', height: '100%', padding: 0, background: 'transparent' }}>
      <img src={'repique-media/' + image + '_' + frame + '.jpg'} alt={exerciseNameFor(ex)} />
    </button> : <BodyMap load={muscleWeightsOf(ex)} />}
    {minimizable && <button className="giftoggle" onClick={() => update(s => { s.gifSize = mini ? 'full' : 'mini' })}>
      <Icon name={mini ? 'expand' : 'minimize'} />{mini ? t('Expand') : t('Minimize')}
    </button>}
  </div>
}
