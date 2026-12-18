import { useEffect, useState } from 'react'
import { useUI } from '../store/useUI.js'
import { vibrate } from '../lib/sound.js'
import { onceToday, doneToday, reducedMotion } from '../lib/seasonal.js'
import './verao.css'

/* Verão (Repique): o tema de dezembro a fevereiro, buscado só enquanto está aparecendo
   (components/Seasonal.jsx). Tudo é SVG desenhado à mão e movido só por transform e opacity:
   nada de rAF, nada que recalcule o layout, e toda animação termina. Nada disso recebe toque
   nem é lido por leitor de tela, com uma exceção — a melancia, que é a graça. Nunca por cima
   de uma série: a tela de treino só recebe o sol no canto. */

const Sol = ({ className = '' }) => (
  <svg className={'vr-solsvg ' + className} viewBox="0 0 48 48" aria-hidden="true" focusable="false">
    <g className="vr-raios">
      <path d="M24 1v7M24 40v7M1 24h7M40 24h7M7.8 7.8l5 5M35.2 35.2l5 5M40.2 7.8l-5 5M12.8 35.2l-5 5" />
    </g>
    <circle className="vr-disco" cx="24" cy="24" r="11" />
  </svg>
)

// Um coqueiro visto de baixo: três folhas saindo do mesmo pé, no canto da tela.
const Folha = ({ className = '' }) => (
  <svg className={'vr-folhasvg ' + className} viewBox="0 0 64 48" aria-hidden="true" focusable="false">
    <g className="vr-frondes">
      <path d="M62 4C44 4 30 12 22 26c12-10 25-14 40-14Z" />
      <path d="M62 4C46 10 34 22 29 38c9-13 20-22 33-27Z" />
      <path d="M62 4C48 2 34 6 24 14c13-6 25-9 38-7Z" />
      <path d="M62 4C52 14 46 26 44 40c0-15 5-27 18-36Z" />
    </g>
    <path className="vr-tronco" d="M62 4c-10 10-16 22-18 36" />
  </svg>
)

const Onda = ({ className = '' }) => (
  <svg className={'vr-ondasvg ' + className} viewBox="0 0 120 24" aria-hidden="true" focusable="false">
    <path d="M0 14q15-12 30 0t30 0 30 0 30 0" />
    <path className="vr-onda-b" d="M0 20q15-12 30 0t30 0 30 0 30 0" />
  </svg>
)

const Melancia = () => (
  <svg className="vr-melanciasvg" viewBox="0 0 48 30" aria-hidden="true" focusable="false">
    <path className="vr-casca" d="M2 2h44A22 22 0 0 1 2 2Z" />
    <path className="vr-branco" d="M4.6 4.4h38.8A19.6 19.6 0 0 1 4.6 4.4Z" />
    <path className="vr-polpa" d="M7 6.6h34A17 17 0 0 1 7 6.6Z" />
    <g className="vr-sementes">
      <ellipse cx="17" cy="11" rx="1.2" ry="1.8" /><ellipse cx="24" cy="10" rx="1.2" ry="1.8" />
      <ellipse cx="31" cy="11" rx="1.2" ry="1.8" /><ellipse cx="20.5" cy="16" rx="1.2" ry="1.8" />
      <ellipse cx="27.5" cy="16" rx="1.2" ry="1.8" /><ellipse cx="24" cy="21" rx="1.2" ry="1.8" />
    </g>
  </svg>
)

const Gaivota = ({ className = '' }) => (
  <svg className={'vr-gaivotasvg ' + className} viewBox="0 0 40 14" aria-hidden="true" focusable="false">
    <path d="M2 10q8-9 18-2 10-7 18 2" />
  </svg>
)

/* ------------------------------------------------------- a camada -- */

// Uma volta pela tela de vez em quando, no máximo uma por sessão, e nunca durante o treino.
let flewAlready = false
let plan = null

/** Duas gaivotas atravessam o céu uma vez por sessão. Nada enquanto `hidden` (o treino). */
export function Layer({ hidden }) {
  const [fly, setFly] = useState(false)
  useEffect(() => {
    if (hidden || flewAlready || reducedMotion()) return
    if (plan === null) plan = 12000 + Math.random() * 40000
    const tm = setTimeout(() => { flewAlready = true; setFly(true) }, plan)
    return () => clearTimeout(tm)
  }, [hidden])
  if (hidden || !fly) return null
  return <div className="vr-ceu" aria-hidden="true" onAnimationEnd={() => setFly(false)}>
    <span className="vr-gaivota vr-g0"><Gaivota /></span>
    <span className="vr-gaivota vr-g1"><Gaivota /></span>
  </div>
}

/* -------------------------------------------------------- os cantos -- */

/** Decoração de um lugar da tela. Um lugar desconhecido não desenha nada. */
export function Deco({ spot }) {
  switch (spot) {
    case 'header-bats': return <span className="vr-canto vr-canto-sol" aria-hidden="true"><Sol className="vr-sol-hdr" /></span>
    case 'home-hero': return <span className="vr-canto vr-canto-br" aria-hidden="true"><Folha className="vr-folha-br" /></span>
    case 'plan-card': return <span className="vr-canto vr-canto-tr" aria-hidden="true"><Sol className="vr-sol-card" /></span>
    case 'home-streak': return <Peek />
    case 'stats-hdr': return <span className="vr-canto vr-canto-sol" aria-hidden="true"><Sol className="vr-sol-hdr" /></span>
    case 'stats-tile': return <span className="vr-canto vr-canto-onda" aria-hidden="true"><Onda /></span>
    case 'stats-heatmap': return <span className="vr-canto vr-canto-br" aria-hidden="true"><Folha className="vr-folha-br vr-folha-p" /></span>
    case 'stats-web': return <span className="vr-canto vr-canto-bl" aria-hidden="true"><Onda className="vr-onda-bl" /></span>
    case 'stats-peek': return <span className="vr-peek" aria-hidden="true"><span className="vr-ml"><Melancia /></span></span>
    // A tela de treino: só o sol no canto da margem, longe de séries, botões e cronômetro.
    case 'workout-hdr': return <span className="vr-canto vr-canto-wk" aria-hidden="true"><Sol className="vr-sol-wk" /></span>
    case 'streak-party':
    case 'finish': return <span className="vr-festa" aria-hidden="true">
      <span className="vr-ml"><Melancia /></span><span className="vr-ml vr-ml-r"><Melancia /></span>
    </span>
    default: return null
  }
}

// O que a melancia diz quando é achada: uma por dia, a mesma o dia todo.
const FALAS = [
  'Achou a melancia. Ela tem 92% de água e 100% de apoio.',
  'Achou a melancia. Hidrata, que o verão não perdoa.',
  'Achou a melancia. Ela viu sua série e aprovou.',
  'Achou a melancia. Ela também não treina panturrilha.',
]

function Peek() {
  const [hop, setHop] = useState(0)
  const tap = e => {
    e.stopPropagation()
    const toast = useUI.getState().toast
    setHop(h => h + 1)
    if (!doneToday('melancia') && onceToday('melancia')) {
      vibrate([25, 50, 60])
      toast(FALAS[new Date().getDate() % FALAS.length])
    } else toast('A melancia está na sombra. Volte amanhã.')
  }
  return <span className="vr-peek" aria-hidden="true">
    <button type="button" key={hop} className={'vr-ml vr-mlbtn' + (hop ? ' vr-hop' : '')} tabIndex={-1} aria-hidden="true"
      onClick={tap} onKeyDown={e => e.stopPropagation()}><Melancia /></button>
  </span>
}

// Nada deste tema se abre de fora (o Natal abria o calendário do Advento).
export const open = () => false

