import { useMemo, useRef, useState } from 'react'
import { useStore } from '../store/useStore.js'
import { useUI } from '../store/useUI.js'
import { t } from '../lib/i18n.js'
import { exerciseNameText } from '../lib/format.js'
import { EXIDX } from '../lib/exercises.js'
import { parsePlan } from '../lib/plan-share.js'
import { lerPlanoDeTexto, planoDeRotinas, linhasDeJson } from '../lib/texto-plano.js'
import { textoDePdf, ehPdf } from '../lib/pdf-texto.js'
import { Button } from './ui.jsx'
import Icon from './Icon.jsx'

/* Importar um treino escrito (Repique). O arquivo de plano do app continua entrando por aqui, mas
   agora também entra o que não é arquivo de plano: um texto colado do WhatsApp, um bloco de notas,
   um .md, um .csv, um PDF do personal, um JSON de outro app ou um QR code. Tudo é lido aqui mesmo,
   no aparelho — nada é enviado a lugar nenhum — e o que foi entendido aparece na tela, para
   conferir e corrigir, antes de virar rotina.

   Quem entende as linhas é lib/texto-plano.js; o PDF passa antes por lib/pdf-texto.js. */

const EXEMPLO = `Treino A - Peito e tríceps
Supino reto 4x10 60kg
Supino inclinado com halteres 3x12 22kg
Crucifixo na polia 3x15
Tríceps na polia 4x12 30kg`

export default function ImportarTexto({ close }) {
  const unit = useStore(s => s.S.unit) || 'kg'
  const toast = useUI(s => s.toast)
  const [texto, setTexto] = useState('')
  const [lendo, setLendo] = useState(false)
  const arquivoRef = useRef(null)

  const lido = useMemo(() => (texto.trim() ? lerPlanoDeTexto(texto) : null), [texto])
  const total = lido ? lido.rotinas.reduce((n, r) => n + r.exercicios.length, 0) : 0
  const novos = lido ? lido.rotinas.flatMap(r => r.exercicios).filter(e => !e.achado).length : 0

  const pegarArquivo = async ev => {
    const f = ev.target.files?.[0]
    ev.target.value = ''
    if (!f) return
    setLendo(true)
    try {
      const buffer = await f.arrayBuffer()
      if (ehPdf(buffer)) {
        const lidoPdf = await textoDePdf(buffer)
        if (!lidoPdf) { toast('Esse PDF não tem texto — parece ser só imagem.'); return }
        setTexto(lidoPdf)
        return
      }
      const cru = new TextDecoder().decode(buffer)
      // Um arquivo de plano do próprio app entra inteiro, sem passar por leitura de texto.
      if (/^\s*\{/.test(cru)) {
        try {
          const plano = parsePlan(cru, unit)
          close()
          const { planImportSheet } = await import('../sheets.jsx')
          planImportSheet(plano)
          return
        } catch { /* não é arquivo de plano: lê como qualquer outro texto */ }
        try { setTexto(linhasDeJson(JSON.parse(cru))); return } catch { /* nem JSON válido */ }
      }
      setTexto(cru)
    } catch {
      toast('Não foi possível ler esse arquivo.')
    } finally {
      setLendo(false)
    }
  }

  const lerQr = async () => {
    try {
      const { scanCode } = await import('../lib/scan.js')
      const code = await scanCode({ formats: ['QR_CODE'] })
      const valor = typeof code === 'string' ? code : code?.value
      if (!valor) return
      try { setTexto(linhasDeJson(JSON.parse(valor))) } catch { setTexto(valor) }
    } catch {
      toast('Não foi possível usar a câmera.')
    }
  }

  const importar = async () => {
    if (!lido || !lido.rotinas.length) return
    try {
      const plano = planoDeRotinas(lido.rotinas, { unit })
      const pacote = parsePlan(JSON.stringify(plano), unit)
      close()
      const { planImportSheet } = await import('../sheets.jsx')
      planImportSheet(pacote)
    } catch {
      toast('Não foi possível montar o treino com esse texto.')
    }
  }

  return <>
    <h3>Importar treino</h3>
    <div className="muted small">
      Cole o treino como ele veio — WhatsApp, bloco de notas, planilha — ou escolha um arquivo.
      A leitura é feita aqui no aparelho e você confere antes de salvar.
    </div>

    <div className="ti-fontes">
      <Button size="sm" variant="tinted" icon="folder" disabled={lendo}
        onClick={() => arquivoRef.current?.click()}>Arquivo</Button>
      <Button size="sm" variant="tinted" icon="qr" onClick={lerQr}>QR code</Button>
      <Button size="sm" variant="ghost" className="dim" onClick={() => setTexto(EXEMPLO)}>Ver um exemplo</Button>
    </div>
    <input ref={arquivoRef} type="file" hidden onChange={pegarArquivo}
      accept=".txt,.md,.json,.csv,.tsv,.pdf,text/plain,text/markdown,application/json,text/csv,application/pdf" />

    <textarea className="ti-area" value={texto} onChange={e => setTexto(e.target.value)}
      placeholder={'Treino A\nSupino reto 4x10 60kg\nRemada curvada 4x8 40kg'} aria-label="Treino escrito" />

    {lendo && <div className="ti-aviso">Lendo o arquivo…</div>}

    {lido && (lido.rotinas.length
      ? <div className="ti-previa">
        <div className="small dim">
          {total} {total === 1 ? 'exercício' : 'exercícios'} em {lido.rotinas.length}{' '}
          {lido.rotinas.length === 1 ? 'rotina' : 'rotinas'}
          {novos > 0 && ' · ' + novos + (novos === 1 ? ' fora do catálogo' : ' fora do catálogo')}
        </div>
        {lido.rotinas.map((r, i) => <div key={i} className="ti-rot">
          <h4>{r.nome}</h4>
          {r.exercicios.map((e, j) => <div key={j} className="ti-ex">
            <Icon name={e.achado ? 'check' : 'plusCircle'} className={e.achado ? '' : 'ti-nao'} />
            <span className="grow">{e.achado ? exerciseNameText(EXIDX[e.id]) : e.nome}</span>
            <span className="ti-sets">
              {(e.series || 3)}×{(e.reps || 10)}{e.peso ? ' · ' + e.peso + ' ' + unit : ''}
            </span>
          </div>)}
        </div>)}
        {novos > 0 && <div className="ti-aviso">
          O que o catálogo não conhece entra como exercício seu, com o nome escrito. Dá para trocar
          depois na rotina.
        </div>}
        {lido.ignoradas.length > 0 && <div className="ti-aviso">
          {lido.ignoradas.length} {lido.ignoradas.length === 1 ? 'linha foi ignorada' : 'linhas foram ignoradas'} por
          não parecerem exercício: {lido.ignoradas.slice(0, 3).map(l => '“' + l.slice(0, 28) + '”').join(', ')}
          {lido.ignoradas.length > 3 && '…'}
        </div>}
      </div>
      : <div className="ti-aviso">
        Não reconheci nenhum exercício aí. Cada linha deve ter o nome e, se quiser, as séries:
        “Supino reto 4x10 60kg”.
      </div>)}

    <div style={{ height: 14 }} />
    <Button variant="primary" icon="download" disabled={!total} onClick={importar}>
      {total ? 'Importar ' + total + (total === 1 ? ' exercício' : ' exercícios') : t('Import')}
    </Button>
  </>
}

export const importarTextoSheet = () => useUI.getState().openSheet(close => <ImportarTexto close={close} />)
