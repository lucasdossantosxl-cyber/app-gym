// Permissão de notificação do Repique.
//
// A partir do Android 13 o sistema só deixa o app notificar depois de o usuário permitir, e quem
// pede é uma tela. O aviso de versão nova é dado por um trabalho em segundo plano (Updates.kt),
// que não tem tela nenhuma: sem a permissão ele descobre a versão nova e desiste calado. Então a
// interface pede a permissão nos dois momentos em que atualização está na cabeça de quem usa —
// quando o aviso de versão nova aparece e quando a pessoa toca em "Procurar atualizações".
//
// O sistema só mostra a janela uma vez; depois disso o pedido volta negado sem desenhar nada.
// Mesmo assim guardamos a resposta, para não insistir a cada toque.
import { MOBILE } from './mobile.js'

const JA_PEDI = 'repique.avisos.pedido'

/**
 * Pede a permissão de notificação, no máximo uma vez por instalação.
 * Responde `true` se o app pode notificar, `false` se não pode ou não deu para saber.
 */
export async function pedirAvisos() {
  if (!MOBILE) return false
  try {
    if (localStorage.getItem(JA_PEDI) === 'sim') return false
    const { registerPlugin } = await import('@capacitor/core')
    const r = await registerPlugin('Repique').ensureNotifications()
    const pode = r?.granted === true
    if (!pode) localStorage.setItem(JA_PEDI, 'sim')   // negou: não perguntamos de novo
    return pode
  } catch {
    return false
  }
}
