import { useEffect, useState } from 'react'
import { useUI } from '../store/useUI.js'
import { MOBILE } from '../lib/mobile.js'
import Icon from './Icon.jsx'

/* Check-in pelo aplicativo do benefício (Repique). Quem treina pelo Wellhub ou pelo TotalPass
   faz o check-in no aplicativo deles, não num código guardado aqui: estes botões abrem o
   aplicativo direto na academia. Sem ele instalado, abre a página na Play Store; sem Play Store,
   o site. Quem usa cartão da academia continua com a carteirinha logo abaixo.

   Quem abre o que: br.com.meutreino.bridge.RepiquePlugin.openApp, que só enxerga os pacotes
   declarados em <queries> no AndroidManifest.xml do app. */

export const PARCEIROS = [
  {
    id: 'wellhub', nome: 'Wellhub', antes: 'Gympass', cor: '#f7c948',
    packages: ['com.gympass'], web: 'https://wellhub.com/pt-br/',
  },
  {
    id: 'totalpass', nome: 'TotalPass', cor: '#5ad1c4',
    packages: ['com.totalpassmobile'], web: 'https://totalpass.com/br/',
  },
]

/** Abre o aplicativo do parceiro. Responde o que foi aberto: 'app', 'store' ou 'web'. */
export async function abrirParceiro(parceiro) {
  if (!MOBILE) { window.open(parceiro.web, '_blank', 'noopener'); return 'web' }
  const { registerPlugin } = await import('@capacitor/core')
  const r = await registerPlugin('Repique').openApp({ packages: parceiro.packages, web: parceiro.web })
  return r?.opened || 'app'
}

/** Quais parceiros estão instalados neste aparelho, para pôr os instalados na frente. */
function useInstalados() {
  const [has, setHas] = useState(null)
  useEffect(() => {
    if (!MOBILE) return
    let vivo = true
    import('@capacitor/core')
      .then(({ registerPlugin }) => registerPlugin('Repique').installedApps({
        packages: PARCEIROS.flatMap(p => p.packages),
      }))
      .then(r => { if (vivo) setHas(new Set(r?.packages || [])) })
      .catch(() => {})
    return () => { vivo = false }
  }, [])
  return has
}

export default function GymPass() {
  const has = useInstalados()
  const toast = useUI(s => s.toast)
  const ordem = has
    ? [...PARCEIROS].sort((a, b) => Number(b.packages.some(p => has.has(p))) - Number(a.packages.some(p => has.has(p))))
    : PARCEIROS
  const abrir = async parceiro => {
    try {
      const onde = await abrirParceiro(parceiro)
      if (onde === 'store') toast('O ' + parceiro.nome + ' não está neste aparelho. Abrindo a loja.')
      else if (onde === 'web') toast('Abrindo o site do ' + parceiro.nome + '.')
    } catch {
      toast('Não foi possível abrir o ' + parceiro.nome + '.')
    }
  }
  return <div className="card gp-card">
    <div className="gp-head">
      <span className="gp-ic"><Icon name="qr" /></span>
      <div className="grow">
        <div className="tt">Check-in pelo benefício</div>
        <div className="ss">Abra o aplicativo e faça o check-in na academia.</div>
      </div>
    </div>
    <div className="gp-rows">
      {ordem.map(p => {
        const aqui = has ? p.packages.some(x => has.has(x)) : null
        return <button key={p.id} type="button" className="gp-btn" onClick={() => abrir(p)}>
          <span className="gp-dot" style={{ background: p.cor }} aria-hidden="true" />
          <span className="grow gp-nome">
            {p.nome}
            {p.antes && <span className="dim small"> (ex-{p.antes})</span>}
          </span>
          <span className="dim small">{aqui === false ? 'instalar' : 'abrir'}</span>
          <Icon name="chevronRight" className="chev" />
        </button>
      })}
    </div>
  </div>
}
