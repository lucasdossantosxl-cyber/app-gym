import { useState } from 'react'
import { registerPlugin } from '@capacitor/core'
import { useStore } from '../store/useStore.js'
import { Section, Row } from './ui.jsx'
import { fromRepique, mergeRepique } from '../lib/repique-legacy.mjs'
import mapped from '../lib/repique-ids.json'

const classic = registerPlugin('Repique')

export default function RepiqueSettings() {
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const update = useStore(s => s.update)
  const importAgain = async () => {
    if (busy) return
    setBusy(true)
    try {
      const data = fromRepique(await classic.readTraining(), mapped)
      update(s => mergeRepique(s, data))
      setMessage('Importação concluída. Seus registros anteriores continuam disponíveis.')
    } catch { setMessage('Não foi possível importar os dados deste aparelho.') }
    finally { setBusy(false) }
  }
  return <Section title="Repique">
    <Row icon="folder" title="Abrir Repique clássico" subtitle="Conta, arquivos e ferramentas da versão anterior" accessory="chevron"
      onClick={() => classic.openClassic().catch(() => setMessage('Não foi possível abrir a versão clássica.'))} />
    <Row icon="download" title="Importar registros do clássico" subtitle={busy ? 'Importando…' : 'Adicionar rotinas, treinos e medidas deste aparelho'} onClick={importAgain} />
    {message && <div className="sub" role="status">{message}</div>}
  </Section>
}
