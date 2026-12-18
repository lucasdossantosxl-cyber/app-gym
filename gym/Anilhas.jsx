import { useState } from 'react'
import { useUI } from '../store/useUI.js'
import { fmtNum, fmtPlate } from '../lib/format.js'
import { rowLoad } from '../lib/plates.js'
import { Button } from './ui.jsx'
import Icon from './Icon.jsx'

/* Montar o peso por anilhas (Repique). A interface já mostrava quais anilhas fazem o peso que
   você digitou; aqui é o contrário — você toca nas anilhas que botou na barra e o peso aparece
   sozinho. Abre pela linha de anilhas embaixo da série (views/Workout.jsx).

   `kind` vem de lib/plates.js: 'pairs' é uma anilha de cada lado da barra (o estoque conta pares),
   'single' é uma pilha só (cinto, trenó). `base` é a barra ou o carro da máquina. */

const CORES = {
  25: '#e4453a', 20: '#2f6fd0', 15: '#e2b23a', 10: '#3f9b4f', 5: '#dcdde0',
  2.5: '#1c1f24', 1.25: '#9aa0a6', 45: '#e4453a', 35: '#2f6fd0', 55: '#e2b23a',
}
const cor = w => CORES[w] || 'var(--acc)'
const soma = plates => Math.round(plates.reduce((s, w) => s + w, 0) * 100) / 100

function Anilhas({ kind, base, unit, inv, weight, onPick, close }) {
  const por = kind === 'single' ? 1 : 2
  // Começa com as anilhas que fazem o peso da série, se elas existirem no seu estoque.
  const [lado, setLado] = useState(() => rowLoad(kind, weight, base, inv)?.plates?.slice() || [])
  const estoque = (inv || []).filter(p => p.w > 0 && p.n > 0).sort((a, b) => b.w - a.w)
  const usadas = w => lado.filter(x => x === w).length
  // O estoque conta pares: numa barra cabe uma de cada lado por par; numa pilha só, as duas.
  const cabem = p => (kind === 'single' ? p.n * 2 : p.n)
  const total = Math.round((base + por * soma(lado)) * 100) / 100

  const por1 = w => setLado(l => [...l, w].sort((a, b) => b - a))
  const menos = at => setLado(l => l.filter((_, i) => i !== at))

  return <>
    <h3>Montar por anilhas</h3>
    <div className="muted small">
      {kind === 'single'
        ? 'Toque nas anilhas que estão na pilha.'
        : 'Toque nas anilhas de um lado só. O outro lado é igual.'}
      {base > 0 && ' A barra conta ' + fmtNum(base) + ' ' + unit + '.'}
    </div>

    <div className="an-total"><b>{fmtNum(total)}</b><span>{unit}</span></div>

    <div className="an-lado">
      {lado.length === 0
        ? <span className="dim small">{base > 0 ? 'Só a barra, por enquanto.' : 'Nenhuma anilha ainda.'}</span>
        : lado.map((w, i) => <button key={i} type="button" className="an-disco" style={{ background: cor(w) }}
          onClick={() => menos(i)} aria-label={'Tirar ' + fmtPlate(w)}>{fmtPlate(w)}</button>)}
    </div>

    <div className="an-grade">
      {estoque.map(p => {
        const n = usadas(p.w)
        const cheio = n >= cabem(p)
        return <button key={p.w} type="button" className={'an-anilha' + (n ? ' on' : '')} disabled={cheio}
          onClick={() => por1(p.w)} aria-label={'Pôr ' + fmtPlate(p.w) + ' ' + unit}>
          <b style={{ color: cor(p.w) === '#dcdde0' || cor(p.w) === '#1c1f24' ? 'inherit' : cor(p.w) }}>{fmtPlate(p.w)}</b>
          <span className="an-qtd">{n ? n + (kind === 'single' ? '' : ' de cada lado') : (cheio ? 'acabou' : unit)}</span>
        </button>
      })}
    </div>

    {!estoque.length && <div className="ti-aviso">
      Você ainda não disse quais anilhas a sua academia tem. Configurações → Equipamento → Anilhas.
    </div>}

    <div style={{ height: 14 }} />
    <Button variant="primary" icon="check" onClick={() => { onPick(total); close() }}>
      Usar {fmtNum(total)} {unit}
    </Button>
    <div style={{ height: 8 }} />
    <Button variant="ghost" className="dim" icon="reset" onClick={() => setLado([])}>Tirar tudo</Button>
  </>
}

export function anilhasSheet(opts) {
  useUI.getState().openSheet(close => <Anilhas {...opts} close={close} />)
}

/** O botãozinho que abre a montagem, ao lado da linha de anilhas. */
export function AnilhasBotao({ onOpen }) {
  return <button type="button" className="an-abrir iconbtn" onClick={onOpen} aria-label="Montar por anilhas">
    <Icon name="calculator" />
  </button>
}
